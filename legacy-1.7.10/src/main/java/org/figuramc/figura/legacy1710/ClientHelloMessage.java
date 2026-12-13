package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

public final class ClientHelloMessage implements IMessage {
    private int protocolVersion;

    public ClientHelloMessage() {
    }

    public ClientHelloMessage(int protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        protocolVersion = buffer.readInt();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(protocolVersion);
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }
}
