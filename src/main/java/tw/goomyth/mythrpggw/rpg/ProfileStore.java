package tw.goomyth.mythrpggw.rpg;

import tw.goomyth.mythrpggw.YamlStore;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Player RPG profiles persisted in profiles.yml. */
public final class ProfileStore {
    private final YamlStore store;
    private final Map<UUID, PlayerProfile> cache = new HashMap<>();

    public ProfileStore(YamlStore store) {
        this.store = store;
    }

    public synchronized PlayerProfile get(UUID player) {
        return cache.computeIfAbsent(player, uuid -> {
            String base = uuid.toString();
            PlayerProfile profile = new PlayerProfile(uuid,
                    store.data().getInt(base + ".level", 1),
                    store.data().getLong(base + ".xp", 0),
                    store.data().getString(base + ".class", "novice"));
            profile.setAttributePoints(store.data().getInt(base + ".attribute-points", 0));
            for (AttributeType type : AttributeType.values()) {
                profile.setAllocated(type,
                        store.data().getInt(base + ".allocated." + type.id(), 0));
            }
            profile.setLastClassChangeMillis(
                    store.data().getLong(base + ".last-class-change", 0));
            return profile;
        });
    }

    public synchronized void save(PlayerProfile profile) {
        String base = profile.uuid().toString();
        store.data().set(base + ".level", profile.level());
        store.data().set(base + ".xp", profile.xp());
        store.data().set(base + ".class", profile.classId());
        store.data().set(base + ".attribute-points", profile.attributePoints());
        for (AttributeType type : AttributeType.values()) {
            store.data().set(base + ".allocated." + type.id(), profile.allocated(type));
        }
        store.data().set(base + ".last-class-change", profile.lastClassChangeMillis());
        store.save();
    }
}
