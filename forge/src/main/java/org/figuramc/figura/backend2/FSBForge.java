package org.figuramc.figura.backend2;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.PacketDistributor;
import org.figuramc.figura.server.packets.Packet;
import org.figuramc.figura.utils.FriendlyByteBufWrapper;

/**
 * Forge transport for Figura's server-cloud protocol.
 *
 * Each packet keeps its own figura:<packet> channel so the transport remains
 * wire-compatible with the Bukkit/Paper plugin messaging bridge.
 */
public final class FSBForge extends FSB {
    @Override
    public void sendPacket(Packet packet) {
        var channel = ForgeNetworking.getChannel(packet.getId());
        if (channel == null) {
            FiguraModLogger.warn("No Forge FSB channel registered for " + packet.getId());
            return;
        }

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        packet.write(new FriendlyByteBufWrapper(buffer));
        channel.send(buffer, PacketDistributor.SERVER.noArg());
    }
}
