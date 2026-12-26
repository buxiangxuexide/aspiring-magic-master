package com.irontalents;

import com.irontalents.data.TalentDataManager;
import com.irontalents.data.TalentDataset;
import com.irontalents.data.TalentNode;
import com.irontalents.data.TalentTree;
import com.irontalents.data.TalentValidator;
import com.irontalents.i18n.Phrase;
import com.irontalents.player.PlayerTalentData;
import com.irontalents.player.TalentService;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** In-game commands for players, modpack authors and server operators. */
public final class TalentCommands {
    private TalentCommands() {
    }

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_TALENTS = (ctx, builder) -> {
        String remaining = builder.getRemainingLowerCase();
        TalentDataset ds = TalentDataManager.get();
        for (TalentTree tree : ds.trees) {
            for (TalentNode node : tree.talents) {
                String key = tree.id + ":" + node.id;
                if (key.startsWith(remaining)) {
                    builder.suggest(key);
                }
            }
        }
        return builder.buildFuture();
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("irontalents")
                .then(Commands.literal("open")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayer();
                            if (player == null) return failure(ctx, "只能由玩家执行");
                            TalentService.sendOpen(player, false);
                            return 1;
                        }))
                .then(Commands.literal("editor")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayer();
                            if (player == null) return failure(ctx, "只能由玩家执行");
                            if (!TalentService.canEdit(player)) return failure(ctx, "你没有编辑天赋数据的权限");
                            TalentService.sendOpen(player, true);
                            return 1;
                        }))
                .then(Commands.literal("points")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayer();
                            if (player == null) return failure(ctx, "请指定玩家");
                            player.sendSystemMessage(pointsLine(player));
                            return 1;
                        })
                        .then(Commands.literal("get")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayer();
                                    if (player == null) return failure(ctx, "请指定玩家");
                                    player.sendSystemMessage(pointsLine(player));
                                    return 1;
                                })
                                .then(Commands.argument("target", EntityArgument.player())
                                        .requires(src -> src.hasPermission(2))
                                        .executes(ctx -> {
                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                            ctx.getSource().sendSuccess(() -> pointsLine(target), false);
                                            return 1;
                                        })))
                        .then(Commands.literal("add")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 1_000_000))
                                                .executes(ctx -> {
                                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                                    int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                                    int now = TalentService.addPoints(target, amount);
                                                    ctx.getSource().sendSuccess(() -> Component.translatable(
                                                            "已为 %s 增加 %s 个天赋点，当前可用 %s 点",
                                                            nameOf(target), amount, now), false);
                                                    return 1;
                                                }))))
                        .then(Commands.literal("set")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, 1_000_000))
                                                .executes(ctx -> {
                                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                                    int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                                    int now = TalentService.setPoints(target, amount);
                                                    ctx.getSource().sendSuccess(() -> Component.translatable(
                                                            "已将 %s 的可用天赋点设为 %s 点", nameOf(target), now), false);
                                                    return 1;
                                                })))))
                .then(Commands.literal("reset")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayer();
                            if (player == null) return failure(ctx, "请指定玩家");
                            TalentService.OpResult result = TalentService.reset(player);
                            ctx.getSource().sendSuccess(result.message::component, false);
                            return result.ok ? 1 : 0;
                        })
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(src -> src.hasPermission(2))
                                .executes(ctx -> {
                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                    TalentService.OpResult result = TalentService.reset(target);
                                    if (target == ctx.getSource().getEntity()) {
                                        ctx.getSource().sendSuccess(result.message::component, false);
                                    } else {
                                        ctx.getSource().sendSuccess(() -> Component.translatable("%s：%s", nameOf(target), result.message.component()), false);
                                    }
                                    return result.ok ? 1 : 0;
                                })))
                .then(Commands.literal("learn")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("target", EntityArgument.player())
                                .then(Commands.argument("talent", StringArgumentType.greedyString())
                                        .suggests(SUGGEST_TALENTS)
                                        .executes(ctx -> {
                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                            String key = StringArgumentType.getString(ctx, "talent").trim();
                                            int colon = key.indexOf(':');
                                            if (colon <= 0 || colon == key.length() - 1) {
                                                return failure(ctx, "天赋格式应为 天赋页ID:天赋ID，例如 example:root");
                                            }
                                            String treeId = key.substring(0, colon);
                                            String nodeId = key.substring(colon + 1);
                                            TalentService.OpResult result = TalentService.grant(target, treeId, nodeId);
                                            if (!result.ok) return failure(ctx, result.message);
                                            ctx.getSource().sendSuccess(result.message::component, false);
                                            return 1;
                                        }))))
                .then(Commands.literal("reload")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            TalentDataManager.load();
                            TalentService.onConfigReloaded(ctx.getSource().getServer());
                            TalentDataset ds = TalentDataManager.get();
                            int diag = TalentDataManager.errors().size() + TalentDataManager.warnings().size();
                            if (diag > 0) {
                                ctx.getSource().sendSuccess(() -> Component.translatable(
                                        "天赋数据已重新加载：%s 个天赋页 / %s 个天赋（%s 条诊断，使用 /irontalents validate 查看）",
                                        ds.trees.size(), ds.totalTalents(), diag), false);
                                for (Phrase s : TalentDataManager.diagnostics()) {
                                    ctx.getSource().sendSuccess(() -> Component.translatable("· %s", s.component()), false);
                                }
                            } else {
                                ctx.getSource().sendSuccess(() -> Component.translatable(
                                        "天赋数据已重新加载：%s 个天赋页 / %s 个天赋",
                                        ds.trees.size(), ds.totalTalents()), false);
                            }
                            return 1;
                        }))
                .then(Commands.literal("validate")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            TalentValidator.Validation v = TalentValidator.validate(TalentDataManager.get(), true);
                            ctx.getSource().sendSuccess(() -> Component.translatable(
                                    "天赋数据检查：%s 个错误，%s 条警告", v.errors.size(), v.warnings.size()), false);
                            int shown = 0;
                            for (Phrase e : v.errors) {
                                if (shown++ >= 20) break;
                                ctx.getSource().sendSuccess(() -> Component.translatable("错误：%s", e.component()), false);
                            }
                            for (Phrase w : v.warnings) {
                                if (shown++ >= 30) break;
                                ctx.getSource().sendSuccess(() -> Component.translatable("警告：%s", w.component()), false);
                            }
                            if (shown >= 30) ctx.getSource().sendSuccess(() -> Component.translatable("……其余省略，请查看日志"), false);
                            return v.ok() ? 1 : 0;
                        })));
    }

    private static int failure(CommandContext<CommandSourceStack> ctx, String key, Object... args) {
        ctx.getSource().sendFailure(Component.translatable(key, args));
        return 0;
    }

    private static int failure(CommandContext<CommandSourceStack> ctx, Phrase message) {
        ctx.getSource().sendFailure(message.component());
        return 0;
    }

    private static String nameOf(ServerPlayer player) {
        return player.getGameProfile().getName();
    }

    private static Component pointsLine(ServerPlayer player) {
        PlayerTalentData pd = TalentService.data(player);
        return Component.translatable("玩家 %s：可用天赋点 %s，已投入 %s，已学等级合计 %s",
                nameOf(player), pd.points, pd.spent, pd.totalRanks());
    }
}
