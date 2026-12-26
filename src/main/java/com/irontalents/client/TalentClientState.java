package com.irontalents.client;

import com.irontalents.data.TalentDataset;
import com.irontalents.data.TalentFormatException;
import com.irontalents.data.TalentJson;
import com.irontalents.i18n.Phrase;
import com.irontalents.network.ModNetwork;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The latest server-synchronised snapshot used by the talent screen. */
public final class TalentClientState {
    public static TalentDataset dataset = new TalentDataset();
    public static Map<String, Integer> ranks = new LinkedHashMap<>();
    public static int points;
    public static int spent;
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
        points = payload.points;
        spent = payload.spent;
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

    public static void reset() {
        dataset = new TalentDataset();
        ranks = new LinkedHashMap<>();
        points = 0;
        spent = 0;
        canEdit = false;
        errors = new ArrayList<>();
        warnings = new ArrayList<>();
    }
}
