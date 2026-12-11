package org.figuramc.figura.backend2;

import net.neoforged.neoforge.network.PacketDistributor;
import org.figuramc.figura.server.PayloadWrapper;
import org.figuramc.figura.server.packets.Packet;

/** NeoForge client adapter; packet identifiers stay identical to the Paper bridge. */
public final class FSBNeoForge extends FSB {
    @Override
    public void sendPacket(Packet packet) {
        PacketDistributor.sendToServer(new PayloadWrapper<>(packet));
    }
}
