package tw.goomyth.mythrpggw.crate;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import tw.goomyth.mythrpggw.Text;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Original roulette-style opening animation: the centre slot cycles through
 * rewards with growing delays and settles on the pre-rolled result.
 */
public final class CrateGui implements InventoryHolder {
    private static final int CENTER = 13;
    private final JavaPlugin plugin;
    private final Player player;
    private final CrateDefinition crate;
    private final Reward result;
    private final Consumer<Reward> onFinish;
    private final Inventory inventory;
    private final Random random = new Random();
    private int step;
    private boolean finished;

    public CrateGui(JavaPlugin plugin, Player player, CrateDefinition crate,
                    Reward result, Consumer<Reward> onFinish) {
        this.plugin = plugin;
        this.player = player;
        this.crate = crate;
        this.result = result;
        this.onFinish = onFinish;
        this.inventory = Bukkit.createInventory(this, 27, Text.of(crate.displayName()));
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        filler.editMeta(meta -> meta.displayName(Component.empty()));
        for (int i = 0; i < inventory.getSize(); i++) inventory.setItem(i, filler);
        inventory.setItem(4, marker(Material.YELLOW_STAINED_GLASS_PANE));
        inventory.setItem(22, marker(Material.YELLOW_STAINED_GLASS_PANE));
    }

    private ItemStack marker(Material material) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(Text.of("&e▼")));
        return item;
    }

    public static ItemStack rewardItem(Reward reward) {
        ItemStack item = new ItemStack(reward.material(), reward.amount());
        item.editMeta(meta -> meta.displayName(Text.of(reward.displayName())));
        return item;
    }

    public void start(int totalSteps) {
        player.openInventory(inventory);
        scheduleNext(totalSteps, 2L);
    }

    private void scheduleNext(int totalSteps, long delayTicks) {
        player.getScheduler().runDelayed(plugin, task -> {
            if (finished) return;
            step++;
            if (step >= totalSteps) {
                finish();
                return;
            }
            List<Reward> rewards = crate.rewards();
            inventory.setItem(CENTER, rewardItem(rewards.get(random.nextInt(rewards.size()))));
            long nextDelay = delayTicks + (step > totalSteps * 2 / 3 ? 2L : 0L);
            scheduleNext(totalSteps, Math.min(nextDelay, 12L));
        }, null, delayTicks);
    }

    /** Grants the reward exactly once, even if the player closes the GUI early. */
    public synchronized void finish() {
        if (finished) return;
        finished = true;
        inventory.setItem(CENTER, rewardItem(result));
        onFinish.accept(result);
    }

    public boolean isFinished() {
        return finished;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
