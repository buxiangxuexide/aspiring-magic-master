package com.talentatlas.player;

import com.talentatlas.data.Requirement;
import com.talentatlas.data.TalentDataManager;
import com.talentatlas.data.TalentDataset;
import com.talentatlas.data.TalentNode;
import com.talentatlas.data.TalentTree;
import com.talentatlas.i18n.Phrase;
import com.talentatlas.network.ModNetwork;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Server-authoritative actions: learn, reset, grant, point management and synchronisation. */
public final class TalentService {
    private TalentService() {
    }

    public static final class OpResult {
        public final boolean ok;
        public final Phrase message;

        public OpResult(boolean ok, Phrase message) {
            this.ok = ok;
            this.message = message;
        }
    }

    public static OpResult ok(String key, Object... args) {
        return new OpResult(true, new Phrase(key, args));
    }

    public static OpResult fail(String key, Object... args) {
        return new OpResult(false, new Phrase(key, args));
    }

    public static PlayerTalentData data(ServerPlayer player) {
        WorldTalentData world = WorldTalentData.get(player.server);
        PlayerTalentData pd = world.getOrCreate(player);
        if (!pd.poolsMigrated()) {
            pd.ensureMigrated(TalentDataManager.get());
            if (pd.poolsMigrated()) world.setDirty();
        }
        return pd;
    }

    public static boolean canEdit(ServerPlayer player) {
        if (player.hasPermissions(2)) return true;
        return player.server != null && player.server.isSingleplayerOwner(player.getGameProfile());
    }

    public static ModNetwork.SyncPayload buildSync(ServerPlayer player) {
        PlayerTalentData pd = data(player);
        // Bring the persisted player_level threshold up to date before building the ready set,
        // so a player who is already above the level sees the node as learnable after login,
        // respawn or a data reload. (No sync is triggered from here; this payload carries it.)
        TalentTriggers.updatePlayerLevel(player);
        return new ModNetwork.SyncPayload(
                TalentDataManager.datasetJson(),
                new LinkedHashMap<>(pd.ranks),
                new LinkedHashMap<>(pd.pointsByTree),
                new LinkedHashMap<>(pd.spentByTree),
                TalentTriggers.readyNodeKeys(player, pd, TalentDataManager.get()),
                canEdit(player),
                new ArrayList<>(TalentDataManager.errors()),
                new ArrayList<>(TalentDataManager.warnings()));
    }

    public static void syncPlayer(ServerPlayer player) {
        ModNetwork.sendSync(player);
    }

    public static void sendOpen(ServerPlayer player, boolean startEditing) {
        syncPlayer(player);
        ModNetwork.sendOpenScreen(player, startEditing && canEdit(player));
    }

    public static boolean prerequisitesMet(PlayerTalentData pd, TalentTree tree, TalentNode node) {
        if (node.requires != null && !node.requires.isEmpty()) {
            if (node.requireModeIsAny()) {
                boolean anyMet = false;
                for (Requirement req : node.requires) {
                    if (requirementMet(pd, tree, req)) {
                        anyMet = true;
                        break;
                    }
                }
                if (!anyMet) return false;
            } else {
                for (Requirement req : node.requires) {
                    if (!requirementMet(pd, tree, req)) return false;
                }
            }
        }
        // blocked_by is a negative condition: satisfying any entry forbids further learning/ranking.
        return satisfiedBlockingRequirement(pd, tree, node) == null;
    }

    private static boolean requirementMet(PlayerTalentData pd, TalentTree tree, Requirement req) {
        if (req == null) return false;
        TalentNode target = tree.findNode(req.id);
        if (target == null) return false;
        return pd.rank(target.key(tree.id)) >= req.rank;
    }

    /** First blocked_by entry already satisfied by the player, or null when none blocks the node. */
    public static Requirement satisfiedBlockingRequirement(PlayerTalentData pd, TalentTree tree, TalentNode node) {
        if (node == null || node.blockedBy == null || node.blockedBy.isEmpty()) return null;
        for (Requirement req : node.blockedBy) {
            if (requirementMet(pd, tree, req)) return req;
        }
        return null;
    }

    public static boolean prerequisitesMet(ServerPlayer player, PlayerTalentData pd, TalentTree tree, TalentNode node) {
        return prerequisitesMet(pd, tree, node) && TalentTriggers.triggerRequirementsMet(player, pd, node);
    }

    /** Player-initiated learn/rank-up. Server authoritative. */
    public static OpResult learn(ServerPlayer player, String treeId, String nodeId) {
        TalentDataset ds = TalentDataManager.get();
        TalentTree tree = ds.findTree(treeId);
        if (tree == null) return fail("天赋页不存在（数据可能已更新）");
        TalentNode node = tree.findNode(nodeId);
        if (node == null) return fail("天赋不存在（数据可能已更新）");

        WorldTalentData world = WorldTalentData.get(player.server);
        PlayerTalentData pd = data(player);
        String key = node.key(treeId);
        int rank = pd.rank(key);
        if (rank >= node.maxRank) return fail("该天赋已满级");
        if (!prerequisitesMet(player, pd, tree, node)) {
            Requirement blocked = satisfiedBlockingRequirement(pd, tree, node);
            if (blocked != null) {
                TalentNode blocker = tree.findNode(blocked.id);
                String blockerLabel = blocker == null ? blocked.id
                        : (blocker.name == null || blocker.name.isBlank() ? blocker.id : blocker.name);
                return fail("该天赋已被「%s」封锁，无法继续学习或升级", new Phrase(blockerLabel));
            }
            return fail("尚未满足前置条件");
        }
        if (pd.points(treeId) < node.cost) {
            return fail("天赋点不足：需要 %s 点，当前只有 %s 点", node.cost, pd.points(treeId));
        }

        pd.setPoints(treeId, pd.points(treeId) - node.cost);
        if (node.cost > 0) pd.spentByTree.merge(treeId, node.cost, Integer::sum);
        int newRank = rank + 1;
        pd.ranks.put(key, newRank);
        world.setDirty();

        TalentEffects.reconcile(player, pd);
        TalentEffects.runLearnCommands(player, node, newRank);
        world.setDirty();
        syncPlayer(player);

        if (node.maxRank > 1) {
            return ok("已学习「%s」（%s/%s 级），消耗 %s 点", new Phrase(node.name), newRank, node.maxRank, node.cost);
        }
        return ok("已学习「%s」，消耗 %s 点", new Phrase(node.name), node.cost);
    }

    /** Resets every tree for this player and refunds exactly the points recorded as spent. */
    public static OpResult reset(ServerPlayer player) {
        WorldTalentData world = WorldTalentData.get(player.server);
        PlayerTalentData pd = data(player);
        if (pd.ranks.isEmpty() && pd.totalSpent() == 0) return ok("当前没有已学习的天赋");

        int refund = pd.totalSpent();
        Map<String, Integer> previous = new LinkedHashMap<>(pd.ranks);
        pd.ranks.clear();
        for (Map.Entry<String, Integer> e : new ArrayList<>(pd.spentByTree.entrySet())) {
            if (e.getValue() != null && e.getValue() > 0) pd.addPoints(e.getKey(), e.getValue());
        }
        pd.spentByTree.clear();
        world.setDirty();

        TalentEffects.reconcile(player, pd);
        TalentDataset ds = TalentDataManager.get();
        for (Map.Entry<String, Integer> e : previous.entrySet()) {
            TalentNode node = ds.findNodeByKey(e.getKey());
            if (node != null) TalentEffects.runRevokeCommands(player, node, e.getValue());
        }
        world.setDirty();
        syncPlayer(player);
        return ok("已重置全部天赋，返还 %s 个天赋点", refund);
    }

    /** Admin grant: ignores prerequisites and points, does not change spent points. */
    public static OpResult grant(ServerPlayer player, String treeId, String nodeId) {
        TalentDataset ds = TalentDataManager.get();
        TalentTree tree = ds.findTree(treeId);
        if (tree == null) return fail("天赋页不存在：%s", treeId);
        TalentNode node = tree.findNode(nodeId);
        if (node == null) return fail("天赋不存在：%s", nodeId);

        WorldTalentData world = WorldTalentData.get(player.server);
        PlayerTalentData pd = data(player);
        String key = node.key(treeId);
        int rank = pd.rank(key);
        if (rank >= node.maxRank) return fail("该天赋已满级");
        int newRank = rank + 1;
        pd.ranks.put(key, newRank);
        world.setDirty();

        TalentEffects.reconcile(player, pd);
        TalentEffects.runLearnCommands(player, node, newRank);
        world.setDirty();
        syncPlayer(player);
        return ok("已直接授予「%s」第 %s 级（不消耗天赋点）", new Phrase(node.name), newRank);
    }

    public static int addPoints(ServerPlayer player, String treeId, int delta) {
        WorldTalentData world = WorldTalentData.get(player.server);
        PlayerTalentData pd = data(player);
        pd.addPoints(treeId, delta);
        world.setDirty();
        syncPlayer(player);
        return pd.points(treeId);
    }

    public static int setPoints(ServerPlayer player, String treeId, int value) {
        WorldTalentData world = WorldTalentData.get(player.server);
        PlayerTalentData pd = data(player);
        pd.setPoints(treeId, value);
        world.setDirty();
        syncPlayer(player);
        return pd.points(treeId);
    }

    // ------------------------------------------------------------------ lifecycle

    public static void onLogin(ServerPlayer player) {
        PlayerTalentData pd = data(player);
        TalentEffects.reconcile(player, pd);
        WorldTalentData.get(player.server).setDirty();
        syncPlayer(player);
    }

    public static void reapplyAndSync(ServerPlayer player) {
        PlayerTalentData pd = data(player);
        TalentEffects.reconcile(player, pd);
        WorldTalentData.get(player.server).setDirty();
        syncPlayer(player);
    }

    /** Called after the dataset changed (editor save, command reload). */
    public static void onConfigReloaded(MinecraftServer server) {
        TalentTriggers.invalidate();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        WorldTalentData world = WorldTalentData.get(server);
        for (ServerPlayer player : players) {
            PlayerTalentData pd = world.getOrCreate(player);
            TalentEffects.reconcile(player, pd);
            syncPlayer(player);
        }
        world.setDirty();
    }
}
