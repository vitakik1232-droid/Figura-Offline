package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(
        modid = FiguraLegacyMod.MOD_ID,
        name = FiguraLegacyMod.MOD_NAME,
        version = FiguraLegacyMod.VERSION,
        acceptedMinecraftVersions = "[1.7.10]"
)
public final class FiguraLegacyMod {
    public static final String MOD_ID = "figura";
    public static final String MOD_NAME = "Figura Offline";
    public static final String VERSION = "0.1.0-1.7.10";
    public static final int PROTOCOL_VERSION = 1;

    public static final Logger LOGGER = LogManager.getLogger(MOD_NAME);

    @SidedProxy(
            clientSide = "org.figuramc.figura.legacy1710.ClientProxy",
            serverSide = "org.figuramc.figura.legacy1710.CommonProxy"
    )
    public static CommonProxy PROXY;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LegacyNetwork.initialize();
        FMLCommonHandler.instance().bus().register(new ServerConnectionEvents());
        PROXY.preInit();
        LOGGER.info("Figura Offline legacy bootstrap loaded for Minecraft 1.7.10");
    }
}
