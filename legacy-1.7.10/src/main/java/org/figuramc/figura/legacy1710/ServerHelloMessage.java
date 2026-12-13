package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

import java.util.UUID;

public final class ServerHelloMessage implements IMessage {
    private int protocolVersion;
    private UUID playerId;
    private boolean onlineMode;

    public ServerHelloMessage() {
    }

    public ServerHelloMessage(int protocolVersion, UUID playerId, boolean onlineMode) {
        if (playerId == null) {
            throw new IllegalArgumentException("playerId cannot be null");
        }
        this.protocolVersion = protocolVersion;
        this.playerId = playerId;
        this.onlineMode = onlineMode;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        protocolVersion = buffer.readInt();
        playerId = new UUID(buffer.readLong(), buffer.readLong());
        onlineMode = buffer.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(protocolVersion);
        buffer.writeLong(playerId.getMostSignificantBits());
        buffer.writeLong(playerId.getLeastSignificantBits());
        buffer.writeBoolean(onlineMode);
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public boolean isOnlineMode() {
        return onlineMode;
    }
}
