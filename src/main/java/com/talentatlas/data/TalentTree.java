package com.talentatlas.data;

import java.util.ArrayList;
import java.util.List;

public final class TalentTree {
    public String id = "";
    public String name = "";
    public String icon = "minecraft:enchanted_book";
    public String description = "";
    public List<TalentNode> talents = new ArrayList<>();
    /** How players earn this page's own talent-point pool. */
    public List<TalentTrigger> pointRules = new ArrayList<>();

    public TalentNode findNode(String nodeId) {
        if (nodeId == null) return null;
        for (TalentNode node : talents) {
            if (nodeId.equals(node.id)) return node;
        }
        return null;
    }
}
