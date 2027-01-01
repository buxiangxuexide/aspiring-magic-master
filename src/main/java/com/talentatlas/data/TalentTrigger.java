package com.talentatlas.data;

import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * One author-facing trigger. The same shape is used for:
 *  - tree.point_rules: repeatable point rewards (awards {@link #points} every {@link #count} matches);
 *  - node.trigger_requires: extra prerequisites (satisfied once {@link #count} matches occurred).
 *
 * For achievements {@code target} may be "*" (any advancement) or one advancement ID;
 * {@code count} is always 1. For XP gain {@code count} is the amount of experience needed
 * and {@code target} is ignored. Player death ({@code count} = deaths) and player level
 * ({@code count} = required experience level) also ignore {@code target}; for point rules
 * the level rule pays once when that level is first reached. Damage taken uses the damage
 * type id as target, and biome visit counts entries into different biomes. Block, item,
 * entity and biome triggers also accept a tag written as "#namespace:path" (for example
 * "#minecraft:logs").
 */
public final class TalentTrigger {
    public static final String ADVANCEMENT = "advancement";
    public static final String BLOCK_PLACE = "block_place";
    public static final String BLOCK_BREAK = "block_break";
    public static final String ITEM_USE = "item_use";
    public static final String ENTITY_KILL = "entity_kill";
    public static final String XP_GAIN = "xp_gain";
    public static final String ITEM_PICKUP = "item_pickup";
    public static final String ITEM_CRAFTED = "item_crafted";
    public static final String ITEM_SMELTED = "item_smelted";
    public static final String BLOCK_INTERACT = "block_interact";
    public static final String ENTITY_INTERACT = "entity_interact";
    public static final String DIMENSION_ENTER = "dimension_enter";
    public static final String ITEM_EQUIP = "item_equip";
    public static final String PLAYER_DEATH = "player_death";
    public static final String ENTITY_HIT = "entity_hit";
    public static final String DAMAGE_TAKEN = "damage_taken";
    public static final String PLAYER_LEVEL = "player_level";
    public static final String BIOME_VISIT = "biome_visit";
    public static final String ANY = "*";

    public static final List<String> TYPES = List.of(
            ADVANCEMENT, BLOCK_PLACE, BLOCK_BREAK, ITEM_USE, ENTITY_KILL, XP_GAIN,
            ITEM_PICKUP, ITEM_CRAFTED, ITEM_SMELTED, BLOCK_INTERACT, ENTITY_INTERACT,
            DIMENSION_ENTER, ITEM_EQUIP, PLAYER_DEATH, ENTITY_HIT, DAMAGE_TAKEN,
            PLAYER_LEVEL, BIOME_VISIT);

    /** Unique per tree for point rules; ignored for node trigger prerequisites. */
    public String id = "";
    public String type = BLOCK_BREAK;
    /** "*" means any target of this type. Ignored for XP gain, player death and player level. */
    public String target = ANY;
    /** Matches needed per reward, or the XP amount needed for XP gain. */
    public int count = 1;
    /** Points awarded per completed count; ignored for node trigger prerequisites. */
    public int points = 1;

    public TalentTrigger() {
    }

    public TalentTrigger(String id, String type, String target, int count, int points) {
        this.id = id == null ? "" : id;
        this.type = type == null ? "" : type;
        this.target = ignoresTarget(this.type) || target == null || target.isBlank() ? ANY : target.trim();
        this.count = count;
        this.points = points;
    }

    public boolean isAdvancement() {
        return ADVANCEMENT.equals(type);
    }

    public boolean isXp() {
        return XP_GAIN.equals(type);
    }

    public boolean isPlayerDeath() {
        return PLAYER_DEATH.equals(type);
    }

    public boolean isPlayerLevel() {
        return PLAYER_LEVEL.equals(type);
    }

    /** Trigger types whose target is meaningless and always canonicalised to "*". */
    public static boolean ignoresTarget(String type) {
        return XP_GAIN.equals(type) || PLAYER_DEATH.equals(type) || PLAYER_LEVEL.equals(type);
    }

    public boolean usesTarget() {
        return !ignoresTarget(type);
    }

    public boolean targetIsAny() {
        return ignoresTarget(type) || target == null || target.isBlank() || ANY.equals(target.trim());
    }

    public String normalizedTarget() {
        return targetIsAny() ? ANY : target.trim();
    }

    /** True when this trigger's target is written as a tag reference ("#namespace:path"). */
    public boolean targetIsTag() {
        return targetIsTag(target);
    }

    public static boolean targetIsTag(String target) {
        return target != null && target.trim().startsWith("#");
    }

    /** Tag id without the leading '#'; null when the target is not a tag reference. */
    public static String tagId(String target) {
        if (!targetIsTag(target)) return null;
        return target.trim().substring(1);
    }

    /** Whether this trigger type can resolve a "#tag" target: blocks, items, entity types and biomes. */
    public static boolean supportsTagTarget(String type) {
        if (type == null) return false;
        return switch (type) {
            case BLOCK_PLACE, BLOCK_BREAK, BLOCK_INTERACT,
                 ITEM_USE, ITEM_PICKUP, ITEM_CRAFTED, ITEM_SMELTED, ITEM_EQUIP,
                 ENTITY_KILL, ENTITY_INTERACT, ENTITY_HIT, BIOME_VISIT -> true;
            default -> false;
        };
    }

    /** Syntactic check only: the tag does not have to exist (data packs can load it later). */
    public static boolean isValidTagTarget(String target) {
        String id = tagId(target);
        return id != null && !id.isEmpty() && ResourceLocation.tryParse(id) != null;
    }

    public static boolean isValidType(String type) {
        return type != null && TYPES.contains(type);
    }
}
