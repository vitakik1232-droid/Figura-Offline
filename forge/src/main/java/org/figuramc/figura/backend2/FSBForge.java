package org.figuramc.figura.backend2;

import org.figuramc.figura.server.packets.Packet;

public final class FSBForge extends FSB {
    @Override
    public void sendPacket(Packet packet) {
        ForgeNetworking.send(packet);
    }
}