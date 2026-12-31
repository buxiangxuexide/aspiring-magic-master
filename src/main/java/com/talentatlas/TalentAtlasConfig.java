package com.talentatlas;

import net.minecraftforge.common.ForgeConfigSpec;

/** Minimal progression knobs. Talent content itself lives exclusively in the JSON dataset. */
public final class TalentAtlasConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.IntValue STARTING_POINTS = BUILDER
            .comment("Talent points given to a brand-new player in each talent page (one who has no saved talent data yet). Default 0; authors can configure per-page point rules and modpacks can grant points via commands.",
                    "新玩家首次获得天赋数据时，每个天赋页的初始可用天赋点。默认 0；作者可配置每页的点数获取规则，也可由整合包通过指令发放。")
            .defineInRange("starting_points", 0, 0, 1_000_000);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private TalentAtlasConfig() {
    }
}
