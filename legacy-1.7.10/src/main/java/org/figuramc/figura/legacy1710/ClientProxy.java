package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarManager;

public final class ClientProxy extends CommonProxy {
    @Override
    public void preInit() {
        LegacyKeyBindings.register();
        FMLCommonHandler.instance().bus().register(new ClientConnectionEvents());
        FMLCommonHandler.instance().bus().register(new ClientAvatarTickHandler());
        MinecraftForge.EVENT_BUS.register(new LegacyAvatarRenderHandler());
        LegacyFiguraCommand.register();
    }

    @Override
    public void onServerHello(ServerHelloMessage message) {
        LegacySession.accept(message);
        LegacyNetwork.CHANNEL.sendToServer(new ClientHelloMessage(FiguraLegacyMod.PROTOCOL_VERSION));

        FiguraLegacyMod.LOGGER.info(
                "Figura server handshake accepted. UUID={}, serverOnlineMode={}",
                message.getPlayerId(),
                message.isOnlineMode()
        );
    }

    private static final class ClientConnectionEvents {
        @SubscribeEvent
        public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
            LegacySession.reset();
            LegacyAvatarManager.unload();
        }
    }
}
