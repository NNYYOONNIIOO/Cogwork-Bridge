package com.cogwork.cogworkbridge.content.logistics.depot;

import com.cogwork.cogworkbridge.Reference;
import net.minecraftforge.common.config.Config;

@Config(modid = Reference.MOD_ID, name = Reference.MOD_ID + "/logistics")
public final class DepotConfig {
    @Config.RequiresMcRestart
    @Config.Comment("Allow a wrench to toggle a depot item outlet facing a receiver one block out and down.")
    public static boolean enableDepotOutput = false;

    private DepotConfig() { }
}
