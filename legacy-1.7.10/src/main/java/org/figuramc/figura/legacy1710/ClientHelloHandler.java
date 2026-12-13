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

        if (message.getProtocolVersion() != FiguraLegacyMod.PROTOCOL_VERSION) {
            FiguraLegacyMod.LOGGER.warn(
                    "Client {} uses Figura protocol {}, server expects {}",
                    player.getCommandSenderName(),
                    message.getProtocolVersion(),
                    FiguraLegacyMod.PROTOCOL_VERSION
            );
            return null;
        }

        FiguraLegacyMod.LOGGER.info(
                "Figura legacy channel ready for {} ({})",
                player.getCommandSenderName(),
                player.getUniqueID()
        );
        return null;
    }
}
