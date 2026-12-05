package dev.prismclickgui;

import net.minecraftforge.fml.common.Mod;

@Mod(PrismMod.ID)
public final class PrismMod {
    public static final String ID = "prismclickgui";
    public static final String VERSION = "1.5.0-local.1";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public PrismMod() { PlacementPoseSync.register(); }
}
