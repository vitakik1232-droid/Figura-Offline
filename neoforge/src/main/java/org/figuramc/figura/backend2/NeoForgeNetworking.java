package org.figuramc.figura.backend2;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.figuramc.figura.FiguraMod;
import org.figuramc.figura.server.FSBCodec;
import org.figuramc.figura.server.PayloadWrapper;
import org.figuramc.figura.server.packets.Packet;
import org.figuramc.figura.server.packets.Packets;
import org.figuramc.figura.server.packets.Side;
import org.figuramc.figura.server.packets.handlers.s2c.Handlers;
import org.figuramc.figura.server.packets.handlers.s2c.S2CPacketHandler;
import org.figuramc.figura.server.utils.Identifier;

@EventBusSubscriber(modid = FiguraMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class NeoForgeNetworking {
    private NeoForgeNetworking() {
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("figura-fsb-v1").optional();
        Packets.forEachPacket((id, descriptor) -> registerPacket(registrar, id, descriptor));
    }

    private static <P extends Packet> void registerPacket(
            PayloadRegistrar registrar,
            Identifier id,
            Packets.PacketDescriptor<P> descriptor
    ) {
        ResourceLocation resourceLocation = ResourceLocation.fromNamespaceAndPath(id.namespace(), id.path());
        CustomPacketPayload.Type<PayloadWrapper<P>> type = new CustomPacketPayload.Type<>(resourceLocation);
        FSBCodec<P> codec = new FSBCodec<>(descriptor.constructor());

        if (descriptor.side() == Side.BOTH) {
            registrar.playBidirectional(type, codec, (payload, context) -> {
                if (context.flow() == PacketFlow.CLIENTBOUND) {
                    handleClientbound(payload, resourceLocation);
                }
            });
        } else if (descriptor.side() == Side.SERVER) {
            registrar.playToClient(type, codec, (payload, context) -> handleClientbound(payload, resourceLocation));
        } else {
            registrar.playToServer(type, codec, (payload, context) -> {
                // Figura Offline clients send these packets to the FSB server plugin.
                // A NeoForge server does not need to process clientbound FSB requests here.
            });
        }
    }

    private static <P extends Packet> void handleClientbound(
            PayloadWrapper<P> payload,
            ResourceLocation resourceLocation
    ) {
        S2CPacketHandler<P> handler = Handlers.getHandler(resourceLocation);
        if (handler != null) {
            handler.handle(payload.source());
        }
    }
}