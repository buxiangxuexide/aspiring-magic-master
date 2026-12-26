package com.irontalents.client;

import com.irontalents.network.ModNetwork;
import com.irontalents.i18n.Phrase;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** Client-side packet entry points. Loaded only on the physical client. */
@OnlyIn(Dist.CLIENT)
public final class ClientPacketHandler {
    private ClientPacketHandler() {
    }

    public static void onSync(ModNetwork.SyncPayload payload) {
        TalentClientState.accept(payload);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TalentScreen screen) {
            screen.onServerSync();
        }
    }

    public static void onOpenScreen(boolean startEditing) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.setScreen(new TalentScreen(startEditing && TalentClientState.canEdit));
    }

    public static void onFeedback(int kind, boolean ok, Phrase message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TalentScreen screen) {
            screen.onFeedback(kind, ok, message.resolve());
        } else if (mc.player != null && message != null && !message.key.isEmpty()) {
            mc.player.displayClientMessage(message.component(), false);
        }
    }
}
