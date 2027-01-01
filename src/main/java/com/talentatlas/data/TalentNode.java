package com.talentatlas.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TalentNode {
    /** Built-in frame shapes, in the order shown by the visual picker. */
    public static final List<String> SHAPES = List.of("circle", "diamond", "hexagon", "star", "shield");
    /** Node trigger_requires all have to be satisfied (default). */
    public static final String TRIGGER_MODE_ALL = "all";
    /** Any single entry in node trigger_requires is enough. */
    public static final String TRIGGER_MODE_ANY = "any";
    /** Node requires all have to be satisfied (default). */
    public static final String REQUIRE_MODE_ALL = "all";
    /** Any single entry in node requires is enough. */
    public static final String REQUIRE_MODE_ANY = "any";

    public String id = "";
    public String name = "";
    public List<String> description = new ArrayList<>();
    /** Optional authored effect summary. Empty means "generate from effects". */
    public String effectDescription = "";
    public String icon = "minecraft:enchanted_book";
    /** Optional frame shape. Unknown values are rejected by validation and render as a circle. */
    public String shape = "circle";
    /** Optional node background texture, e.g. "mypack:textures/gui/node_frame.png". Empty = built-in circle. */
    public String texture = "";
    /** Position in coarse grid cells. The client multiplies by its grid spacing. */
    public double x = 0;
    public double y = 0;
    /** Talent points paid for each rank. */
    public int cost = 1;
    public int maxRank = 1;
    public List<Requirement> requires = new ArrayList<>();
    /** "all" (default) or "any": how this node's ordinary requires are combined. */
    public String requireMode = REQUIRE_MODE_ALL;
    /** Entries that block further learning/ranking once satisfied; empty by default. */
    public List<Requirement> blockedBy = new ArrayList<>();
    /** Additional, trigger-based prerequisites; combined as described by {@link #triggerMode}. */
    public List<TalentTrigger> triggerRequires = new ArrayList<>();
    /** "all" (default) or "any": how this node's trigger prerequisites are combined. */
    public String triggerMode = TRIGGER_MODE_ALL;
    public List<TalentEffect> effects = new ArrayList<>();

    public String key(String treeId) {
        return treeId + ":" + id;
    }

    public Requirement requirementFor(String id) {
        for (Requirement r : requires) {
            if (id.equals(r.id)) return r;
        }
        return null;
    }

    public Requirement blockedRequirementFor(String id) {
        for (Requirement r : blockedBy) {
            if (r != null && id.equals(r.id)) return r;
        }
        return null;
    }

    /** Trims and lowercases the mode; null / blank becomes "all". Unknown values are kept for validation. */
    public static String normalizeTriggerMode(String raw) {
        if (raw == null || raw.isBlank()) return TRIGGER_MODE_ALL;
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    public boolean triggerModeIsAny() {
        return TRIGGER_MODE_ANY.equals(normalizeTriggerMode(triggerMode));
    }

    /** Trims and lowercases the mode; null / blank becomes "all". Unknown values are kept for validation. */
    public static String normalizeRequireMode(String raw) {
        if (raw == null || raw.isBlank()) return REQUIRE_MODE_ALL;
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    public boolean requireModeIsAny() {
        return REQUIRE_MODE_ANY.equals(normalizeRequireMode(requireMode));
    }
}
