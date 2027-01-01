package com.talentatlas.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Hand-written parser/serializer for the author-facing talent format.
 * It deliberately accepts a few author-friendly shortcuts (description as a
 * string, requirement as a plain string) while emitting one canonical shape.
 */
public final class TalentJson {
    private static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private TalentJson() {
    }

    public static TalentDataset parse(String json) throws TalentFormatException {
        if (json == null || json.isBlank()) throw new TalentFormatException("JSON 内容为空");
        JsonElement rootEl;
        try {
            rootEl = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            throw new TalentFormatException("JSON 语法错误：%s", rootMessage(e));
        }
        if (rootEl == null || !rootEl.isJsonObject()) throw new TalentFormatException("根节点必须是一个 JSON 对象");
        JsonObject root = rootEl.getAsJsonObject();
        TalentDataset ds = new TalentDataset();

        if (root.has("schema")) {
            JsonElement e = root.get("schema");
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
                throw new TalentFormatException("schema 必须是整数");
            }
            try {
                ds.schema = e.getAsInt();
            } catch (RuntimeException ex) {
                throw new TalentFormatException("schema 必须是整数");
            }
            if (ds.schema != 1) throw new TalentFormatException("不支持的 schema 版本：%s（当前支持 1）", ds.schema);
        }

        JsonElement treesEl = root.get("trees");
        if (treesEl != null) {
            if (!treesEl.isJsonArray()) throw new TalentFormatException("trees 必须是数组");
            JsonArray trees = treesEl.getAsJsonArray();
            for (int i = 0; i < trees.size(); i++) {
                ds.trees.add(parseTree(trees.get(i), "trees[" + i + "]"));
            }
        }
        return ds;
    }

    private static TalentTree parseTree(JsonElement el, String where) throws TalentFormatException {
        if (el == null || !el.isJsonObject()) throw new TalentFormatException("%s 必须是对象", where);
        JsonObject o = el.getAsJsonObject();
        TalentTree tree = new TalentTree();
        tree.id = optString(o, "id", "", where + ".id");
        tree.name = optString(o, "name", "", where + ".name");
        tree.icon = optString(o, "icon", "minecraft:enchanted_book", where + ".icon");
        tree.description = optString(o, "description", "", where + ".description");

        JsonElement rulesEl = o.get("point_rules");
        if (rulesEl != null) {
            tree.pointRules = parseTriggersElement(rulesEl, where + ".point_rules", true);
        }
        JsonElement talentsEl = o.get("talents");
        if (talentsEl != null) {
            if (!talentsEl.isJsonArray()) throw new TalentFormatException("%s.talents 必须是数组", where);
            JsonArray arr = talentsEl.getAsJsonArray();
            for (int i = 0; i < arr.size(); i++) {
                tree.talents.add(parseNode(arr.get(i), where + ".talents[" + i + "]"));
            }
        }
        return tree;
    }
        /** Parses one data-pack tree file. The file's resource ID (namespace:path) becomes the tree ID. */
        public static TalentTree parseTreeFile(JsonElement el, ResourceLocation id) throws TalentFormatException {
            TalentTree tree = parseTree(el, id.toString());
            tree.id = id.toString();
            return tree;
        }

        /** Serializes a tree for a data-pack file; the file path supplies the ID, so no id field is written. */
        public static JsonObject treeFileToJson(TalentTree tree) {
            JsonObject o = treeToJson(tree);
            o.remove("id");
            return o;
        }

    public static String treeFileToPrettyJson(TalentTree tree) {
        return PRETTY.toJson(treeFileToJson(tree));
    }

    private static TalentNode parseNode(JsonElement el, String where) throws TalentFormatException {
        if (el == null || !el.isJsonObject()) throw new TalentFormatException("%s 必须是对象", where);
        JsonObject o = el.getAsJsonObject();
        TalentNode node = new TalentNode();
        node.id = optString(o, "id", "", where + ".id");
        node.name = optString(o, "name", "", where + ".name");
        node.description = parseDescription(o.get("description"), where + ".description");
        node.effectDescription = optString(o, "effect_description", "", where + ".effect_description");
        node.icon = optString(o, "icon", "minecraft:enchanted_book", where + ".icon");
        // Legacy "shape" values are accepted but ignored: the framework now uses a circular texture.
        node.shape = "circle";
        node.texture = optString(o, "texture", "", where + ".texture").trim();
        // Positions snap to the coarse grid. Rounding here also keeps files saved by
        // earlier free-placement builds loadable instead of rejecting them.
        node.x = Math.rint(optDouble(o, "x", 0, where + ".x"));
        node.y = Math.rint(optDouble(o, "y", 0, where + ".y"));
        node.cost = optInt(o, "cost", 1, where + ".cost");
        node.maxRank = optInt(o, "max_rank", 1, where + ".max_rank");
        node.triggerMode = TalentNode.normalizeTriggerMode(optString(o, "trigger_mode",
                TalentNode.TRIGGER_MODE_ALL, where + ".trigger_mode"));
        node.requireMode = TalentNode.normalizeRequireMode(optString(o, "require_mode",
                TalentNode.REQUIRE_MODE_ALL, where + ".require_mode"));

        JsonElement reqEl = o.get("requires");
        if (reqEl != null) {
            if (!reqEl.isJsonArray()) throw new TalentFormatException("%s.requires 必须是数组", where);
            JsonArray arr = reqEl.getAsJsonArray();
            for (int i = 0; i < arr.size(); i++) {
                node.requires.add(parseRequirement(arr.get(i), where + ".requires[" + i + "]"));
            }
        }

        JsonElement blockedEl = o.get("blocked_by");
        if (blockedEl != null) {
            if (!blockedEl.isJsonArray()) throw new TalentFormatException("%s.blocked_by 必须是数组", where);
            JsonArray arr = blockedEl.getAsJsonArray();
            for (int i = 0; i < arr.size(); i++) {
                node.blockedBy.add(parseRequirement(arr.get(i), where + ".blocked_by[" + i + "]"));
            }
        }

        JsonElement triggerReqEl = o.get("trigger_requires");
        if (triggerReqEl != null) {
            node.triggerRequires = parseTriggersElement(triggerReqEl, where + ".trigger_requires", false);
        }

        JsonElement effectsEl = o.get("effects");
        if (effectsEl != null) {
            node.effects = parseEffectsElement(effectsEl, where + ".effects");
        }
        return node;
    }

    private static Requirement parseRequirement(JsonElement el, String where) throws TalentFormatException {
        Requirement req = new Requirement();
        if (el == null) throw new TalentFormatException("%s 不能为空", where);
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            req.id = el.getAsString();
            req.rank = 1;
            return req;
        }
        if (!el.isJsonObject()) throw new TalentFormatException("%s 必须是字符串或 {\"id\",\"rank\"} 对象", where);
        JsonObject o = el.getAsJsonObject();
        req.id = optString(o, "id", optString(o, "talent", "", where + ".id"), where + ".id");
        req.rank = optInt(o, "rank", 1, where + ".rank");
        return req;
    }

    private static List<TalentTrigger> parseTriggersElement(JsonElement el, String where, boolean pointRules)
            throws TalentFormatException {
        if (el == null || el.isJsonNull()) return new ArrayList<>();
        if (!el.isJsonArray()) throw new TalentFormatException("%s 必须是数组", where);
        List<TalentTrigger> out = new ArrayList<>();
        JsonArray arr = el.getAsJsonArray();
        for (int i = 0; i < arr.size(); i++) {
            out.add(parseTrigger(arr.get(i), where + "[" + i + "]", pointRules));
        }
        if (pointRules) ensureTriggerIds(out);
        return out;
    }

    private static TalentTrigger parseTrigger(JsonElement el, String where, boolean pointRules)
            throws TalentFormatException {
        if (el == null || !el.isJsonObject()) throw new TalentFormatException("%s 必须是触发器对象", where);
        JsonObject o = el.getAsJsonObject();
        String type = optString(o, "type", "", where + ".type").trim().toLowerCase(Locale.ROOT);
        String id = pointRules ? optString(o, "id", "", where + ".id").trim() : "";
        String target = normalizeTriggerTarget(type, optString(o, "target", "", where + ".target"));
        int count = optInt(o, "count", 1, where + ".count");
        int points = pointRules ? optInt(o, "points", 1, where + ".points") : 1;
        return new TalentTrigger(id, type, target, count, points);
    }

    /**
     * Empty / "*" means any target. Trigger types that ignore targets (XP gain, player death
     * and player level) are always canonicalised to "*". Valid IDs are canonicalized
     * (for example "stone" becomes "minecraft:stone"); malformed values are preserved so
     * validation can report them with a useful location.
     */
    public static String normalizeTriggerTarget(String type, String raw) {
        if (TalentTrigger.ignoresTarget(type)) return TalentTrigger.ANY;
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty() || TalentTrigger.ANY.equals(text)) return TalentTrigger.ANY;
        if (TalentTrigger.targetIsTag(text)) {
            // Keep the '#' so validation / runtime can tell tag targets from plain IDs.
            String tagId = TalentTrigger.tagId(text);
            if (tagId == null || tagId.isEmpty()) return text;
            ResourceLocation tagRl = ResourceLocation.tryParse(tagId);
            return tagRl == null ? text : "#" + tagRl;
        }
        ResourceLocation rl = ResourceLocation.tryParse(text);
        return rl == null ? text : rl.toString();
    }

    /** Fills in missing point-rule IDs. Existing IDs (including duplicates) are preserved for validation. */
    public static void ensureTriggerIds(List<TalentTrigger> rules) {
        Set<String> used = new HashSet<>();
        for (TalentTrigger rule : rules) {
            if (rule.id != null && !rule.id.isBlank()) used.add(rule.id);
        }
        int next = 1;
        for (TalentTrigger rule : rules) {
            if (rule.id == null || rule.id.isBlank()) {
                while (used.contains("rule_" + next)) next++;
                rule.id = "rule_" + next;
                used.add(rule.id);
            }
        }
    }

    private static List<String> parseDescription(JsonElement el, String where) throws TalentFormatException {
        List<String> out = new ArrayList<>();
        if (el == null || el.isJsonNull()) return out;
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            for (String line : el.getAsString().split("\\r?\\n", -1)) out.add(line);
            trimTrailingEmpty(out);
            return out;
        }
        if (!el.isJsonArray()) throw new TalentFormatException("%s 必须是字符串或字符串数组", where);
        for (JsonElement line : el.getAsJsonArray()) {
            if (line == null || !line.isJsonPrimitive() || !line.getAsJsonPrimitive().isString()) {
                throw new TalentFormatException("%s 的每一项都必须是字符串", where);
            }
            out.add(line.getAsString());
        }
        return out;
    }

    private static List<TalentEffect> parseEffectsElement(JsonElement el, String where) throws TalentFormatException {
        if (el == null || el.isJsonNull()) return new ArrayList<>();
        if (!el.isJsonArray()) throw new TalentFormatException("%s 必须是数组", where);
        List<TalentEffect> out = new ArrayList<>();
        JsonArray arr = el.getAsJsonArray();
        for (int i = 0; i < arr.size(); i++) {
            JsonElement item = arr.get(i);
            String w = where + "[" + i + "]";
            if (item == null || !item.isJsonObject()) throw new TalentFormatException("%s 必须是效果对象", w);
            JsonObject copy = item.getAsJsonObject().deepCopy();
            JsonElement typeEl = copy.get("type");
            if (typeEl == null || !typeEl.isJsonPrimitive() || !typeEl.getAsJsonPrimitive().isString()) {
                throw new TalentFormatException("%s 缺少字符串字段 type", w);
            }
            String type = typeEl.getAsString();
            if (type.isBlank()) throw new TalentFormatException("%s.type 不能为空", w);
            out.add(new TalentEffect(type, copy));
        }
        return out;
    }

    /** Used by the in-game editor for its effects text field. */
    public static List<TalentEffect> parseEffects(String text) throws TalentFormatException {
        if (text == null || text.isBlank()) return new ArrayList<>();
        JsonElement el;
        try {
            el = JsonParser.parseString(text);
        } catch (RuntimeException e) {
            throw new TalentFormatException("JSON 语法错误：%s", rootMessage(e));
        }
        return parseEffectsElement(el, "effects");
    }

    public static String effectsToJson(List<TalentEffect> effects) {
        JsonArray arr = new JsonArray();
        for (TalentEffect effect : effects) arr.add(effect.raw.deepCopy());
        return COMPACT.toJson(arr);
    }

    /** Pretty-printed array for the separate effects JSON window. */
    public static String effectsToJsonPretty(List<TalentEffect> effects) {
        JsonArray arr = new JsonArray();
        for (TalentEffect effect : effects) arr.add(effect.raw.deepCopy());
        return PRETTY.toJson(arr);
    }

    /** Parses the arrays used by the trigger editor's raw JSON window. */
    public static List<TalentTrigger> parseTriggers(String text, boolean pointRules) throws TalentFormatException {
        if (text == null || text.isBlank()) return new ArrayList<>();
        JsonElement el;
        try {
            el = JsonParser.parseString(text);
        } catch (RuntimeException e) {
            throw new TalentFormatException("JSON 语法错误：%s", rootMessage(e));
        }
        return parseTriggersElement(el, pointRules ? "point_rules" : "trigger_requires", pointRules);
    }

    public static String triggersToJsonPretty(List<TalentTrigger> triggers, boolean pointRules) {
        JsonArray arr = new JsonArray();
        if (triggers != null) {
            for (TalentTrigger trigger : triggers) arr.add(triggerToJson(trigger, pointRules));
        }
        return PRETTY.toJson(arr);
    }

    private static String optString(JsonObject o, String key, String fallback, String where) throws TalentFormatException {
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) return fallback;
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new TalentFormatException("%s 必须是字符串", where);
        return e.getAsString();
    }

    private static int optInt(JsonObject o, String key, int fallback, String where) throws TalentFormatException {
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) return fallback;
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new TalentFormatException("%s 必须是整数", where);
        try {
            double d = e.getAsDouble();
            if (d != Math.rint(d) || Math.abs(d) > 1_000_000_000d) throw new NumberFormatException();
            return (int) d;
        } catch (RuntimeException ex) {
            throw new TalentFormatException("%s 必须是整数", where);
        }
    }

    private static double optDouble(JsonObject o, String key, double fallback, String where) throws TalentFormatException {
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) return fallback;
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new TalentFormatException("%s 必须是数字", where);
        try {
            double d = e.getAsDouble();
            if (!Double.isFinite(d)) throw new NumberFormatException();
            return d;
        } catch (RuntimeException ex) {
            throw new TalentFormatException("%s 必须是数字", where);
        }
    }

    private static void addNumber(JsonObject o, String key, double value) {
        if (!Double.isFinite(value)) value = 0;
        value = Math.round(value * 1000.0) / 1000.0;
        if (value == Math.rint(value) && Math.abs(value) < 1_000_000_000_000d) {
            o.addProperty(key, (long) value);
        } else {
            o.addProperty(key, value);
        }
    }

    private static void trimTrailingEmpty(List<String> lines) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).isEmpty()) lines.remove(i);
            else break;
        }
    }

    private static String rootMessage(Throwable e) {
        String msg = e.getMessage();
        if (msg == null || msg.isBlank()) return e.getClass().getSimpleName();
        int nl = msg.indexOf('\n');
        if (nl > 0) msg = msg.substring(0, nl);
        return msg.length() > 300 ? msg.substring(0, 300) + "…" : msg;
    }

    public static JsonObject toJsonObject(TalentDataset ds) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", 1);
        JsonArray trees = new JsonArray();
        for (TalentTree tree : ds.trees) trees.add(treeToJson(tree));
        root.add("trees", trees);
        return root;
    }

    private static JsonObject treeToJson(TalentTree tree) {
        JsonObject o = new JsonObject();
        o.addProperty("id", tree.id);
        o.addProperty("name", tree.name);
        o.addProperty("icon", tree.icon);
        if (tree.description != null && !tree.description.isEmpty()) o.addProperty("description", tree.description);
        JsonArray talents = new JsonArray();
        for (TalentNode node : tree.talents) talents.add(nodeToJson(node));
        o.add("talents", talents);
        if (tree.pointRules != null && !tree.pointRules.isEmpty()) {
            JsonArray rules = new JsonArray();
            for (TalentTrigger rule : tree.pointRules) rules.add(triggerToJson(rule, true));
            o.add("point_rules", rules);
        }
        return o;
    }

    private static JsonObject nodeToJson(TalentNode node) {
        JsonObject o = new JsonObject();
        o.addProperty("id", node.id);
        o.addProperty("name", node.name);
        JsonArray desc = new JsonArray();
        if (node.description != null) for (String line : node.description) desc.add(line);
        o.add("description", desc);
        if (node.effectDescription != null && !node.effectDescription.isEmpty()) {
            o.addProperty("effect_description", node.effectDescription);
        }
        o.addProperty("icon", node.icon);
        if (node.texture != null && !node.texture.isBlank()) {
            o.addProperty("texture", node.texture);
        }
        addNumber(o, "x", node.x);
        addNumber(o, "y", node.y);
        o.addProperty("cost", node.cost);
        o.addProperty("max_rank", node.maxRank);
        String triggerMode = TalentNode.normalizeTriggerMode(node.triggerMode);
        if (!TalentNode.TRIGGER_MODE_ALL.equals(triggerMode)) {
            o.addProperty("trigger_mode", triggerMode);
        }
        o.add("requires", requirementsToJson(node.requires));
        String requireMode = TalentNode.normalizeRequireMode(node.requireMode);
        if (!TalentNode.REQUIRE_MODE_ALL.equals(requireMode)) {
            o.addProperty("require_mode", requireMode);
        }
        if (node.blockedBy != null && !node.blockedBy.isEmpty()) {
            o.add("blocked_by", requirementsToJson(node.blockedBy));
        }
        if (node.triggerRequires != null && !node.triggerRequires.isEmpty()) {
            JsonArray triggers = new JsonArray();
            for (TalentTrigger trigger : node.triggerRequires) triggers.add(triggerToJson(trigger, false));
            o.add("trigger_requires", triggers);
        }
        JsonArray effects = new JsonArray();
        for (TalentEffect effect : node.effects) effects.add(effect.raw.deepCopy());
        o.add("effects", effects);
        return o;
    }

    /** Canonical requirement array: a plain string for rank 1, otherwise {"id","rank"}. */
    private static JsonArray requirementsToJson(List<Requirement> requirements) {
        JsonArray out = new JsonArray();
        if (requirements == null) return out;
        for (Requirement req : requirements) {
            if (req == null) continue;
            if (req.rank == 1) out.add(new JsonPrimitive(req.id));
            else {
                JsonObject r = new JsonObject();
                r.addProperty("id", req.id);
                r.addProperty("rank", req.rank);
                out.add(r);
            }
        }
        return out;
    }

    private static JsonObject triggerToJson(TalentTrigger trigger, boolean pointRules) {
        JsonObject o = new JsonObject();
        if (pointRules) o.addProperty("id", trigger.id == null ? "" : trigger.id);
        o.addProperty("type", trigger.type == null ? "" : trigger.type);
        if (trigger.usesTarget() && !trigger.targetIsAny()) o.addProperty("target", trigger.target.trim());
        if (!trigger.isAdvancement() && trigger.count != 1) o.addProperty("count", trigger.count);
        if (pointRules) o.addProperty("points", trigger.points);
        return o;
    }

    public static String toJson(TalentDataset ds) {
        return COMPACT.toJson(toJsonObject(ds));
    }

    public static String toPrettyJson(TalentDataset ds) {
        return PRETTY.toJson(toJsonObject(ds));
    }

    public static TalentDataset copy(TalentDataset ds) {
        try {
            return parse(toJson(ds));
        } catch (TalentFormatException e) {
            // Serializing our own normalized in-memory model should never fail.
            throw new IllegalStateException("Unable to copy talent dataset", e);
        }
    }
}
