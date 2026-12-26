package com.irontalents;

import com.irontalents.network.ModNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(IronTalents.MODID)
public final class IronTalents {
    public static final String MODID = "irontalents";
    public static final Logger LOGGER = LogUtils.getLogger();

    public IronTalents() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, IronTalentsConfig.SPEC);
        ModNetwork.register();
    }
}
