package org.figuramc.figura.backend2;


import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import org.figuramc.figura.FiguraMod;
import org.figuramc.figura.forge.FiguraModClientForge;
import org.figuramc.figura.server.packets.Packets;
import org.figuramc.figura.server.packets.Side;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Registers one optional Forge event channel per Figura packet.
 *
 * Do not multiplex these packets over a separate "figura:fsb" channel:
 * the Paper bridge exposes the original figura:<packet> plugin channels.
 */
public final class ForgeNetworking {
    private static final Map<org.figuramc.figura.server.utils.Identifier, EventNetworkChannel> CHANNELS = new HashMap<>();

    private ForgeNetworking() {
    }

    public static synchronized void init() {
        if (!CHANNELS.isEmpty()) return;

        Packets.forEachPacket((packetId, descriptor) -> {
            Minecraftnet.minecraft.resources.Identifier minecraftId = net.minecraft.resources.Identifier.fromNamespaceAndPath(packetId.namespace(), packetId.path());
            EventNetworkChannel channel = ChannelBuilder.named(minecraftId)
                    .networkProtocolVersion(1)
                    .acceptedVersions((status, version) -> true)
                    .optional()
                    .eventNetworkChannel();

            CHANNELS.put(packetId, channel);

            if (descriptor.side().receivedBy(Side.CLIENT)) {
                FiguraModClientForge.registerPacketListener(packetId, channel);
            }
        });

        FiguraMod.LOGGER.info("Registered " + CHANNELS.size() + " Forge FSB packet channels");
    }

    public static @Nullable EventNetworkChannel getChannel(org.figuramc.figura.server.utils.Identifier id) {
        return CHANNELS.get(id);
    }
}
