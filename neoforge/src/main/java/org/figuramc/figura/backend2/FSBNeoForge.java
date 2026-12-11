package org.figuramc.figura.backend2;

import net.neoforged.neoforge.network.PacketDistributor;
import org.figuramc.figura.server.packets.Packet;

public final class FSBNeoForge extends FSB {
    @Override
    public void sendPacket(Packet packet) {
        PacketDistributor.sendToServer(new org.figuramc.figura.server.PayloadWrapper<>(packet));
    }
}