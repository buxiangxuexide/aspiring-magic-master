package com.irontalents.player;

import com.irontalents.IronTalents;
import com.irontalents.data.TalentDataManager;
import com.irontalents.data.TalentDataset;
import com.irontalents.data.TalentNode;
import com.irontalents.data.TalentTree;
import com.irontalents.data.TalentTrigger;
import com.irontalents.network.ModNetwork;
import net.minecraft.advancements.Advancement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Server-side trigger engine. All state is persisted in {@link PlayerTalentData}:
 *  - point rules accumulate per rule and award the owning page's point pool;
 *  - node trigger prerequisites accumulate by (type, target) and never reset on talent reset.
 */
public final class TalentTriggers {
    /** Matches the validator's maximum count, and keeps lifetime counters bounded. */
    private static final int MAX_PROGRESS = 1_000_000;
    private static final long MAX_POINTS = 1_000_000_000L;

    private record RuleRef(TalentTree tree, TalentTrigger rule) {
    }

    private record NodeRef(TalentTree tree, TalentNode node) {
    }

    private static TalentDataset indexedDataset;
    private static Map<String, List<RuleRef>> rulesByType = new HashMap<>();
    private static Map<String, Map<String, List<NodeRef>>> nodeRefsByType = new HashMap<>();

    private TalentTriggers() {
    }

    /** Called after the author dataset is reloaded or saved. */
    public static void invalidate() {
        indexedDataset = null;
        rulesByType = new HashMap<>();
        nodeRefsByType = new HashMap<>();
    }

    private static void ensureIndex() {
        TalentDataset ds = TalentDataManager.get();
        if (ds == indexedDataset) return;
        indexedDataset = ds;
        rulesByType = new HashMap<>();
        nodeRefsByType = new HashMap<>();
        if (ds == null) return;
        for (TalentTree tree : ds.trees) {
            if (tree == null) continue;
            if (tree.pointRules != null) {
                for (TalentTrigger rule : tree.pointRules) {
                    if (rule == null || !TalentTrigger.isValidType(rule.type)) continue;
                    rulesByType.computeIfAbsent(rule.type, k -> new ArrayList<>()).add(new RuleRef(tree, rule));
                }
            }
            for (TalentNode node : tree.talents) {
                if (node == null || node.triggerRequires == null) continue;
                for (TalentTrigger trigger : node.triggerRequires) {
                    if (trigger == null || !TalentTrigger.isValidType(trigger.type)) continue;
                    String key = trigger.isXp() ? TalentTrigger.ANY : trigger.normalizedTarget();
                    nodeRefsByType.computeIfAbsent(trigger.type, k -> new HashMap<>())
                            .computeIfAbsent(key, k -> new ArrayList<>()).add(new NodeRef(tree, node));
                }
            }
        }
    }

    public static boolean triggerRequirementsMet(ServerPlayer player, PlayerTalentData pd, TalentNode node) {
        if (node == null || node.triggerRequires == null || node.triggerRequires.isEmpty()) return true;
        for (TalentTrigger trigger : node.triggerRequires) {
            if (trigger == null || !TalentTrigger.isValidType(trigger.type)) return false;
            if (trigger.isAdvancement()) {
                if (!advancementMet(player, trigger)) return false;
            } else {
                int have = pd.triggerProgress.getOrDefault(progressKey(trigger.type, triggerProgressTarget(trigger)), 0);
                if (have < Math.max(1, trigger.count)) return false;
            }
        }
        return true;
    }

    /** Keys of nodes whose trigger prerequisites are currently satisfied. */
    public static Set<String> readyNodeKeys(ServerPlayer player, PlayerTalentData pd, TalentDataset ds) {
        Set<String> out = new LinkedHashSet<>();
        if (ds == null) return out;
        for (TalentTree tree : ds.trees) {
            if (tree == null) continue;
            for (TalentNode node : tree.talents) {
                if (node == null || node.triggerRequires == null || node.triggerRequires.isEmpty()) continue;
                if (triggerRequirementsMet(player, pd, node)) out.add(node.key(tree.id));
            }
        }
        return out;
    }

    private static String triggerProgressTarget(TalentTrigger trigger) {
        return trigger.isXp() ? TalentTrigger.ANY : trigger.normalizedTarget();
    }

    private static String progressKey(String type, String target) {
        String t = target == null || target.isBlank() ? TalentTrigger.ANY : target.trim();
        return type + "|" + t;
    }

    public static boolean advancementMet(ServerPlayer player, TalentTrigger trigger) {
        if (player == null || trigger == null || !trigger.isAdvancement()) return false;
        try {
            if (trigger.targetIsAny()) {
                for (Advancement adv : player.server.getAdvancements().getAllAdvancements()) {
                    if (player.getAdvancements().getOrStartProgress(adv).isDone()) return true;
                }
                return false;
            }
            ResourceLocation rl = ResourceLocation.tryParse(trigger.normalizedTarget());
            if (rl == null) return false;
            Advancement adv = player.server.getAdvancements().getAdvancement(rl);
            return adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
        } catch (Throwable t) {
            IronTalents.LOGGER.warn("[憧憬成为魔法大师] Advancement trigger check failed: {}", t.toString());
            return false;
        }
    }

    /**
     * Entry point for every server gameplay event. No player data is touched unless a
     * configured point rule or trigger prerequisite can match this event.
     */
    public static void fire(ServerPlayer player, String type, String target, int amount) {
        if (player == null || !TalentTrigger.isValidType(type) || amount <= 0) return;
        ensureIndex();
        String canonical = TalentTrigger.XP_GAIN.equals(type) || target == null || target.isBlank()
                ? TalentTrigger.ANY : target.trim();
        List<RuleRef> rules = rulesByType.get(type);
        Map<String, List<NodeRef>> refs = nodeRefsByType.get(type);
        if ((rules == null || rules.isEmpty()) && (refs == null || refs.isEmpty())) return;

        List<RuleRef> matchedRules = new ArrayList<>();
        if (rules != null) {
            for (RuleRef ref : rules) {
                if (ruleMatches(ref.rule, canonical)) matchedRules.add(ref);
            }
        }
        LinkedHashSet<NodeRef> affected = new LinkedHashSet<>();
        if (refs != null) {
            addRefs(affected, refs.get(TalentTrigger.ANY));
            if (!TalentTrigger.ANY.equals(canonical)) addRefs(affected, refs.get(canonical));
        }
        if (matchedRules.isEmpty() && affected.isEmpty()) return;

        PlayerTalentData pd = TalentService.data(player);
        boolean changed = false;
        boolean pointsChanged = false;
        boolean readyChanged = false;
        boolean advancement = TalentTrigger.ADVANCEMENT.equals(type);

        LinkedHashSet<NodeRef> readyBefore = new LinkedHashSet<>();
        if (!advancement) {
            for (NodeRef ref : affected) {
                if (triggerRequirementsMet(player, pd, ref.node)) readyBefore.add(ref);
            }
            // Accumulate lifetime progress for every prerequisite key this event contributes to.
            if (refs != null) {
                List<String> keys = new ArrayList<>();
                if (refs.containsKey(TalentTrigger.ANY)) keys.add(TalentTrigger.ANY);
                if (!TalentTrigger.ANY.equals(canonical) && refs.containsKey(canonical)) keys.add(canonical);
                for (String key : keys) {
                    String pk = progressKey(type, key);
                    int cur = pd.triggerProgress.getOrDefault(pk, 0);
                    long next = Math.min(MAX_PROGRESS, (long) cur + amount);
                    if (next > cur) {
                        pd.triggerProgress.put(pk, (int) next);
                        changed = true;
                    }
                }
            }
        }

        for (RuleRef ref : matchedRules) {
            TalentTrigger rule = ref.rule;
            if (rule.id == null || rule.id.isBlank()) continue;
            int points = Math.max(1, rule.points);
            if (advancement) {
                if (awardCapped(pd, ref.tree.id, points)) pointsChanged = true;
                changed = true;
                continue;
            }
            int count = Math.max(1, rule.count);
            String rk = ruleKey(ref.tree.id, rule.id);
            int before = pd.ruleProgress.getOrDefault(rk, 0);
            long progress = (long) before + amount;
            long rewards = progress / count;
            int remainder = (int) (progress % count);
            if (rewards > 0) {
                long bonus = rewards * (long) points;
                if (awardCapped(pd, ref.tree.id, bonus)) pointsChanged = true;
            }
            if (remainder != before || rewards > 0) {
                pd.ruleProgress.put(rk, remainder);
                changed = true;
            }
        }

        if (advancement) {
            // AdvancementEarnEvent fires after the player's progress is updated. A sync here
            // refreshes newly unlocked gated nodes; extra syncs on achievements are cheap.
            for (NodeRef ref : affected) {
                if (triggerRequirementsMet(player, pd, ref.node)) readyChanged = true;
            }
        } else {
            for (NodeRef ref : affected) {
                if (!readyBefore.contains(ref) && triggerRequirementsMet(player, pd, ref.node)) {
                    readyChanged = true;
                }
            }
        }

        if (changed) WorldTalentData.get(player.server).setDirty();
        if (pointsChanged || readyChanged) ModNetwork.sendSync(player);
    }

    private static void addRefs(Set<NodeRef> out, List<NodeRef> refs) {
        if (refs != null) out.addAll(refs);
    }

    private static String ruleKey(String treeId, String ruleId) {
        return treeId + "|" + ruleId;
    }

    private static boolean ruleMatches(TalentTrigger rule, String target) {
        if (!rule.usesTarget()) return true;
        return rule.targetIsAny() || rule.normalizedTarget().equals(target);
    }

    /** Returns true when at least one point was actually added (the pool is capped). */
    private static boolean awardCapped(PlayerTalentData pd, String treeId, long bonus) {
        if (treeId == null || treeId.isEmpty() || bonus <= 0) return false;
        long cur = pd.points(treeId);
        long next = Math.min(MAX_POINTS, cur + bonus);
        if (next <= cur) return false;
        pd.pointsByTree.put(treeId, (int) next);
        return true;
    }
}
