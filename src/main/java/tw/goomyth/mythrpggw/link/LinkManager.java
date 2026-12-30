package tw.goomyth.mythrpggw.link;

import org.bukkit.entity.Player;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;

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

/** 網站會員綁定：向 goomyth.tw 申請綁定碼、查詢綁定狀態（HMAC 簽章）。 */
public final class LinkManager {
    private final MythRpgGwPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public LinkManager(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
    }

    private String baseUrl() {
        String url = plugin.getConfig().getString("website.link-url", "https://goomyth.tw");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private String secret() {
        return plugin.getConfig().getString("website.link-secret", "");
    }

    private String sign(String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    private static String jsonField(String json, String field) {
        Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    public void requestCode(Player player) {
        if (secret().isBlank()) {
            player.sendMessage(Text.prefixed("&c會員綁定尚未設定，請聯絡管理員。"));
            return;
        }
        String uuid = player.getUniqueId().toString();
        String body = "{\"uuid\":\"" + uuid + "\",\"name\":\"" + player.getName() + "\"}";
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/wp-json/goomyth/v1/link-code"))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .header("X-Goomyth-Signature", sign(body))
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                String code = jsonField(response.body(), "code");
                if (response.statusCode() == 200 && code != null) {
                    player.sendMessage(Text.prefixed("&a你的綁定碼：&e&l" + code));
                    player.sendMessage(Text.prefixed("&7到 &f" + baseUrl() + "/member/ &7登入後輸入，10 分鐘內有效。"));
                } else {
                    player.sendMessage(Text.prefixed("&c取得綁定碼失敗（HTTP " + response.statusCode() + "），請稍後再試。"));
                }
            } catch (Exception e) {
                player.sendMessage(Text.prefixed("&c連不上網站，請稍後再試。"));
                plugin.getLogger().warning("link-code request failed: " + e.getMessage());
            }
        });
    }

    public void status(Player player) {
        if (secret().isBlank()) {
            player.sendMessage(Text.prefixed("&c會員綁定尚未設定，請聯絡管理員。"));
            return;
        }
        String uuid = player.getUniqueId().toString();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/wp-json/goomyth/v1/member?uuid=" + uuid))
                        .timeout(Duration.ofSeconds(10))
                        .header("X-Goomyth-Signature", sign(uuid))
                        .GET()
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200 && response.body().contains("\"linked\":true")) {
                    String name = jsonField(response.body(), "display_name");
                    player.sendMessage(Text.prefixed("&a已綁定網站會員：" + (name == null ? "" : name)));
                } else if (response.statusCode() == 200) {
                    player.sendMessage(Text.prefixed("&7尚未綁定，輸入 &e/myth link &7取得綁定碼。"));
                } else {
                    player.sendMessage(Text.prefixed("&c查詢失敗（HTTP " + response.statusCode() + "）。"));
                }
            } catch (Exception e) {
                player.sendMessage(Text.prefixed("&c連不上網站，請稍後再試。"));
                plugin.getLogger().warning("member status request failed: " + e.getMessage());
            }
        });
    }
}
