package com.talentatlas;

import com.talentatlas.network.ModNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(TalentAtlas.MODID)
public final class TalentAtlas {
    public static final String MODID = "talentatlas";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TalentAtlas() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, TalentAtlasConfig.SPEC);
        ModNetwork.register();
    }
}
