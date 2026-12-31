package com.talentatlas.client;

import com.talentatlas.TalentAtlas;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = TalentAtlas.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    public static KeyMapping openKey;

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        openKey = new KeyMapping(
                "key.talentatlas.open",
                KeyConflictContext.UNIVERSAL,
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                "key.categories.talentatlas");
        event.register(openKey);
    }
}
