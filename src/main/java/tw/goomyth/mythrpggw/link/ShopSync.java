package tw.goomyth.mythrpggw.link;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;
import tw.goomyth.mythrpggw.item.ItemDefinition;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 商店同步：向網站領取已付款訂單獎勵並發放，VIP 同步 LuckPerms 群組。 */
public final class ShopSync implements Listener {
    private final MythRpgGwPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public ShopSync(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        long seconds = Math.max(15, plugin.getConfig().getLong("website.shop-poll-seconds", 60));
        plugin.getServer().getAsyncScheduler().runAtFixedRate(plugin, task -> {
            for (Player player : Bukkit.getOnlinePlayers()) sync(player);
        }, seconds, seconds, java.util.concurrent.TimeUnit.SECONDS);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        sync(event.getPlayer());
    }

    private String baseUrl() {
        String url = plugin.getConfig().getString("website.link-url", "https://goomyth.tw");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private String sign(String payload) throws Exception {
        String secret = plugin.getConfig().getString("website.link-secret", "");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    public void sync(Player player) {
        if (plugin.getConfig().getString("website.link-secret", "").isBlank()) return;
        String uuid = player.getUniqueId().toString();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/wp-json/goomyth/v1/deliveries?uuid=" + uuid))
                        .timeout(Duration.ofSeconds(10))
                        .header("X-Goomyth-Signature", sign(uuid))
                        .GET().build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) return;
                String body = response.body();
                Matcher orders = Pattern.compile("\\{\"order_id\":(\\d+),\"product_id\":\"([^\"]*)\",\"vip_days\":(\\d+),\"rewards\":(\\[.*?\\])\\}").matcher(body);
                while (orders.find()) {
                    long orderId = Long.parseLong(orders.group(1));
                    int vipDays = Integer.parseInt(orders.group(3));
                    String rewards = orders.group(4);
                    player.getScheduler().run(plugin, t -> {
                        grant(player, vipDays, rewards);
                        ack(player, orderId);
                    }, null);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("shop sync failed: " + e.getMessage());
            }
        });
    }

    private void grant(Player player, int vipDays, String rewardsJson) {
        if (vipDays > 0) {
            String command = plugin.getConfig().getString("website.vip-command", "lp user {player} parent addtemp vip {days}d")
                    .replace("{player}", player.getName())
                    .replace("{days}", String.valueOf(vipDays));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            player.sendMessage(Text.prefixed("&6VIP 已生效 " + vipDays + " 天，感謝支持！"));
        }
        Matcher rewards = Pattern.compile("\\{\"type\":\"(\\w+)\"(?:,\"id\":\"([^\"]*)\")?,\"amount\":(\\d+)\\}").matcher(rewardsJson);
        while (rewards.find()) {
            String type = rewards.group(1);
            String id = rewards.group(2);
            int amount = Integer.parseInt(rewards.group(3));
            switch (type) {
                case "key" -> {
                    plugin.keys().add(player.getUniqueId(), id, amount);
                    player.sendMessage(Text.prefixed("&a收到鑰匙 " + id + " x" + amount));
                }
                case "xp" -> {
                    plugin.addXp(player, amount);
                    player.sendMessage(Text.prefixed("&a收到 RPG 經驗 " + amount));
                }
                case "item" -> {
                    ItemDefinition definition = plugin.items().get(id);
                    if (definition != null) {
                        for (int i = 0; i < amount; i++) {
                            ItemStack item = plugin.items().create(definition);
                            player.getInventory().addItem(item).values()
                                    .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
                        }
                        player.sendMessage(Text.prefixed("&a收到裝備 " + definition.displayName() + " x" + amount));
                    }
                }
                default -> plugin.getLogger().warning("unknown reward type: " + type);
            }
        }
    }

    private void ack(Player player, long orderId) {
        String uuid = player.getUniqueId().toString();
        String body = "{\"order_id\":" + orderId + ",\"uuid\":\"" + uuid + "\"}";
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/wp-json/goomyth/v1/deliveries/ack"))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .header("X-Goomyth-Signature", sign(body))
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build();
                http.send(request, HttpResponse.BodyHandlers.ofString());
            } catch (Exception e) {
                plugin.getLogger().warning("delivery ack failed: " + e.getMessage());
            }
        });
    }
}
