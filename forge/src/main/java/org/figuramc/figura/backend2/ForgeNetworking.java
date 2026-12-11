package org.figuramc.figura.backend2;

import net.minecraft.resources.ResourceLocation;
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
 * The channel IDs are deliberately the original figura:<packet> IDs. The
 * Paper bridge registers and routes those exact plugin-message channels.
 */
public final class ForgeNetworking {
    private static final Map<org.figuramc.figura.server.utils.Identifier, EventNetworkChannel> CHANNELS = new HashMap<>();

    private ForgeNetworking() {
    }

    public static synchronized void init() {
        if (!CHANNELS.isEmpty()) return;

        Packets.forEachPacket((packetId, descriptor) -> {
            ResourceLocation minecraftId = ResourceLocation.fromNamespaceAndPath(packetId.namespace(), packetId.path());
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

    public static @Nullable EventNetworkChannel getChannel(
            org.figuramc.figura.server.utils.Identifier id
    ) {
        return CHANNELS.get(id);
    }
}
