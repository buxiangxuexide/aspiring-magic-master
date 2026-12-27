package com.irontalents.player;

import com.irontalents.IronTalents;
import com.irontalents.IronTalentsConfig;
import com.irontalents.data.TalentDataManager;
import com.irontalents.data.TalentDataset;
import com.irontalents.data.TalentTree;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * World-scoped persisted player talent data. Saved under
 * <world>/data/irontalents_players.dat (overworld data storage).
 */
public final class WorldTalentData extends SavedData {
    private static final String DATA_NAME = "irontalents_players";
    private final Map<UUID, PlayerTalentData> players = new HashMap<>();

    public WorldTalentData() {
    }

    public static WorldTalentData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(WorldTalentData::load, WorldTalentData::new, DATA_NAME);
    }

    public PlayerTalentData getOrCreate(ServerPlayer player) {
        PlayerTalentData existing = players.get(player.getUUID());
        if (existing != null) return existing;
        PlayerTalentData fresh = new PlayerTalentData();
        int starting = 0;
        try {
            starting = IronTalentsConfig.STARTING_POINTS.get();
        } catch (Exception e) {
            starting = 0;
        }
        fresh.markPoolsInitialized();
        TalentDataset ds = TalentDataManager.get();
        if (ds != null) {
            for (TalentTree tree : ds.trees) {
                fresh.pointsByTree.put(tree.id, Math.max(0, starting));
                fresh.spentByTree.put(tree.id, 0);
            }
        }
        players.put(player.getUUID(), fresh);
        setDirty();
        IronTalents.LOGGER.debug("[憧憬成为魔法大师] Created talent data for {} with {} starting point(s) per page",
                player.getGameProfile().getName(), starting);
        return fresh;
    }

    public PlayerTalentData peek(UUID uuid) {
        return players.get(uuid);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, PlayerTalentData> e : players.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", e.getKey().toString());
            entry.put("data", e.getValue().save());
            list.add(entry);
        }
        tag.put("players", list);
        return tag;
    }

    public static WorldTalentData load(CompoundTag tag) {
        WorldTalentData world = new WorldTalentData();
        ListTag list = tag.getList("players", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String id = entry.getString("id");
            try {
                UUID uuid = UUID.fromString(id);
                world.players.put(uuid, PlayerTalentData.load(entry.getCompound("data")));
            } catch (Exception e) {
                IronTalents.LOGGER.warn("[憧憬成为魔法大师] Ignoring malformed player talent entry: {}", id);
            }
        }
        return world;
    }
}
