package com.talentatlas.player;

import com.talentatlas.TalentAtlas;
import com.talentatlas.data.TalentDataManager;
import com.talentatlas.data.TalentDataset;
import com.talentatlas.data.TalentNode;
import com.talentatlas.data.TalentTree;
import com.talentatlas.data.TalentTrigger;
import com.talentatlas.network.ModNetwork;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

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

    private record TagRef(String key, ResourceLocation tagId) {
    }

    private static TalentDataset indexedDataset;
    private static Map<String, List<RuleRef>> rulesByType = new HashMap<>();
    private static Map<String, Map<String, List<NodeRef>>> nodeRefsByType = new HashMap<>();
    /** Distinct configured "#tag" targets per trigger type; lets fire() probe only those tags. */
    private static Map<String, List<TagRef>> tagsByType = new HashMap<>();

    private TalentTriggers() {
    }

    /** Called after the author dataset is reloaded or saved. */
    public static void invalidate() {
        indexedDataset = null;
        rulesByType = new HashMap<>();
        nodeRefsByType = new HashMap<>();
        tagsByType = new HashMap<>();
    }

    private static void ensureIndex() {
        TalentDataset ds = TalentDataManager.get();
        if (ds == indexedDataset) return;
        indexedDataset = ds;
        rulesByType = new HashMap<>();
        nodeRefsByType = new HashMap<>();
        tagsByType = new HashMap<>();
        if (ds == null) return;
        for (TalentTree tree : ds.trees) {
            if (tree == null) continue;
            if (tree.pointRules != null) {
                for (TalentTrigger rule : tree.pointRules) {
                    if (rule == null || !TalentTrigger.isValidType(rule.type)) continue;
                    rulesByType.computeIfAbsent(rule.type, k -> new ArrayList<>()).add(new RuleRef(tree, rule));
                    indexTagTarget(rule);
                }
            }
            for (TalentNode node : tree.talents) {
                if (node == null || node.triggerRequires == null) continue;
                for (TalentTrigger trigger : node.triggerRequires) {
                    if (trigger == null || !TalentTrigger.isValidType(trigger.type)) continue;
                    String key = trigger.usesTarget() ? trigger.normalizedTarget() : TalentTrigger.ANY;
                    nodeRefsByType.computeIfAbsent(trigger.type, k -> new HashMap<>())
                            .computeIfAbsent(key, k -> new ArrayList<>()).add(new NodeRef(tree, node));
                    indexTagTarget(trigger);
                }
            }
        }
    }

    /** Records a configured "#tag" target once per type; malformed tags are skipped here (validation reports them). */
    private static void indexTagTarget(TalentTrigger trigger) {
        if (!trigger.usesTarget() || !TalentTrigger.supportsTagTarget(trigger.type) || !trigger.targetIsTag()) return;
        String key = trigger.normalizedTarget();
        String rawTagId = TalentTrigger.tagId(key);
        ResourceLocation tagId = rawTagId == null ? null : ResourceLocation.tryParse(rawTagId);
        if (tagId == null) return;
        List<TagRef> refs = tagsByType.computeIfAbsent(trigger.type, k -> new ArrayList<>());
        for (TagRef ref : refs) {
            if (ref.key().equals(key)) return;
        }
        refs.add(new TagRef(key, tagId));
    }

    public static boolean triggerRequirementsMet(ServerPlayer player, PlayerTalentData pd, TalentNode node) {
        if (node == null || node.triggerRequires == null || node.triggerRequires.isEmpty()) return true;
        boolean any = node.triggerModeIsAny();
        for (TalentTrigger trigger : node.triggerRequires) {
            boolean met = singleTriggerMet(player, pd, trigger);
            if (any && met) return true;
            if (!any && !met) return false;
        }
        // "any" mode: the list is non-empty and none of its entries is valid and satisfied.
        return !any;
    }

    /** One prerequisite entry counts as satisfied; invalid entries are never satisfied. */
    private static boolean singleTriggerMet(ServerPlayer player, PlayerTalentData pd, TalentTrigger trigger) {
        if (trigger == null || !TalentTrigger.isValidType(trigger.type)) return false;
        if (trigger.isAdvancement()) return advancementMet(player, trigger);
        if (trigger.isPlayerLevel()) {
            // Level is a threshold, not an accumulated event count. Progress stores the highest
            // level seen (refreshed on login and on level changes); the live level is also
            // consulted so a node is immediately ready as soon as the threshold is reached.
            int need = Math.max(1, trigger.count);
            int recorded = pd.triggerProgress.getOrDefault(
                    progressKey(TalentTrigger.PLAYER_LEVEL, TalentTrigger.ANY), 0);
            return Math.max(player.experienceLevel, recorded) >= need;
        }
        int have = pd.triggerProgress.getOrDefault(progressKey(trigger.type, triggerProgressTarget(trigger)), 0);
        return have >= Math.max(1, trigger.count);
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
        return trigger.usesTarget() ? trigger.normalizedTarget() : TalentTrigger.ANY;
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
            TalentAtlas.LOGGER.warn("[天赋星图] Advancement trigger check failed: {}", t.toString());
            return false;
        }
    }

    /**
     * Entry point for every server gameplay event. No player data is touched unless a
     * configured point rule or trigger prerequisite can match this event.
     */
    public static void fire(ServerPlayer player, String type, String target, int amount) {
        if (player == null || !TalentTrigger.isValidType(type) || amount <= 0) return;
        if (TalentTrigger.PLAYER_LEVEL.equals(type)) {
            // player_level is a threshold rather than an accumulating counter; never add
            // "amount" to it (that would count level-ups instead of the reached level).
            if (updatePlayerLevel(player)) ModNetwork.sendSync(player);
            return;
        }
        ensureIndex();
        String canonical = TalentTrigger.ignoresTarget(type) || target == null || target.isBlank()
                ? TalentTrigger.ANY : target.trim();
        List<RuleRef> rules = rulesByType.get(type);
        Map<String, List<NodeRef>> refs = nodeRefsByType.get(type);
        if ((rules == null || rules.isEmpty()) && (refs == null || refs.isEmpty())) return;

        // Canonical keys this event contributes to: ANY, the actual ID, and every configured
        // tag target whose tag contains the actual ID. Tag lookups happen only for types that
        // support tags, and only for tag targets that the current dataset actually configures.
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        keys.add(TalentTrigger.ANY);
        if (!TalentTrigger.ANY.equals(canonical)) keys.add(canonical);
        List<TagRef> tagRefs = tagsByType.get(type);
        if (tagRefs != null && !tagRefs.isEmpty() && !TalentTrigger.ANY.equals(canonical)) {
            for (TagRef tagRef : tagRefs) {
                if (tagContains(player, type, canonical, tagRef.tagId())) keys.add(tagRef.key());
            }
        }

        List<RuleRef> matchedRules = new ArrayList<>();
        if (rules != null) {
            for (RuleRef ref : rules) {
                if (ruleMatches(ref.rule, keys)) matchedRules.add(ref);
            }
        }
        LinkedHashSet<NodeRef> affected = new LinkedHashSet<>();
        if (refs != null) {
            for (String key : keys) addRefs(affected, refs.get(key));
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
                for (String key : keys) {
                    if (!refs.containsKey(key)) continue;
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

    /** keys holds every canonical key (ANY, actual ID, matched #tags) this event counts toward. */
    private static boolean ruleMatches(TalentTrigger rule, Set<String> keys) {
        if (!rule.usesTarget()) return true;
        return rule.targetIsAny() || keys.contains(rule.normalizedTarget());
    }

    /**
     * Whether the actual event ID belongs to the given tag. Only the registry of the
     * trigger's own kind is touched; unsupported types, unknown IDs and missing tags are false.
     * Tag contents are always read from the live registry, so /reload picks up tag changes.
     */
    private static boolean tagContains(ServerPlayer player, String type, String actualId, ResourceLocation tagId) {
        ResourceLocation id = ResourceLocation.tryParse(actualId);
        if (id == null) return false;
        try {
            return switch (type) {
                case TalentTrigger.BLOCK_PLACE, TalentTrigger.BLOCK_BREAK, TalentTrigger.BLOCK_INTERACT ->
                        inTag(BuiltInRegistries.BLOCK, Registries.BLOCK, id, tagId);
                case TalentTrigger.ITEM_USE, TalentTrigger.ITEM_PICKUP, TalentTrigger.ITEM_CRAFTED,
                        TalentTrigger.ITEM_SMELTED, TalentTrigger.ITEM_EQUIP ->
                        inTag(BuiltInRegistries.ITEM, Registries.ITEM, id, tagId);
                case TalentTrigger.ENTITY_KILL, TalentTrigger.ENTITY_INTERACT, TalentTrigger.ENTITY_HIT ->
                        inTag(BuiltInRegistries.ENTITY_TYPE, Registries.ENTITY_TYPE, id, tagId);
                case TalentTrigger.BIOME_VISIT -> inTag(
                        player.server.registryAccess().registryOrThrow(Registries.BIOME),
                        Registries.BIOME, id, tagId);
                default -> false;
            };
        } catch (Throwable t) {
            TalentAtlas.LOGGER.warn("[天赋星图] Tag trigger check failed for {} / {}: {}", type, tagId, t.toString());
            return false;
        }
    }

    /** True when the current dataset configures at least one point rule or node prerequisite of this type. */
    public static boolean isConfigured(String type) {
        if (!TalentTrigger.isValidType(type)) return false;
        ensureIndex();
        List<RuleRef> rules = rulesByType.get(type);
        if (rules != null && !rules.isEmpty()) return true;
        Map<String, List<NodeRef>> refs = nodeRefsByType.get(type);
        return refs != null && !refs.isEmpty();
    }

    /**
     * Refreshes the player_level threshold state from the player's current experience level.
     * The stored {@code player_level|*} progress is the highest level seen, so dropping a level
     * and reaching it again does not count twice. Point rules of this type pay exactly once when
     * their {@code count} level is first reached (their ruleProgress entry is a 0/1 claimed flag).
     *
     * @return true when a point total or node readiness changed and clients should be re-synced
     */
    public static boolean updatePlayerLevel(ServerPlayer player) {
        if (player == null) return false;
        ensureIndex();
        List<RuleRef> rules = rulesByType.get(TalentTrigger.PLAYER_LEVEL);
        Map<String, List<NodeRef>> refs = nodeRefsByType.get(TalentTrigger.PLAYER_LEVEL);
        if ((rules == null || rules.isEmpty()) && (refs == null || refs.isEmpty())) return false;

        PlayerTalentData pd = TalentService.data(player);
        String pk = progressKey(TalentTrigger.PLAYER_LEVEL, TalentTrigger.ANY);
        int before = pd.triggerProgress.getOrDefault(pk, 0);
        int reached = Math.min(MAX_PROGRESS, Math.max(before, Math.max(0, player.experienceLevel)));
        boolean changed = false;
        boolean pointsChanged = false;
        if (reached > before) {
            pd.triggerProgress.put(pk, reached);
            changed = true;
        }

        if (rules != null) {
            for (RuleRef ref : rules) {
                TalentTrigger rule = ref.rule;
                if (rule.id == null || rule.id.isBlank()) continue;
                if (reached < Math.max(1, rule.count)) continue;
                String rk = ruleKey(ref.tree.id, rule.id);
                if (pd.ruleProgress.getOrDefault(rk, 0) > 0) continue;
                int points = Math.max(1, rule.points);
                if (awardCapped(pd, ref.tree.id, points)) {
                    pd.ruleProgress.put(rk, 1);
                    changed = true;
                    pointsChanged = true;
                }
            }
        }

        // Any increase of the reached level can unlock level-gated nodes, so ask clients to
        // rebuild their ready set. The node check itself is re-evaluated in buildSync.
        boolean readyChanged = reached > before && refs != null && !refs.isEmpty();
        if (changed) WorldTalentData.get(player.server).setDirty();
        return pointsChanged || readyChanged;
    }

    private static <T> boolean inTag(Registry<T> registry, ResourceKey<? extends Registry<T>> registryKey,
                                     ResourceLocation id, ResourceLocation tagId) {
        Holder.Reference<T> holder = registry.getHolder(ResourceKey.create(registryKey, id)).orElse(null);
        if (holder == null) return false;
        return registry.getTag(TagKey.create(registryKey, tagId))
                .map(tag -> tag.contains(holder))
                .orElse(false);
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
