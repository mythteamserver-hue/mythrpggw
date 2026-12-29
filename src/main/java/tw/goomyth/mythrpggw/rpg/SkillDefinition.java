package tw.goomyth.mythrpggw.rpg;

/** A class skill; effect behaviour lives in SkillEngine keyed by id. */
public record SkillDefinition(String id, String displayName, String description,
                              int unlockLevel, double manaCost, long cooldownSeconds) {
}
