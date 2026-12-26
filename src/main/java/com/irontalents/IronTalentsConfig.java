package com.irontalents;

import net.minecraftforge.common.ForgeConfigSpec;

/** Minimal progression knobs. Talent content itself lives exclusively in the JSON dataset. */
public final class IronTalentsConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.IntValue STARTING_POINTS = BUILDER
            .comment("Talent points given to a brand-new player (one who has no saved talent data yet). Default 0; modpacks grant points via commands or scripts.",
                    "新玩家首次获得天赋数据时的初始可用天赋点。默认 0，由整合包通过指令或脚本发放。")
            .defineInRange("starting_points", 0, 0, 1_000_000);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private IronTalentsConfig() {
    }
}
