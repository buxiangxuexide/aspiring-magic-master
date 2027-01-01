package com.talentatlas;

import com.talentatlas.data.TalentDataManager;
import com.talentatlas.data.TalentDataset;
import com.talentatlas.data.TalentNode;
import com.talentatlas.data.TalentTree;
import com.talentatlas.data.TalentValidator;
import com.talentatlas.i18n.Phrase;
import com.talentatlas.player.PlayerTalentData;
import com.talentatlas.player.TalentService;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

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

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_TREES = (ctx, builder) -> {
        String remaining = builder.getRemainingLowerCase();
        for (TalentTree tree : TalentDataManager.get().trees) {
            if (tree != null && tree.id != null && tree.id.toLowerCase().startsWith(remaining)) {
                builder.suggest(tree.id);
            }
        }
        return builder.buildFuture();
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("talentatlas")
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
                            return showAllPoints(ctx, player);
                        })
                        .then(Commands.literal("get")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayer();
                                    if (player == null) return failure(ctx, "请指定玩家");
                                    return showAllPoints(ctx, player);
                                })
                                .then(Commands.argument("target", EntityArgument.player())
                                        .requires(src -> src.hasPermission(2))
                                        .executes(ctx -> {
                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                            return showAllPoints(ctx, target);
                                        })
                                        .then(Commands.argument("tree", StringArgumentType.word())
                                                .suggests(SUGGEST_TREES)
                                                .executes(ctx -> {
                                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                                    String treeId = StringArgumentType.getString(ctx, "tree");
                                                    return showTreePoints(ctx, target, treeId);
                                                }))))
                        .then(Commands.literal("add")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 1_000_000))
                                                .executes(ctx -> {
                                                    return addPagePoints(ctx, null);
                                                })
                                                .then(Commands.argument("tree", StringArgumentType.word())
                                                        .suggests(SUGGEST_TREES)
                                                        .executes(ctx -> addPagePoints(ctx,
                                                                StringArgumentType.getString(ctx, "tree")))))))
                        .then(Commands.literal("set")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, 1_000_000))
                                                .executes(ctx -> {
                                                    return setPagePoints(ctx, null);
                                                })
                                                .then(Commands.argument("tree", StringArgumentType.word())
                                                        .suggests(SUGGEST_TREES)
                                                        .executes(ctx -> setPagePoints(ctx,
                                                                StringArgumentType.getString(ctx, "tree"))))))))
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
                                            int colon = key.lastIndexOf(':');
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
                            TalentDataManager.reloadDataPacks(ctx.getSource().getServer());
                            TalentService.onConfigReloaded(ctx.getSource().getServer());
                            TalentDataset ds = TalentDataManager.get();
                            int diag = TalentDataManager.errors().size() + TalentDataManager.warnings().size();
                            if (diag > 0) {
                                ctx.getSource().sendSuccess(() -> Component.translatable(
                                        "天赋数据已重新加载：%s 个天赋页 / %s 个天赋（%s 条诊断，使用 /talentatlas validate 查看）",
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

    private static int showAllPoints(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        TalentDataset ds = TalentDataManager.get();
        if (ds.trees.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("当前没有任何天赋页"), false);
            return 1;
        }
        PlayerTalentData pd = TalentService.data(target);
        for (TalentTree tree : ds.trees) {
            if (tree == null) continue;
            ctx.getSource().sendSuccess(() -> pageLine(target, tree, pd), false);
        }
        return 1;
    }

    private static int showTreePoints(CommandContext<CommandSourceStack> ctx, ServerPlayer target, String treeId) {
        TalentTree tree = TalentDataManager.get().findTree(treeId);
        if (tree == null) return failure(ctx, "天赋页不存在：%s", treeId);
        PlayerTalentData pd = TalentService.data(target);
        ctx.getSource().sendSuccess(() -> pageLine(target, tree, pd), false);
        return 1;
    }

    private static int addPagePoints(CommandContext<CommandSourceStack> ctx, String explicitTree)
            throws CommandSyntaxException {
        TalentDataset ds = TalentDataManager.get();
        String treeId = resolveTree(ctx, ds, explicitTree);
        if (treeId == null) return 0;
        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        int now = TalentService.addPoints(target, treeId, amount);
        TalentTree tree = ds.findTree(treeId);
        ctx.getSource().sendSuccess(() -> Component.translatable(
                "已为 %s 在天赋页 %s 增加 %s 个天赋点，当前可用 %s 点",
                nameOf(target), treeLabel(tree), amount, now), false);
        return 1;
    }

    private static int setPagePoints(CommandContext<CommandSourceStack> ctx, String explicitTree)
            throws CommandSyntaxException {
        TalentDataset ds = TalentDataManager.get();
        String treeId = resolveTree(ctx, ds, explicitTree);
        if (treeId == null) return 0;
        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        int now = TalentService.setPoints(target, treeId, amount);
        TalentTree tree = ds.findTree(treeId);
        ctx.getSource().sendSuccess(() -> Component.translatable(
                "已将 %s 在天赋页 %s 的可用天赋点设为 %s 点",
                nameOf(target), treeLabel(tree), now), false);
        return 1;
    }

    /** Resolves an omitted page when unambiguous; otherwise reports how to choose one. */
    private static String resolveTree(CommandContext<CommandSourceStack> ctx, TalentDataset ds, String explicit) {
        if (ds.trees.isEmpty()) {
            failure(ctx, "当前没有任何天赋页");
            return null;
        }
        if (explicit != null && !explicit.isBlank()) {
            if (ds.findTree(explicit) == null) {
                failure(ctx, "天赋页不存在：%s", explicit);
                return null;
            }
            return explicit;
        }
        if (ds.trees.size() == 1) return ds.trees.get(0).id;
        failure(ctx, "有多个天赋页，请指定页 ID：%s", treeIdList(ds));
        return null;
    }

    private static String treeIdList(TalentDataset ds) {
        List<String> ids = new ArrayList<>();
        for (TalentTree tree : ds.trees) {
            if (tree != null && tree.id != null) ids.add(tree.id);
        }
        return String.join(", ", ids);
    }

    private static String treeLabel(TalentTree tree) {
        if (tree == null) return "?";
        String name = tree.name == null ? "" : tree.name;
        return name.isBlank() || name.equals(tree.id) ? tree.id : name + " (" + tree.id + ")";
    }

    private static Component pageLine(ServerPlayer player, TalentTree tree, PlayerTalentData pd) {
        return Component.translatable("玩家 %s 的天赋页 %s：可用天赋点 %s，已投入 %s，已学等级合计 %s",
                nameOf(player), treeLabel(tree), pd.points(tree.id), pd.spent(tree.id), pd.ranksInTree(tree.id));
    }
}
