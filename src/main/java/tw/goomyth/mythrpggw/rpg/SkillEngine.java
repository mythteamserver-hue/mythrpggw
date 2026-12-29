package tw.goomyth.mythrpggw.rpg;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Original skill effects, mana pool and cooldowns.
 * Skill parameters (cost, cooldown, unlock level) come from classes.yml.
 */
public final class SkillEngine {
    private final MythRpgGwPlugin plugin;
    private final Map<UUID, Double> mana = new HashMap<>();
    private final Map<String, Long> cooldownUntil = new HashMap<>();

    public SkillEngine(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
    }

    public double mana(Player player) {
        PlayerProfile profile = plugin.profiles().get(player.getUniqueId());
        double max = plugin.classes().of(profile).maxMana(profile);
        return Math.min(mana.getOrDefault(player.getUniqueId(), max), max);
    }

    public double maxMana(Player player) {
        PlayerProfile profile = plugin.profiles().get(player.getUniqueId());
        return plugin.classes().of(profile).maxMana(profile);
    }

    public void refillMana(Player player) {
        mana.put(player.getUniqueId(), maxMana(player));
    }

    /** Called once per second per online player from the join scheduler. */
    public void regenTick(Player player) {
        PlayerProfile profile = plugin.profiles().get(player.getUniqueId());
        ClassDefinition definition = plugin.classes().of(profile);
        double max = definition.maxMana(profile);
        double regen = 1.0 + definition.attribute(profile, AttributeType.INTELLIGENCE) / 20.0;
        mana.put(player.getUniqueId(), Math.min(max, mana(player) + regen));
    }

    public long cooldownRemainingSeconds(Player player, SkillDefinition skill) {
        long until = cooldownUntil.getOrDefault(player.getUniqueId() + ":" + skill.id(), 0L);
        long remaining = until - System.currentTimeMillis();
        return remaining <= 0 ? 0 : (remaining + 999) / 1000;
    }

    /** Attempts to cast; sends feedback and returns whether it fired. */
    public boolean cast(Player player, String skillId) {
        PlayerProfile profile = plugin.profiles().get(player.getUniqueId());
        ClassDefinition definition = plugin.classes().of(profile);
        SkillDefinition skill = definition.skill(skillId);
        if (skill == null) {
            player.sendMessage(Text.prefixed("&c你的職業沒有這個技能。用 /myth skill list 查看。"));
            return false;
        }
        if (profile.level() < skill.unlockLevel()) {
            player.sendMessage(Text.prefixed("&c" + skill.displayName()
                    + " &c需要等級 " + skill.unlockLevel() + "（你目前 " + profile.level() + "）。"));
            return false;
        }
        long remaining = cooldownRemainingSeconds(player, skill);
        if (remaining > 0) {
            player.sendMessage(Text.prefixed("&e" + skill.displayName()
                    + " &e冷卻中，還剩 " + remaining + " 秒。"));
            return false;
        }
        if (mana(player) < skill.manaCost()) {
            player.sendMessage(Text.prefixed("&9魔力不足（需要 " + (int) skill.manaCost()
                    + "，目前 " + (int) mana(player) + "）。"));
            return false;
        }
        mana.put(player.getUniqueId(), mana(player) - skill.manaCost());
        cooldownUntil.put(player.getUniqueId() + ":" + skill.id(),
                System.currentTimeMillis() + skill.cooldownSeconds() * 1000L);
        applyEffect(player, profile, definition, skill);
        player.sendMessage(Text.prefixed("&a施放 " + skill.displayName()
                + " &7(魔力 " + (int) mana(player) + "/" + (int) maxMana(player) + ")"));
        return true;
    }

    private void applyEffect(Player player, PlayerProfile profile,
                             ClassDefinition definition, SkillDefinition skill) {
        double strength = plugin.totalAttribute(player, AttributeType.STRENGTH);
        double intelligence = plugin.totalAttribute(player, AttributeType.INTELLIGENCE);
        switch (skill.id()) {
            case "encourage" -> {
                heal(player, 4);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 10, 0));
                effects(player, Particle.HAPPY_VILLAGER, Sound.ENTITY_PLAYER_LEVELUP);
            }
            case "heavy-strike" -> {
                double damage = 6 + strength * 0.4;
                for (Entity entity : player.getNearbyEntities(3.5, 2, 3.5)) {
                    if (entity instanceof LivingEntity target && target != player) {
                        target.damage(damage, player);
                        Vector push = target.getLocation().toVector()
                                .subtract(player.getLocation().toVector()).normalize().multiply(0.9);
                        push.setY(0.35);
                        target.setVelocity(push);
                    }
                }
                effects(player, Particle.CRIT, Sound.ENTITY_PLAYER_ATTACK_STRONG);
            }
            case "war-cry" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 20 * 20, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 20, 0));
                effects(player, Particle.ANGRY_VILLAGER, Sound.ENTITY_RAVAGER_ROAR);
            }
            case "wind-step" -> {
                Vector dash = player.getLocation().getDirection().multiply(1.6);
                dash.setY(Math.max(dash.getY(), 0.35));
                player.setVelocity(dash);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 5, 1));
                effects(player, Particle.CLOUD, Sound.ENTITY_BREEZE_JUMP);
            }
            case "arrow-volley" -> {
                Location eye = player.getEyeLocation();
                for (int i = -2; i <= 2; i++) {
                    Arrow arrow = player.launchProjectile(Arrow.class);
                    Vector velocity = eye.getDirection().clone()
                            .rotateAroundY(Math.toRadians(i * 6)).multiply(2.2);
                    arrow.setVelocity(velocity);
                    arrow.setDamage(4 + strength * 0.15);
                }
                effects(player, Particle.CRIT, Sound.ENTITY_ARROW_SHOOT);
            }
            case "fireball" -> {
                Fireball fireball = player.launchProjectile(Fireball.class);
                fireball.setYield(1.0f);
                fireball.setIsIncendiary(false);
                fireball.setVelocity(player.getEyeLocation().getDirection().multiply(1.4));
                effects(player, Particle.FLAME, Sound.ENTITY_BLAZE_SHOOT);
            }
            case "frost-nova" -> {
                double damage = 5 + intelligence * 0.35;
                for (Entity entity : player.getNearbyEntities(4.5, 2.5, 4.5)) {
                    if (entity instanceof LivingEntity target && target != player) {
                        target.damage(damage, player);
                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 4, 2));
                        target.setFreezeTicks(Math.max(target.getFreezeTicks(), 20 * 4));
                    }
                }
                effects(player, Particle.SNOWFLAKE, Sound.BLOCK_GLASS_BREAK);
            }
            case "heal" -> {
                LivingEntity target = targetAlly(player);
                double amount = 8 + intelligence * 0.3;
                heal(target, amount);
                effects(target, Particle.HEART, Sound.BLOCK_AMETHYST_BLOCK_CHIME);
                if (target != player) {
                    player.sendMessage(Text.prefixed("&a治癒了 " + target.getName() + "。"));
                }
            }
            case "holy-shield" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 20 * 30, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 10, 0));
                effects(player, Particle.END_ROD, Sound.BLOCK_BEACON_ACTIVATE);
            }
            default -> player.sendMessage(Text.prefixed("&e技能效果尚未實作：" + skill.id()));
        }
    }

    private LivingEntity targetAlly(Player player) {
        RayTraceResult result = player.getWorld().rayTraceEntities(
                player.getEyeLocation(), player.getEyeLocation().getDirection(), 12,
                entity -> entity instanceof LivingEntity && entity != player);
        if (result != null && result.getHitEntity() instanceof LivingEntity living) return living;
        return player;
    }

    private void heal(LivingEntity target, double amount) {
        var maxHealth = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        double cap = maxHealth == null ? 20 : maxHealth.getValue();
        target.setHealth(Math.min(cap, target.getHealth() + amount));
    }

    private void effects(LivingEntity target, Particle particle, Sound sound) {
        Location location = target.getLocation().add(0, 1, 0);
        target.getWorld().spawnParticle(particle, location, 24, 0.5, 0.5, 0.5, 0.05);
        target.getWorld().playSound(location, sound, 1.0f, 1.0f);
    }
}
