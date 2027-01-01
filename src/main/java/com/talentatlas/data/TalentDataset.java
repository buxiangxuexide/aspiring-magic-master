package com.talentatlas.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Root object of config/talentatlas/talents.json.
 * The framework ships with an empty dataset: pack authors own all content.
 */
public final class TalentDataset {
    public int schema = 1;
    public List<TalentTree> trees = new ArrayList<>();

    public TalentTree findTree(String id) {
        if (id == null) return null;
        for (TalentTree tree : trees) {
            if (id.equals(tree.id)) return tree;
        }
        return null;
    }

    public TalentNode findNode(String treeId, String nodeId) {
        TalentTree tree = findTree(treeId);
        if (tree == null) return null;
        return tree.findNode(nodeId);
    }

    public TalentNode findNodeByKey(String key) {
        if (key == null) return null;
        int i = key.lastIndexOf(':');
        if (i <= 0 || i == key.length() - 1) return null;
        return findNode(key.substring(0, i), key.substring(i + 1));
    }

    public int totalTalents() {
        int total = 0;
        for (TalentTree tree : trees) total += tree.talents.size();
        return total;
    }
}
