package tw.goomyth.mythrpggw.crate;

import tw.goomyth.mythrpggw.YamlStore;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Virtual crate keys per player, persisted in keys.yml. */
public final class KeyStore {
    private final YamlStore store;

    public KeyStore(YamlStore store) {
        this.store = store;
    }

    public synchronized int balance(UUID player, String crateId) {
        return store.data().getInt(path(player, crateId), 0);
    }

    public synchronized void add(UUID player, String crateId, int amount) {
        store.data().set(path(player, crateId), Math.max(0, balance(player, crateId) + amount));
        store.save();
    }

    /** Consumes one key; returns false when the player has none. */
    public synchronized boolean consume(UUID player, String crateId) {
        int balance = balance(player, crateId);
        if (balance <= 0) return false;
        store.data().set(path(player, crateId), balance - 1);
        store.save();
        return true;
    }

    public synchronized Map<String, Integer> all(UUID player) {
        Map<String, Integer> result = new HashMap<>();
        var section = store.data().getConfigurationSection(player.toString());
        if (section != null) {
            for (String crateId : section.getKeys(false)) {
                int amount = section.getInt(crateId, 0);
                if (amount > 0) result.put(crateId, amount);
            }
        }
        return result;
    }

    private String path(UUID player, String crateId) {
        return player + "." + crateId;
    }
}
