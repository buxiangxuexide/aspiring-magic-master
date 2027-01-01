package com.talentatlas.player;

import com.talentatlas.data.TalentDataset;
import com.talentatlas.data.TalentNode;
import com.talentatlas.data.TalentTree;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-player talent progress. Stored in world saved data (keyed by player UUID). */
public final class PlayerTalentData {
    /** treeId -> unspent points owned by that page. Pools are independent. */
    public final Map<String, Integer> pointsByTree = new LinkedHashMap<>();
    /** treeId -> points spent on current ranks in that page; refunded on reset to the same page. */
    public final Map<String, Integer> spentByTree = new LinkedHashMap<>();
    /** "treeId|ruleId" -> progress towards the next reward of a point rule. */
    public final Map<String, Integer> ruleProgress = new LinkedHashMap<>();
    /** "type|target" (target "*" = any) -> lifetime progress for node trigger prerequisites. */
    public final Map<String, Integer> triggerProgress = new LinkedHashMap<>();
    /** Last biome id the player was seen in; used by the biome_visit trigger. Empty = not checked yet. */
    public String lastBiome = "";
    /** "treeId:talentId" -> owned rank. */
    public final Map<String, Integer> ranks = new LinkedHashMap<>();
    /** Tags this talent system granted; used to reconcile them safely. */
    public final Set<String> autoTags = new LinkedHashSet<>();
    /** "attributeId|uuid" pairs of transient attribute modifiers we currently applied. */
    public final List<String> appliedModifiers = new ArrayList<>();

    /** Older saves stored one global pool. It is migrated into the first page on first use. */
    private boolean poolsMigrated = false;
    private int legacyPoints = 0;
    private int legacySpent = 0;

    public int rank(String key) {
        return ranks.getOrDefault(key, 0);
    }

    public int totalRanks() {
        int n = 0;
        for (int r : ranks.values()) n += r;
        return n;
    }

    public int ranksInTree(String treeId) {
        int n = 0;
        String prefix = (treeId == null ? "" : treeId) + ":";
        for (Map.Entry<String, Integer> e : ranks.entrySet()) {
            if (e.getKey().startsWith(prefix)) n += e.getValue();
        }
        return n;
    }

    public int points(String treeId) {
        return treeId == null ? 0 : Math.max(0, pointsByTree.getOrDefault(treeId, 0));
    }

    public int spent(String treeId) {
        return treeId == null ? 0 : Math.max(0, spentByTree.getOrDefault(treeId, 0));
    }

    public void setPoints(String treeId, int value) {
        if (treeId == null || treeId.isEmpty()) return;
        pointsByTree.put(treeId, Math.max(0, value));
    }

    public void addPoints(String treeId, int delta) {
        if (treeId == null || treeId.isEmpty()) return;
        setPoints(treeId, points(treeId) + delta);
    }

    public int totalPoints() {
        int n = 0;
        for (int p : pointsByTree.values()) n += Math.max(0, p);
        return n;
    }

    public int totalSpent() {
        int n = 0;
        for (int p : spentByTree.values()) n += Math.max(0, p);
        return n;
    }

    public boolean poolsMigrated() {
        return poolsMigrated;
    }

    /** Marks a brand-new player as already using page pools (their starting points are seeded by the caller). */
    public void markPoolsInitialized() {
        poolsMigrated = true;
        legacyPoints = 0;
        legacySpent = 0;
    }

    /**
     * Converts the pre-page-pool save format exactly once. The old global point balance goes
     * to the first page; spent points are derived per page from the owned ranks and current
     * costs, preserving the existing single-page behaviour.
     */
    public void ensureMigrated(TalentDataset ds) {
        if (poolsMigrated) return;
        if (ds == null || ds.trees.isEmpty()) return;
        pointsByTree.clear();
        spentByTree.clear();
        TalentTree first = ds.trees.get(0);
        pointsByTree.put(first.id, Math.max(0, legacyPoints));
        for (TalentTree tree : ds.trees) {
            int spent = 0;
            for (TalentNode node : tree.talents) {
                spent += rank(node.key(tree.id)) * Math.max(0, node.cost);
            }
            spentByTree.put(tree.id, spent);
        }
        int computed = totalSpent();
        if (legacySpent > computed) {
            spentByTree.put(first.id, spent(first.id) + (legacySpent - computed));
        }
        poolsMigrated = true;
        legacyPoints = 0;
        legacySpent = 0;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("poolsMigrated", poolsMigrated);
        tag.put("pointsByTree", intMap(pointsByTree));
        tag.put("spentByTree", intMap(spentByTree));
        tag.put("ruleProgress", intMap(ruleProgress));
        tag.put("triggerProgress", intMap(triggerProgress));
        tag.putString("lastBiome", lastBiome == null ? "" : lastBiome);
        // Keep the old aggregate fields for readers of older builds. The new loader ignores
        // them whenever poolsMigrated is present.
        tag.putInt("points", totalPoints());
        tag.putInt("spent", totalSpent());
        CompoundTag ranksTag = new CompoundTag();
        for (Map.Entry<String, Integer> e : ranks.entrySet()) ranksTag.putInt(e.getKey(), e.getValue());
        tag.put("ranks", ranksTag);
        tag.put("autoTags", stringList(autoTags));
        tag.put("appliedModifiers", stringList(appliedModifiers));
        return tag;
    }

    public static PlayerTalentData load(CompoundTag tag) {
        PlayerTalentData data = new PlayerTalentData();
        if (tag.contains("poolsMigrated")) {
            data.poolsMigrated = tag.getBoolean("poolsMigrated");
            readIntMap(tag.getCompound("pointsByTree"), data.pointsByTree);
            readIntMap(tag.getCompound("spentByTree"), data.spentByTree);
        } else {
            data.poolsMigrated = false;
            data.legacyPoints = Math.max(0, tag.getInt("points"));
            data.legacySpent = Math.max(0, tag.getInt("spent"));
        }
        readIntMap(tag.getCompound("ruleProgress"), data.ruleProgress);
        readIntMap(tag.getCompound("triggerProgress"), data.triggerProgress);
        // Older saves have no lastBiome: getString returns "" for a missing key.
        data.lastBiome = tag.getString("lastBiome");
        CompoundTag ranksTag = tag.getCompound("ranks");
        for (String key : ranksTag.getAllKeys()) {
            int r = ranksTag.getInt(key);
            if (r > 0) data.ranks.put(key, r);
        }
        readStrings(tag.getList("autoTags", 8), data.autoTags);
        readStrings(tag.getList("appliedModifiers", 8), data.appliedModifiers);
        return data;
    }

    private static CompoundTag intMap(Map<String, Integer> values) {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<String, Integer> e : values.entrySet()) {
            tag.putInt(e.getKey(), Math.max(0, e.getValue() == null ? 0 : e.getValue()));
        }
        return tag;
    }

    private static void readIntMap(CompoundTag tag, Map<String, Integer> out) {
        for (String key : tag.getAllKeys()) {
            int value = tag.getInt(key);
            if (value > 0) out.put(key, value);
        }
    }

    private static ListTag stringList(Iterable<String> values) {
        ListTag list = new ListTag();
        for (String value : values) list.add(StringTag.valueOf(value));
        return list;
    }

    private static void readStrings(ListTag list, java.util.Collection<String> out) {
        for (int i = 0; i < list.size(); i++) {
            String s = list.getString(i);
            if (s != null && !s.isEmpty()) out.add(s);
        }
    }

    public static String key(UUID id) {
        return id.toString();
    }
}
