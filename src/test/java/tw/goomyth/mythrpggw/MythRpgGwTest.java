package tw.goomyth.mythrpggw;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import tw.goomyth.mythrpggw.build.BlockPlacement;
import tw.goomyth.mythrpggw.build.BuiltinTemplates;
import tw.goomyth.mythrpggw.crate.CrateDefinition;
import tw.goomyth.mythrpggw.quest.QuestDefinition;
import tw.goomyth.mythrpggw.crate.Reward;
import tw.goomyth.mythrpggw.rpg.AttributeType;
import tw.goomyth.mythrpggw.rpg.PlayerProfile;
import tw.goomyth.mythrpggw.rpg.XpCurve;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MythRpgGwTest {
    @Test
    void xpCurveGrowsAndCaps() {
        XpCurve curve = new XpCurve(100, 1.5, 100);
        assertEquals(100, curve.xpForNextLevel(1));
        assertTrue(curve.xpForNextLevel(10) > curve.xpForNextLevel(2));
        assertEquals(Long.MAX_VALUE, curve.xpForNextLevel(100));
    }

    @Test
    void profileLevelsUp() {
        XpCurve curve = new XpCurve(100, 1.5, 100);
        PlayerProfile profile = new PlayerProfile(UUID.randomUUID(), 1, 0, "novice");
        int gained = profile.addXp(100, curve);
        assertEquals(1, gained);
        assertEquals(2, profile.level());
        assertEquals(0, profile.xp());
    }

    @Test
    void attributeAllocationAndRefund() {
        PlayerProfile profile = new PlayerProfile(UUID.randomUUID(), 5, 0, "warrior");
        profile.addAttributePoints(6);
        assertTrue(profile.allocate(AttributeType.STRENGTH, 4));
        assertEquals(2, profile.attributePoints());
        assertEquals(4, profile.allocated(AttributeType.STRENGTH));
        profile.refundAllocation();
        assertEquals(6, profile.attributePoints());
        assertEquals(0, profile.allocated(AttributeType.STRENGTH));
    }

    @Test
    void templateRotationAndCost() {
        BlockPlacement corner = new BlockPlacement(0, 1, 0, Material.OAK_LOG, null);
        BlockPlacement rotated = corner.rotated(1, 7, 5);
        assertEquals(4, rotated.x());
        assertEquals(0, rotated.z());
        assertEquals(3, BuiltinTemplates.all().size());
        BuiltinTemplates.all().forEach(template -> {
            assertTrue(template.blocks().size() > 50, template.id());
            assertTrue(!template.cost().isEmpty(), template.id());
        });
    }

    @Test
    void questMatchingAndCooldown() {
        QuestDefinition quest = new QuestDefinition("q", "Q", "",
                QuestDefinition.Type.KILL_MOB, "ZOMBIE", 10, 1, 24, 100,
                java.util.Map.of(), List.of());
        assertTrue(quest.matches(QuestDefinition.Type.KILL_MOB, "zombie"));
        assertTrue(!quest.matches(QuestDefinition.Type.KILL_MOB, "SKELETON"));
        long now = 100L * 3600_000L;
        assertEquals(0, quest.cooldownRemainingHours(0, now));
        assertEquals(24, quest.cooldownRemainingHours(now, now));
        assertEquals(0, quest.cooldownRemainingHours(now - 25L * 3600_000L, now));
    }

    @Test
    void weightedPickRespectsWeights() {
        CrateDefinition crate = new CrateDefinition("test", "Test", Material.TRIPWIRE_HOOK, "Key",
                List.of(
                        new Reward("common", "Common", Material.BREAD, 1, 99, 0, false, List.of()),
                        new Reward("rare", "Rare", Material.DIAMOND, 1, 1, 0, false, List.of())));
        Random random = new Random(42);
        int rare = 0;
        for (int i = 0; i < 10_000; i++) {
            Reward picked = crate.pick(random);
            assertNotNull(picked);
            if (picked.id().equals("rare")) rare++;
        }
        assertTrue(rare > 20 && rare < 300, "rare count was " + rare);
    }
}
