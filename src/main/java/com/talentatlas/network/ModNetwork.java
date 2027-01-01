package com.talentatlas.network;

import com.talentatlas.TalentAtlas;
import com.talentatlas.data.TalentDataManager;
import com.talentatlas.i18n.Phrase;
import com.talentatlas.player.TalentService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public final class ModNetwork {
    private static final String PROTOCOL = "3";
    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(new ResourceLocation(TalentAtlas.MODID, "main"))
            .networkProtocolVersion(() -> PROTOCOL)
            .clientAcceptedVersions(PROTOCOL::equals)
            .serverAcceptedVersions(PROTOCOL::equals)
            .simpleChannel();

    public static final int KIND_SAVE = 1;
    public static final int KIND_LEARN = 2;
    public static final int KIND_RESET = 3;

    private ModNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, SyncPayload.class, SyncPayload::encode, SyncPayload::decode, SyncPayload::handle);
        CHANNEL.registerMessage(1, RequestSyncPayload.class, RequestSyncPayload::encode, RequestSyncPayload::decode, RequestSyncPayload::handle);
        CHANNEL.registerMessage(2, OpenScreenPayload.class, OpenScreenPayload::encode, OpenScreenPayload::decode, OpenScreenPayload::handle);
        CHANNEL.registerMessage(3, LearnPayload.class, LearnPayload::encode, LearnPayload::decode, LearnPayload::handle);
        CHANNEL.registerMessage(4, ResetPayload.class, ResetPayload::encode, ResetPayload::decode, ResetPayload::handle);
        CHANNEL.registerMessage(5, SavePayload.class, SavePayload::encode, SavePayload::decode, SavePayload::handle);
        CHANNEL.registerMessage(6, FeedbackPayload.class, FeedbackPayload::encode, FeedbackPayload::decode, FeedbackPayload::handle);
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }

    public static void sendToPlayer(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static void sendSync(ServerPlayer player) {
        sendToPlayer(player, TalentService.buildSync(player));
    }

    public static void sendFeedback(ServerPlayer player, int kind, boolean ok, Phrase message) {
        sendToPlayer(player, new FeedbackPayload(kind, ok, message));
    }

    public static void sendOpenScreen(ServerPlayer player, boolean startEditing) {
        sendToPlayer(player, new OpenScreenPayload(startEditing));
    }

    // ------------------------------------------------------------------ packets

    public static final class SyncPayload {
        public final String datasetJson;
        public final Map<String, Integer> ranks;
        public final Map<String, Integer> pointsByTree;
        public final Map<String, Integer> spentByTree;
        public final Set<String> triggerReady;
        public final boolean canEdit;
        public final List<Phrase> errors;
        public final List<Phrase> warnings;

        public SyncPayload(String datasetJson, Map<String, Integer> ranks,
                           Map<String, Integer> pointsByTree, Map<String, Integer> spentByTree,
                           Set<String> triggerReady,
                           boolean canEdit, List<Phrase> errors, List<Phrase> warnings) {
            this.datasetJson = datasetJson;
            this.ranks = ranks;
            this.pointsByTree = pointsByTree;
            this.spentByTree = spentByTree;
            this.triggerReady = triggerReady;
            this.canEdit = canEdit;
            this.errors = errors;
            this.warnings = warnings;
        }

        public static void encode(SyncPayload msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.datasetJson, TalentDataManager.MAX_JSON_CHARS);
            writeIntMap(buf, msg.pointsByTree);
            writeIntMap(buf, msg.spentByTree);
            buf.writeVarInt(msg.triggerReady.size());
            for (String key : msg.triggerReady) buf.writeUtf(key, 512);
            buf.writeBoolean(msg.canEdit);
            buf.writeVarInt(msg.ranks.size());
            for (Map.Entry<String, Integer> e : msg.ranks.entrySet()) {
                buf.writeUtf(e.getKey(), 512);
                buf.writeVarInt(e.getValue());
            }
            writePhrases(buf, msg.errors);
            writePhrases(buf, msg.warnings);
        }

        public static SyncPayload decode(FriendlyByteBuf buf) {
            String json = buf.readUtf(TalentDataManager.MAX_JSON_CHARS);
            Map<String, Integer> pointsByTree = readIntMap(buf);
            Map<String, Integer> spentByTree = readIntMap(buf);
            int readyCount = buf.readVarInt();
            Set<String> triggerReady = new LinkedHashSet<>();
            for (int i = 0; i < readyCount; i++) triggerReady.add(buf.readUtf(512));
            boolean canEdit = buf.readBoolean();
            int n = buf.readVarInt();
            Map<String, Integer> ranks = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) {
                ranks.put(buf.readUtf(512), buf.readVarInt());
            }
            List<Phrase> errors = readPhrases(buf);
            List<Phrase> warnings = readPhrases(buf);
            return new SyncPayload(json, ranks, pointsByTree, spentByTree, triggerReady, canEdit, errors, warnings);
        }

        public static void handle(SyncPayload msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.talentatlas.client.ClientPacketHandler.onSync(msg)));
            ctx.get().setPacketHandled(true);
        }
    }

    private static void writePhrases(FriendlyByteBuf buf, List<Phrase> values) {
        buf.writeVarInt(values.size());
        for (Phrase p : values) Phrase.write(buf, p == null ? new Phrase("") : p);
    }

    private static void writeIntMap(FriendlyByteBuf buf, Map<String, Integer> values) {
        buf.writeVarInt(values.size());
        for (Map.Entry<String, Integer> e : values.entrySet()) {
            buf.writeUtf(e.getKey(), 256);
            buf.writeVarInt(e.getValue() == null ? 0 : Math.max(0, e.getValue()));
        }
    }

    private static Map<String, Integer> readIntMap(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            out.put(buf.readUtf(256), buf.readVarInt());
        }
        return out;
    }

    private static List<Phrase> readPhrases(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Phrase> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(Phrase.read(buf));
        return out;
    }

    public static final class RequestSyncPayload {
        public static void encode(RequestSyncPayload msg, FriendlyByteBuf buf) {
        }

        public static RequestSyncPayload decode(FriendlyByteBuf buf) {
            return new RequestSyncPayload();
        }

        public static void handle(RequestSyncPayload msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sender = ctx.get().getSender();
                if (sender != null) sendSync(sender);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static final class OpenScreenPayload {
        public final boolean startEditing;

        public OpenScreenPayload(boolean startEditing) {
            this.startEditing = startEditing;
        }

        public static void encode(OpenScreenPayload msg, FriendlyByteBuf buf) {
            buf.writeBoolean(msg.startEditing);
        }

        public static OpenScreenPayload decode(FriendlyByteBuf buf) {
            return new OpenScreenPayload(buf.readBoolean());
        }

        public static void handle(OpenScreenPayload msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.talentatlas.client.ClientPacketHandler.onOpenScreen(msg.startEditing)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static final class LearnPayload {
        public final String treeId;
        public final String nodeId;

        public LearnPayload(String treeId, String nodeId) {
            this.treeId = treeId;
            this.nodeId = nodeId;
        }

        public static void encode(LearnPayload msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.treeId, 256);
            buf.writeUtf(msg.nodeId, 256);
        }

        public static LearnPayload decode(FriendlyByteBuf buf) {
            return new LearnPayload(buf.readUtf(256), buf.readUtf(256));
        }

        public static void handle(LearnPayload msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sender = ctx.get().getSender();
                if (sender == null) return;
                TalentService.OpResult result = TalentService.learn(sender, msg.treeId, msg.nodeId);
                sendFeedback(sender, KIND_LEARN, result.ok, result.message);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static final class ResetPayload {
        public static void encode(ResetPayload msg, FriendlyByteBuf buf) {
        }

        public static ResetPayload decode(FriendlyByteBuf buf) {
            return new ResetPayload();
        }

        public static void handle(ResetPayload msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sender = ctx.get().getSender();
                if (sender == null) return;
                TalentService.OpResult result = TalentService.reset(sender);
                sendFeedback(sender, KIND_RESET, result.ok, result.message);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static final class SavePayload {
        public final String json;

        public SavePayload(String json) {
            this.json = json;
        }

        public static void encode(SavePayload msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.json, TalentDataManager.MAX_JSON_CHARS);
        }

        public static SavePayload decode(FriendlyByteBuf buf) {
            return new SavePayload(buf.readUtf(TalentDataManager.MAX_JSON_CHARS));
        }

        public static void handle(SavePayload msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sender = ctx.get().getSender();
                if (sender == null) return;
                if (!TalentService.canEdit(sender)) {
                    sendFeedback(sender, KIND_SAVE, false, new Phrase("没有权限：只有单人房主或管理员可以保存天赋数据"));
                    return;
                }
                TalentDataManager.SaveResult result = TalentDataManager.saveFromEditor(msg.json, sender.server);
                if (result.ok) {
                    sendFeedback(sender, KIND_SAVE, true, result.message);
                    TalentService.onConfigReloaded(sender.server);
                    TalentDataManager.reloadDataPacks(sender.server);
                } else {
                    sendFeedback(sender, KIND_SAVE, false, result.message);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static final class FeedbackPayload {
        public final int kind;
        public final boolean ok;
        public final Phrase message;

        public FeedbackPayload(int kind, boolean ok, Phrase message) {
            this.kind = kind;
            this.ok = ok;
            this.message = message == null ? new Phrase("") : message;
        }

        public static void encode(FeedbackPayload msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.kind);
            buf.writeBoolean(msg.ok);
            Phrase.write(buf, msg.message);
        }

        public static FeedbackPayload decode(FriendlyByteBuf buf) {
            return new FeedbackPayload(buf.readVarInt(), buf.readBoolean(), Phrase.read(buf));
        }

        public static void handle(FeedbackPayload msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.talentatlas.client.ClientPacketHandler.onFeedback(msg.kind, msg.ok, msg.message)));
            ctx.get().setPacketHandled(true);
        }
    }
}
