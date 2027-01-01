package com.talentatlas.player;

import com.talentatlas.TalentAtlas;
import com.talentatlas.data.TalentDataManager;
import com.talentatlas.data.TalentDataset;
import com.talentatlas.data.TalentEffect;
import com.talentatlas.data.TalentNode;
import com.talentatlas.data.TalentTree;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Applies the framework's built-in, data-driven effect types:
 * attribute modifiers,  scoreboard tags and commands.
 * All state is derived from the owned ranks; reconcile() is idempotent.
 */
public final class TalentEffects {
    private TalentEffects() {
    }

    /** Rebuilds every derived effect from owned ranks. Safe to call on login, respawn, reset and reload. */
    public static void reconcile(ServerPlayer player, PlayerTalentData pd) {
        removeAttributeModifiers(player, pd);
        applyAttributeModifiers(player, pd);
          reconcileTags(player, pd);
    }
    // ------------------------------------------------------------------ attributes

    private static UUID uuidFor(String key, int index) {
        return UUID.nameUUIDFromBytes(("talentatlas:" + key + ":" + index).getBytes(StandardCharsets.UTF_8));
    }

    private static void removeAttributeModifiers(ServerPlayer player, PlayerTalentData pd) {
        for (String entry : pd.appliedModifiers) {
            int bar = entry.indexOf('|');
            if (bar <= 0) continue;
            ResourceLocation attrId = ResourceLocation.tryParse(entry.substring(0, bar));
            if (attrId == null) continue;
            Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(attrId);
            if (attr == null) continue;
            AttributeInstance instance = player.getAttribute(attr);
            if (instance == null) continue;
            try {
                instance.removeModifier(UUID.fromString(entry.substring(bar + 1)));
            } catch (Exception ignored) {
            }
        }
        pd.appliedModifiers.clear();
    }

    private static void applyAttributeModifiers(ServerPlayer player, PlayerTalentData pd) {
        TalentDataset ds = TalentDataManager.get();
        for (TalentTree tree : ds.trees) {
            for (TalentNode node : tree.talents) {
                String key = node.key(tree.id);
                int rank = pd.rank(key);
                if (rank <= 0) continue;
                for (int i = 0; i < node.effects.size(); i++) {
                    TalentEffect effect = node.effects.get(i);
                    if (!effect.is(TalentEffect.ATTRIBUTE)) continue;
                    String attrStr = effect.str("attribute");
                    if (attrStr == null) continue;
                    ResourceLocation attrId = ResourceLocation.tryParse(attrStr);
                    if (attrId == null) continue;
                    Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(attrId);
                    if (attr == null) {
                        TalentAtlas.LOGGER.warn("[天赋星图] Talent {} references unknown attribute {}; skipped", key, attrStr);
                        continue;
                    }
                    AttributeInstance instance = player.getAttribute(attr);
                    if (instance == null) continue;
                    double amount = effect.number("amount", 0.0) + effect.number("per_rank", 0.0) * (rank - 1);
                    AttributeModifier.Operation op = operation(effect.str("operation", "add"));
                    UUID uuid = uuidFor(key, i);
                    try {
                        instance.removeModifier(uuid);
                        AttributeModifier modifier = new AttributeModifier(uuid, "talentatlas:" + key + "#" + i, amount, op);
                        instance.addTransientModifier(modifier);
                        pd.appliedModifiers.add(attrId + "|" + uuid);
                    } catch (RuntimeException e) {
                        TalentAtlas.LOGGER.warn("[天赋星图] Could not apply attribute effect {}#{}: {}", key, i, e.getMessage());
                    }
                }
            }
        }
    }

    private static AttributeModifier.Operation operation(String op) {
        if ("multiply_base".equals(op)) return AttributeModifier.Operation.MULTIPLY_BASE;
        if ("multiply_total".equals(op)) return AttributeModifier.Operation.MULTIPLY_TOTAL;
        return AttributeModifier.Operation.ADDITION;
    }

    // ------------------------------------------------------------------ tags

    private static void reconcileTags(ServerPlayer player, PlayerTalentData pd) {
        Set<String> desired = new LinkedHashSet<>();
        TalentDataset ds = TalentDataManager.get();
        for (TalentTree tree : ds.trees) {
            for (TalentNode node : tree.talents) {
                if (pd.rank(node.key(tree.id)) <= 0) continue;
                for (TalentEffect effect : node.effects) {
                    if (!effect.is(TalentEffect.TAG)) continue;
                    String tag = effect.str("tag");
                    if (tag != null && !tag.isBlank()) desired.add(tag.trim());
                }
            }
        }
        for (String old : new ArrayList<>(pd.autoTags)) {
            if (!desired.contains(old)) {
                try {
                    player.removeTag(old);
                } catch (Exception ignored) {
                }
            }
        }
        for (String tag : desired) {
            if (!player.getTags().contains(tag)) player.addTag(tag);
        }
        if (!pd.autoTags.equals(desired)) {
            pd.autoTags.clear();
            pd.autoTags.addAll(desired);
        }
    }

    // ------------------------------------------------------------------ commands

    /** Runs "command" effects for a newly learned rank. */
    public static void runLearnCommands(ServerPlayer player, TalentNode node, int rank) {
        for (TalentEffect effect : node.effects) {
            if (!effect.is(TalentEffect.COMMAND)) continue;
            String command = effect.str("command");
            if (command != null && !command.isBlank()) runCommand(player, command, rank);
        }
    }

    /** Runs "revoke_command" effects for a forgotten talent (once per talent, after a reset). */
    public static void runRevokeCommands(ServerPlayer player, TalentNode node, int lastRank) {
        for (TalentEffect effect : node.effects) {
            if (!effect.is(TalentEffect.COMMAND)) continue;
            String command = effect.str("revoke_command");
            if (command != null && !command.isBlank()) runCommand(player, command, lastRank);
        }
    }

    private static void runCommand(ServerPlayer player, String template, int rank) {
        String command = template
                .replace("%player%", player.getGameProfile().getName())
                .replace("%uuid%", player.getUUID().toString())
                .replace("%rank%", Integer.toString(rank))
                .trim();
        if (command.startsWith("/")) command = command.substring(1);
        if (command.isEmpty()) return;
        try {
            player.server.getCommands().performPrefixedCommand(
                    player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        } catch (Throwable t) {
            TalentAtlas.LOGGER.warn("[天赋星图] Command effect failed ({}): {}", command, t.toString());
        }
    }
}
