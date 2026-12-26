package com.irontalents.player;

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
    /** Unspent talent points. */
    public int points;
    /** Points actually spent on current ranks; refunded on reset. */
    public int spent;
    /** "treeId:talentId" -> owned rank. */
    public final Map<String, Integer> ranks = new LinkedHashMap<>();
    /** Spells and tags this talent system granted; used to reconcile them safely. */
    public final Set<String> autoSpells = new LinkedHashSet<>();
    public final Set<String> autoTags = new LinkedHashSet<>();
    /** "attributeId|uuid" pairs of transient attribute modifiers we currently applied. */
    public final List<String> appliedModifiers = new ArrayList<>();

    public int rank(String key) {
        return ranks.getOrDefault(key, 0);
    }

    public int totalRanks() {
        int n = 0;
        for (int r : ranks.values()) n += r;
        return n;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("points", points);
        tag.putInt("spent", spent);
        CompoundTag ranksTag = new CompoundTag();
        for (Map.Entry<String, Integer> e : ranks.entrySet()) ranksTag.putInt(e.getKey(), e.getValue());
        tag.put("ranks", ranksTag);
        tag.put("autoSpells", stringList(autoSpells));
        tag.put("autoTags", stringList(autoTags));
        tag.put("appliedModifiers", stringList(appliedModifiers));
        return tag;
    }

    public static PlayerTalentData load(CompoundTag tag) {
        PlayerTalentData data = new PlayerTalentData();
        data.points = tag.getInt("points");
        data.spent = tag.getInt("spent");
        CompoundTag ranksTag = tag.getCompound("ranks");
        for (String key : ranksTag.getAllKeys()) {
            int r = ranksTag.getInt(key);
            if (r > 0) data.ranks.put(key, r);
        }
        readStrings(tag.getList("autoSpells", 8), data.autoSpells);
        readStrings(tag.getList("autoTags", 8), data.autoTags);
        readStrings(tag.getList("appliedModifiers", 8), data.appliedModifiers);
        if (data.points < 0) data.points = 0;
        if (data.spent < 0) data.spent = 0;
        return data;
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
