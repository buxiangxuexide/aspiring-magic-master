package com.irontalents.data;

import java.util.ArrayList;
import java.util.List;

public final class TalentNode {
    public String id = "";
    public String name = "";
    public List<String> description = new ArrayList<>();
    /** Optional authored effect summary. Empty means "generate from effects". */
    public String effectDescription = "";
    public String icon = "minecraft:enchanted_book";
    /** Position in grid cells. The client multiplies by its grid spacing. */
    public int x = 0;
    public int y = 0;
    /** Talent points paid for each rank. */
    public int cost = 1;
    public int maxRank = 1;
    public List<Requirement> requires = new ArrayList<>();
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
