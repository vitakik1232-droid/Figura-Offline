package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

public final class ServerConnectionEvents {
    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) {
            return;
        }

        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        boolean onlineMode = server != null && server.isServerInOnlineMode();

        EntityPlayerMP player = (EntityPlayerMP) event.player;
        LegacyServerSessions.begin(player.getUniqueID(), onlineMode);
        LegacyNetwork.CHANNEL.sendTo(
                new ServerHelloMessage(
                        FiguraLegacyMod.PROTOCOL_VERSION,
                        player.getUniqueID(),
                        onlineMode
                ),
                player
        );
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            LegacyServerSessions.disconnect(event.player.getUniqueID());
        }
    }
}
