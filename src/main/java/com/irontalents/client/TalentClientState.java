package com.irontalents.client;

import com.irontalents.data.TalentDataset;
import com.irontalents.data.TalentFormatException;
import com.irontalents.data.TalentJson;
import com.irontalents.i18n.Phrase;
import com.irontalents.network.ModNetwork;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The latest server-synchronised snapshot used by the talent screen. */
public final class TalentClientState {
    public static TalentDataset dataset = new TalentDataset();
    public static Map<String, Integer> ranks = new LinkedHashMap<>();
    public static Map<String, Integer> pointsByTree = new LinkedHashMap<>();
    public static Map<String, Integer> spentByTree = new LinkedHashMap<>();
    public static Set<String> triggerReady = new LinkedHashSet<>();
    public static boolean canEdit;
    public static List<Phrase> errors = new ArrayList<>();
    public static List<Phrase> warnings = new ArrayList<>();

    private TalentClientState() {
    }

    public static void accept(ModNetwork.SyncPayload payload) {
        try {
            dataset = TalentJson.parse(payload.datasetJson);
            errors = new ArrayList<>(payload.errors);
        } catch (TalentFormatException e) {
            dataset = new TalentDataset();
            errors = new ArrayList<>(payload.errors);
            errors.add(new Phrase("无法读取服务器天赋数据：%s", e.phrase));
        }
        ranks = new LinkedHashMap<>(payload.ranks);
        pointsByTree = new LinkedHashMap<>(payload.pointsByTree);
        spentByTree = new LinkedHashMap<>(payload.spentByTree);
        triggerReady = new LinkedHashSet<>(payload.triggerReady);
        canEdit = payload.canEdit;
        warnings = new ArrayList<>(payload.warnings);
    }

    public static int rank(String treeId, String nodeId) {
        return ranks.getOrDefault(treeId + ":" + nodeId, 0);
    }

    public static int totalRanks() {
        int total = 0;
        for (int rank : ranks.values()) total += rank;
        return total;
    }

    public static int points(String treeId) {
        return treeId == null ? 0 : Math.max(0, pointsByTree.getOrDefault(treeId, 0));
    }

    public static int spent(String treeId) {
        return treeId == null ? 0 : Math.max(0, spentByTree.getOrDefault(treeId, 0));
    }

    public static int totalSpent() {
        int total = 0;
        for (int value : spentByTree.values()) total += Math.max(0, value);
        return total;
    }

    public static boolean triggerPrereqsMet(String treeId, String nodeId) {
        return triggerReady.contains(treeId + ":" + nodeId);
    }

    public static void reset() {
        dataset = new TalentDataset();
        ranks = new LinkedHashMap<>();
        pointsByTree = new LinkedHashMap<>();
        spentByTree = new LinkedHashMap<>();
        triggerReady = new LinkedHashSet<>();
        canEdit = false;
        errors = new ArrayList<>();
        warnings = new ArrayList<>();
    }
}
