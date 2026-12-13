package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import net.minecraft.entity.player.EntityPlayerMP;

public final class ClientHelloHandler implements IMessageHandler<ClientHelloMessage, IMessage> {
    @Override
    public IMessage onMessage(ClientHelloMessage message, MessageContext context) {
        EntityPlayerMP player = context.getServerHandler().playerEntity;
        if (player == null) {
            return null;
        }

        if (!LegacyServerSessions.acknowledge(player.getUniqueID(), message.getProtocolVersion())) {
            FiguraLegacyMod.LOGGER.warn(
                    "Figura handshake rejected for {}: client protocol {}",
                    player.getCommandSenderName(),
                    message.getProtocolVersion()
            );
            return null;
        }

        FiguraLegacyMod.LOGGER.info(
                "Figura legacy handshake complete for {} ({}, onlineMode={})",
                player.getCommandSenderName(),
                player.getUniqueID(),
                LegacyServerSessions.isOnlineMode(player.getUniqueID())
        );
        return null;
    }
}
