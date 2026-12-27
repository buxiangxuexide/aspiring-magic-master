package com.irontalents.data;

import java.util.ArrayList;
import java.util.List;

public final class TalentNode {
    /** Built-in frame shapes, in the order shown by the visual picker. */
    public static final List<String> SHAPES = List.of("circle", "diamond", "hexagon", "star", "shield");

    public String id = "";
    public String name = "";
    public List<String> description = new ArrayList<>();
    /** Optional authored effect summary. Empty means "generate from effects". */
    public String effectDescription = "";
    public String icon = "minecraft:enchanted_book";
    /** Optional frame shape. Unknown values are rejected by validation and render as a circle. */
    public String shape = "circle";
    /** Position in coarse grid cells. The client multiplies by its grid spacing. */
    public double x = 0;
    public double y = 0;
    /** Talent points paid for each rank. */
    public int cost = 1;
    public int maxRank = 1;
    public List<Requirement> requires = new ArrayList<>();
    /** Additional, trigger-based prerequisites (all must be satisfied). */
    public List<TalentTrigger> triggerRequires = new ArrayList<>();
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
}
