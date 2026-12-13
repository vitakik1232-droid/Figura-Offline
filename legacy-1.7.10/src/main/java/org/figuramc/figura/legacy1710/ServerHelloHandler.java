package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public final class ServerHelloHandler implements IMessageHandler<ServerHelloMessage, IMessage> {
    @Override
    public IMessage onMessage(ServerHelloMessage message, MessageContext context) {
        if (message.getProtocolVersion() != FiguraLegacyMod.PROTOCOL_VERSION) {
            FiguraLegacyMod.LOGGER.warn(
                    "Server Figura protocol {} is incompatible with client protocol {}",
                    message.getProtocolVersion(),
                    FiguraLegacyMod.PROTOCOL_VERSION
            );
            LegacySession.reset();
            return null;
        }

        FiguraLegacyMod.PROXY.onServerHello(message);
        return null;
    }
}
