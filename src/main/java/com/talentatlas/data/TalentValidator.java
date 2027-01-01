package com.talentatlas.data;

import com.talentatlas.i18n.L10n;
import com.talentatlas.i18n.Phrase;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Structural checks plus optional registry lookups (attribute/item). */
public final class TalentValidator {
    private static final Pattern ID = Pattern.compile("^[a-z0-9_.-]+$");

    private TalentValidator() {
    }

    public static final class Validation {
        public final List<Phrase> errors = new ArrayList<>();
        public final List<Phrase> warnings = new ArrayList<>();

        public boolean ok() {
            return errors.isEmpty();
        }

        public Phrase firstError() {
            return errors.isEmpty() ? null : errors.get(0);
        }

        private LinkedHashSet<Phrase> combined() {
            LinkedHashSet<Phrase> all = new LinkedHashSet<>();
            all.addAll(errors);
            all.addAll(warnings);
            return all;
        }

        /** English summary for logs. */
        public String summaryEnglish(int max) {
            return join(max, false);
        }

        /** Localized summary for the client UI. */
        public String summaryLocalized(int max) {
            return join(max, true);
        }

        private String join(int max, boolean local) {
            LinkedHashSet<Phrase> all = combined();
            StringBuilder sb = new StringBuilder();
            int n = 0;
            for (Phrase s : all) {
                if (n++ >= max) {
                    sb.append(local ? L10n.tr(" …（还有 %s 条）", all.size() - max)
                            : L10n.en(" …（还有 %s 条）", all.size() - max));
                    break;
                }
                if (sb.length() > 0) sb.append(local ? L10n.tr("；") : L10n.en("；"));
                sb.append(local ? s.resolve() : s.english());
            }
            return sb.toString();
        }
    }

    private static void err(List<Phrase> list, String key, Object... args) {
        list.add(new Phrase(key, args));
    }

    public static Validation validate(TalentDataset ds, boolean registryChecks) {
        Validation v = new Validation();
        if (ds == null) {
            err(v.errors, "数据集为空");
            return v;
        }
        Set<String> treeIds = new HashSet<>();
        for (int ti = 0; ti < ds.trees.size(); ti++) {
            TalentTree tree = ds.trees.get(ti);
            Phrase tw = new Phrase("第 %s 页", ti + 1);
            if (tree == null) {
                err(v.errors, "%s 为空", tw);
                continue;
            }
            if (tree.id == null || ResourceLocation.tryParse(tree.id) == null) {
                err(v.errors, "%s ID 必须是合法的命名空间 ID（例如 mypack:starter）→ %s", tw, tree.id);
            }
            if (!treeIds.add(tree.id)) err(v.errors, "%s：天赋页 ID 重复 → %s", tw, tree.id);
            String treeLabel = tree.name.isBlank() ? tree.id : tree.name;
            if (tree.name == null || tree.name.isBlank()) err(v.errors, "%s 的名称不能为空", tw);
            checkIcon(tree.icon, new Phrase("%s 的图标", tw), v, registryChecks);
            Set<String> ruleIds = new HashSet<>();
            for (int ri = 0; ri < tree.pointRules.size(); ri++) {
                TalentTrigger rule = tree.pointRules.get(ri);
                if (rule != null && rule.id != null && !rule.id.isBlank() && !ruleIds.add(rule.id)) {
                    err(v.errors, "%s：点数规则 ID 重复 → %s", tw, rule.id);
                }
                validateTrigger(rule, new Phrase("%s 的第 %s 条点数规则", tw, ri + 1), v, true, registryChecks);
            }

            Set<String> nodeIds = new HashSet<>();
            Map<String, TalentNode> byId = new HashMap<>();
            for (int ni = 0; ni < tree.talents.size(); ni++) {
                TalentNode node = tree.talents.get(ni);
                Phrase nw = new Phrase("%s → 第 %s 个天赋", treeLabel, ni + 1);
                if (node == null) {
                    err(v.errors, "%s 为空", nw);
                    continue;
                }
                String label = node.name.isBlank() ? node.id : node.name;
                Phrase ctx = new Phrase("%s → 「%s」", treeLabel, label);
                checkId(node.id, new Phrase("%s 的 ID", nw), v.errors);
                if (!nodeIds.add(node.id)) err(v.errors, "%s：天赋 ID 重复 → %s", ctx, node.id);
                if (node.name == null || node.name.isBlank()) err(v.errors, "%s：名称不能为空", ctx);
                if (node.cost < 0) err(v.errors, "%s：cost 不能小于 0", ctx);
                if (node.maxRank < 1) err(v.errors, "%s：max_rank 必须 ≥ 1", ctx);
                if (node.maxRank > 512) err(v.errors, "%s：max_rank 过大（最多 512）", ctx);
                if (Math.abs(node.x) > 100000 || Math.abs(node.y) > 100000) err(v.errors, "%s：坐标过大", ctx);
                String triggerMode = TalentNode.normalizeTriggerMode(node.triggerMode);
                if (!TalentNode.TRIGGER_MODE_ALL.equals(triggerMode) && !TalentNode.TRIGGER_MODE_ANY.equals(triggerMode)) {
                    err(v.errors, "%s：trigger_mode 只能是 all（全部满足）或 any（任意一个满足）→ %s", ctx, node.triggerMode);
                }
                String requireMode = TalentNode.normalizeRequireMode(node.requireMode);
                if (!TalentNode.REQUIRE_MODE_ALL.equals(requireMode) && !TalentNode.REQUIRE_MODE_ANY.equals(requireMode)) {
                    err(v.errors, "%s：require_mode 只能是 all（全部满足）或 any（任意一个满足）→ %s", ctx, node.requireMode);
                }
                if (node.texture != null && !node.texture.isBlank()) {
                    ResourceLocation textureId = ResourceLocation.tryParse(node.texture.trim());
                    if (textureId == null || !textureId.getPath().endsWith(".png")) {
                        err(v.errors, "%s：texture 必须是带命名空间的 PNG 贴图路径，例如 mypack:textures/gui/node.png", ctx);
                    }
                }
                checkIcon(node.icon, new Phrase("%s 的图标", ctx), v, registryChecks);
                byId.put(node.id, node);

                for (int ei = 0; ei < node.effects.size(); ei++) {
                    validateEffect(node.effects.get(ei), new Phrase("%s 的第 %s 个效果", ctx, ei + 1), v, registryChecks);
                }
                for (int tqi = 0; tqi < node.triggerRequires.size(); tqi++) {
                    validateTrigger(node.triggerRequires.get(tqi), new Phrase("%s 的第 %s 个触发前置", ctx, tqi + 1),
                            v, false, registryChecks);
                }
            }

            // Requirements: resolve after every node exists.
            for (TalentNode node : tree.talents) {
                if (node == null) continue;
                String label = node.name.isBlank() ? node.id : node.name;
                Phrase ctx = new Phrase("%s → 「%s」", treeLabel, label);
                Set<String> seen = new HashSet<>();
                for (Requirement req : node.requires) {
                    if (req == null || req.id == null || req.id.isBlank()) {
                        err(v.errors, "%s：前置 ID 不能为空", ctx);
                        continue;
                    }
                    if (req.id.equals(node.id)) err(v.errors, "%s：不能把自己作为前置", ctx);
                    if (!seen.add(req.id)) err(v.errors, "%s：前置重复 → %s", ctx, req.id);
                    TalentNode target = byId.get(req.id);
                    if (target == null) {
                        err(v.errors, "%s：前置不存在 → %s", ctx, req.id);
                    } else if (req.rank < 1) {
                        err(v.errors, "%s：前置 %s 的要求等级必须 ≥ 1", ctx, req.id);
                    } else if (req.rank > target.maxRank) {
                        err(v.errors, "%s：前置 %s 只开放到 %s 级，却要求 %s 级", ctx, req.id, target.maxRank, req.rank);
                    }
                }
                if (node.blockedBy != null) {
                    Set<String> blockedSeen = new HashSet<>();
                    for (Requirement req : node.blockedBy) {
                        if (req == null || req.id == null || req.id.isBlank()) {
                            err(v.errors, "%s：blocked_by ID 不能为空", ctx);
                            continue;
                        }
                        if (req.id.equals(node.id)) err(v.errors, "%s：不能把自己作为 blocked_by", ctx);
                        if (!blockedSeen.add(req.id)) err(v.errors, "%s：blocked_by 重复 → %s", ctx, req.id);
                        TalentNode target = byId.get(req.id);
                        if (target == null) {
                            err(v.errors, "%s：blocked_by 不存在 → %s", ctx, req.id);
                        } else if (req.rank < 1) {
                            err(v.errors, "%s：blocked_by %s 的要求等级必须 ≥ 1", ctx, req.id);
                        } else if (req.rank > target.maxRank) {
                            err(v.errors, "%s：blocked_by %s 只开放到 %s 级，却要求 %s 级", ctx, req.id, target.maxRank, req.rank);
                        }
                    }
                }
            }

            detectCycles(tree, v.errors);
        }
        // De-duplicate warnings but keep order.
        LinkedHashSet<Phrase> uniq = new LinkedHashSet<>(v.warnings);
        v.warnings.clear();
        v.warnings.addAll(uniq);
        return v;
    }

    private static void checkId(String id, Phrase what, List<Phrase> errors) {
        if (id == null || id.isBlank()) err(errors, "%s 不能为空", what);
        else if (!ID.matcher(id).matches()) err(errors, "%s 只能使用小写字母、数字、_、. 和 - → %s", what, id);
    }

    private static void checkIcon(String icon, Phrase what, Validation v, boolean registryChecks) {
        if (icon == null || icon.isBlank()) {
            err(v.errors, "%s 不能为空", what);
            return;
        }
        ResourceLocation rl = ResourceLocation.tryParse(icon);
        if (rl == null) {
            err(v.errors, "%s 不是合法的物品 ID → %s", what, icon);
            return;
        }
        if (registryChecks) {
            Item item = ForgeRegistries.ITEMS.getValue(rl);
            if (item == null || item == Items.AIR) {
                err(v.warnings, "%s对应的物品不存在 → %s（将显示占位图标）", what, icon);
            }
        }
    }

    public static void validateTrigger(TalentTrigger trigger, Phrase where, Validation v,
                                       boolean pointRule, boolean registryChecks) {
        if (trigger == null) {
            err(v.errors, "%s 为空", where);
            return;
        }
        String type = trigger.type == null ? "" : trigger.type;
        if (!TalentTrigger.isValidType(type)) {
            err(v.errors, "%s：未知触发器类型 → %s（支持 %s）", where, type,
                    String.join(" / ", TalentTrigger.TYPES));
            return;
        }
        if (pointRule) {
            checkId(trigger.id, new Phrase("%s 的 ID", where), v.errors);
            if (trigger.points < 1 || trigger.points > 1_000_000) {
                err(v.errors, "%s：points 必须在 1–1000000 之间", where);
            }
        }
        if (trigger.isAdvancement()) {
            if (trigger.count != 1) err(v.errors, "%s：成就触发器的 count 固定为 1（每个成就触发一次）", where);
        } else if (trigger.count < 1 || trigger.count > 1_000_000) {
            err(v.errors, "%s：count 必须在 1–1000000 之间", where);
        }

        if (trigger.usesTarget()) {
            String target = trigger.normalizedTarget();
            if (!TalentTrigger.ANY.equals(target)) {
                if (TalentTrigger.targetIsTag(target)) {
                    if (!TalentTrigger.supportsTagTarget(type)) {
                        err(v.errors, "%s：触发器 %s 不支持标签 target（仅方块 / 物品 / 实体类型 / 生物群系触发器可写 #标签）→ %s",
                                where, type, target);
                    } else if (!TalentTrigger.isValidTagTarget(target)) {
                        err(v.errors, "%s：target 标签必须是合法的标签 ID（例如 #minecraft:logs）→ %s", where, target);
                    }
                } else {
                    ResourceLocation rl = ResourceLocation.tryParse(target);
                    if (rl == null) {
                        err(v.errors, "%s：target 必须是合法的资源 ID（例如 minecraft:stone 或 minecraft:story/root），或留空 / * 表示任意",
                                where);
                    } else if (registryChecks) {
                        checkTriggerTarget(type, rl, target, where, v);
                    }
                }
            }
        }
    }

    private static void checkTriggerTarget(String type, ResourceLocation rl, String target,
                                           Phrase where, Validation v) {
        // Tags are resolved at runtime; never look them up as plain registry IDs here.
        if (TalentTrigger.targetIsTag(target)) return;
        switch (type) {
            case TalentTrigger.BLOCK_PLACE, TalentTrigger.BLOCK_BREAK, TalentTrigger.BLOCK_INTERACT -> {
                try {
                    if (ForgeRegistries.BLOCKS.getValue(rl) == null) {
                        err(v.warnings, "%s：找不到方块 %s（该触发不会生效）", where, target);
                    }
                } catch (Throwable ignored) {
                }
            }
            case TalentTrigger.ITEM_USE, TalentTrigger.ITEM_PICKUP, TalentTrigger.ITEM_CRAFTED,
                    TalentTrigger.ITEM_SMELTED, TalentTrigger.ITEM_EQUIP -> {
                try {
                    Item item = ForgeRegistries.ITEMS.getValue(rl);
                    if (item == null || item == Items.AIR) {
                        err(v.warnings, "%s：找不到物品 %s（该触发不会生效）", where, target);
                    }
                } catch (Throwable ignored) {
                }
            }
            case TalentTrigger.ENTITY_KILL, TalentTrigger.ENTITY_INTERACT, TalentTrigger.ENTITY_HIT -> {
                try {
                    if (ForgeRegistries.ENTITY_TYPES.getValue(rl) == null) {
                        err(v.warnings, "%s：找不到实体类型 %s（该触发不会生效）", where, target);
                    }
                } catch (Throwable ignored) {
                }
            }
            case TalentTrigger.DAMAGE_TAKEN -> {
                // Damage types live in the server's dynamic registry, so the lookup is only
                // attempted while a server (and its loaded registries) is available.
                try {
                    MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                    if (server != null) {
                        Registry<DamageType> registry = server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
                        if (!registry.containsKey(rl)) {
                            err(v.warnings, "%s：找不到伤害类型 %s（该触发不会生效）", where, target);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            case TalentTrigger.BIOME_VISIT -> {
                // Biomes are a dynamic registry too. Never fail validation when the server
                // registries are not available (for example client-side parsing).
                try {
                    MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                    if (server != null) {
                        Registry<Biome> registry = server.registryAccess().registryOrThrow(Registries.BIOME);
                        if (!registry.containsKey(rl)) {
                            err(v.warnings, "%s：找不到生物群系 %s（该触发不会生效）", where, target);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            default -> {
            }
        }
    }

    public static void validateEffect(TalentEffect effect, Phrase where, Validation v, boolean registryChecks) {
        if (effect == null) {
            err(v.errors, "%s 为空", where);
            return;
        }
        String type = effect.type == null ? "" : effect.type;
        switch (type) {
            case TalentEffect.ATTRIBUTE -> {
                String attrStr = effect.str("attribute");
                ResourceLocation attrId = attrStr == null ? null : ResourceLocation.tryParse(attrStr);
                if (attrId == null) err(v.errors, "%s（attribute）：attribute 必须是合法属性 ID，例如 minecraft:generic.max_health", where);
                Double amount = effect.number("amount");
                if (amount == null) err(v.errors, "%s（attribute）：amount 必须是数字", where);
                Double perRank = effect.number("per_rank");
                if (effect.raw.has("per_rank") && perRank == null) err(v.errors, "%s（attribute）：per_rank 必须是数字", where);
                String op = effect.str("operation", "add");
                if (!isValidOperation(op)) err(v.errors, "%s（attribute）：operation 只能是 add / multiply_base / multiply_total", where);
                if (attrId != null && registryChecks) {
                    try {
                        if (ForgeRegistries.ATTRIBUTES.getValue(attrId) == null) {
                            err(v.warnings, "%s（attribute）：找不到属性 %s（该效果会被跳过）", where, attrStr);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            case TalentEffect.TAG -> {
                String tag = effect.str("tag");
                if (tag == null || tag.isBlank()) err(v.errors, "%s（tag）：tag 不能为空", where);
                else if (tag.chars().anyMatch(Character::isWhitespace)) err(v.errors, "%s（tag）：tag 不能包含空格 → %s", where, tag);
            }
            case TalentEffect.COMMAND -> {
                String command = effect.str("command");
                if (command == null || command.isBlank()) err(v.errors, "%s（command）：command 不能为空", where);
                if (effect.raw.has("revoke_command") && effect.str("revoke_command") == null) {
                    err(v.errors, "%s（command）：revoke_command 必须是字符串", where);
                }
            }
            default -> err(v.errors, "%s：未知效果类型 → %s（支持 attribute / tag / command）", where, type);
        }
    }

    public static boolean isValidOperation(String op) {
        return "add".equals(op) || "multiply_base".equals(op) || "multiply_total".equals(op);
    }

    private static void detectCycles(TalentTree tree, List<Phrase> errors) {
        Map<String, Integer> state = new HashMap<>();
        Map<String, TalentNode> byId = new HashMap<>();
        for (TalentNode node : tree.talents) if (node != null) byId.put(node.id, node);
        for (TalentNode node : tree.talents) {
            if (node == null) continue;
            List<String> path = new ArrayList<>();
            if (visit(node.id, byId, state, path)) {
                errors.add(new Phrase("「%s」的前置关系存在循环：%s", tree.name.isBlank() ? tree.id : tree.name, String.join(" → ", path)));
                return;
            }
        }
    }

    private static boolean visit(String id, Map<String, TalentNode> byId, Map<String, Integer> state, List<String> path) {
        Integer st = state.get(id);
        if (st != null) {
            if (st == 1) {
                path.add(id);
                return true;
            }
            return false;
        }
        TalentNode node = byId.get(id);
        if (node == null) return false;
        state.put(id, 1);
        path.add(id);
        for (Requirement req : node.requires) {
            if (req == null || req.id == null) continue;
            if (visit(req.id, byId, state, path)) return true;
        }
        path.remove(path.size() - 1);
        state.put(id, 2);
        return false;
    }
}
