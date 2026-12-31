package com.talentatlas.data;

import java.util.List;

/**
 * One author-facing trigger. The same shape is used for:
 *  - tree.point_rules: repeatable point rewards (awards {@link #points} every {@link #count} matches);
 *  - node.trigger_requires: extra prerequisites (satisfied once {@link #count} matches occurred).
 *
 * For achievements {@code target} may be "*" (any advancement) or one advancement ID;
 * {@code count} is always 1. For XP gain {@code count} is the amount of experience needed
 * and {@code target} is ignored.
 */
public final class TalentTrigger {
    public static final String ADVANCEMENT = "advancement";
    public static final String BLOCK_PLACE = "block_place";
    public static final String BLOCK_BREAK = "block_break";
    public static final String ITEM_USE = "item_use";
    public static final String SPELL_CAST = "spell_cast";
    public static final String ENTITY_KILL = "entity_kill";
    public static final String XP_GAIN = "xp_gain";
    public static final String ANY = "*";

    public static final List<String> TYPES = List.of(
            ADVANCEMENT, BLOCK_PLACE, BLOCK_BREAK, ITEM_USE, SPELL_CAST, ENTITY_KILL, XP_GAIN);

    /** Unique per tree for point rules; ignored for node trigger prerequisites. */
    public String id = "";
    public String type = BLOCK_BREAK;
    /** "*" means any target of this type. Ignored for XP gain. */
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
        this.target = target == null || target.isBlank() ? ANY : target.trim();
        this.count = count;
        this.points = points;
    }

    public boolean isAdvancement() {
        return ADVANCEMENT.equals(type);
    }

    public boolean isXp() {
        return XP_GAIN.equals(type);
    }

    public boolean usesTarget() {
        return !isXp();
    }

    public boolean targetIsAny() {
        return target == null || target.isBlank() || ANY.equals(target.trim());
    }

    public String normalizedTarget() {
        return targetIsAny() ? ANY : target.trim();
    }

    public static boolean isValidType(String type) {
        return type != null && TYPES.contains(type);
    }
}
