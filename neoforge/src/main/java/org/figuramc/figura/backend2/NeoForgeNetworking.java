package org.figuramc.figura.backend2;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.figuramc.figura.FiguraMod;
import org.figuramc.figura.server.FSBCodec;
import org.figuramc.figura.server.PayloadWrapper;
import org.figuramc.figura.server.packets.Packet;
import org.figuramc.figura.server.packets.Packets;
import org.figuramc.figura.server.packets.Side;
import org.figuramc.figura.server.packets.handlers.s2c.Handlers;
import org.figuramc.figura.server.packets.handlers.s2c.S2CPacketHandler;

/**
 * NeoForge payload registration for the Figura/Paper bridge.
 *
 * The payload type for every message remains figura:<packet>, matching the
 * plugin channels registered by the Spigot/Paper server plugin.
 */
@EventBusSubscriber(modid = FiguraMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NeoForgeNetworking {
    private NeoForgeNetworking() {
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("figura-fsb-v1").optional();
        Packets.forEachPacket((packetId, descriptor) ->
                registerPacket(registrar, packetId, descriptor));
    }

    @SubscribeEvent
    public static void registerClientHandlers(RegisterClientPayloadHandlersEvent event) {
        Packets.forEachPacket((packetId, descriptor) -> {
            if (!descriptor.side().receivedBy(Side.CLIENT)) return;

            Identifier id = Identifier.fromNamespaceAndPath(packetId.namespace(), packetId.path());
            CustomPacketPayload.Type<PayloadWrapper> type = new CustomPacketPayload.Type<>(id);
            event.register(type, (payload, context) -> handleClientbound(payload, context, id));
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void registerPacket(
            PayloadRegistrar registrar,
            org.figuramc.figura.server.utils.Identifier packetId,
            Packets.PacketDescriptor<?> descriptor
    ) {
        Identifier id = Identifier.fromNamespaceAndPath(packetId.namespace(), packetId.path());
        CustomPacketPayload.Type<PayloadWrapper> type = new CustomPacketPayload.Type<>(id);
        FSBCodec codec = new FSBCodec(descriptor.constructor());

        if (descriptor.side() == Side.CLIENT) {
            // Client -> Paper. The Paper plugin consumes the same figura:<packet> channel.
            registrar.playToServer(type, codec, (payload, context) -> {
                // A NeoForge server is not the Figura server bridge.
            });
        } else if (descriptor.side() == Side.SERVER) {
            // Paper -> client. The handler is installed in RegisterClientPayloadHandlersEvent.
            registrar.playToClient(type, codec);
        } else {
            // Stream/control packets can travel in either direction.
            registrar.playBidirectional(type, codec, (payload, context) -> {
                // Serverbound packets are handled by the Paper plugin.
            });
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void handleClientbound(
            PayloadWrapper payload,
            IPayloadContext context,
            Identifier id
    ) {
        S2CPacketHandler handler = Handlers.getHandler(id);
        if (handler != null) {
            handler.handle(payload.source());
        }
    }
}
