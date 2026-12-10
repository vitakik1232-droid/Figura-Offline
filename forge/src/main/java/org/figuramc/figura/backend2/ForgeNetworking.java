package org.figuramc.figura.backend2;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.payload.PayloadConnection;
import net.minecraftforge.network.payload.PayloadFlow;
import org.figuramc.figura.server.FSBCodec;
import org.figuramc.figura.server.PayloadWrapper;
import org.figuramc.figura.server.packets.Packet;
import org.figuramc.figura.server.packets.Packets;
import org.figuramc.figura.server.packets.Side;
import org.figuramc.figura.server.packets.handlers.s2c.Handlers;
import org.figuramc.figura.server.packets.handlers.s2c.S2CPacketHandler;
import org.figuramc.figura.server.utils.Identifier;

public final class ForgeNetworking {
    private static Channel<CustomPacketPayload> channel;

    private ForgeNetworking() {
    }

    public static synchronized void init() {
        if (channel != null) return;

        PayloadConnection<CustomPacketPayload> connection = ChannelBuilder
                .named(ResourceLocation.fromNamespaceAndPath("figura", "fsb"))
                .networkProtocolVersion(1)
                .optional()
                .payloadChannel();

        PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> play = connection.play();
        Packets.forEachPacket((id, descriptor) -> registerPacket(play, id, descriptor));
        channel = play.build();
    }

    private static <P extends Packet> void registerPacket(
            PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> play,
            Identifier id,
            Packets.PacketDescriptor<P> descriptor
    ) {
        ResourceLocation resourceLocation = ResourceLocation.fromNamespaceAndPath(id.namespace(), id.path());
        CustomPacketPayload.Type<PayloadWrapper<P>> type = new CustomPacketPayload.Type<>(resourceLocation);
        StreamCodec<RegistryFriendlyByteBuf, PayloadWrapper<P>> codec =
                forgeCodec(new FSBCodec<>(descriptor.constructor()));

        PacketFlow flow = descriptor.side() == Side.BOTH
                ? null
                : descriptor.side().sentBy(Side.SERVER) ? PacketFlow.CLIENTBOUND : PacketFlow.SERVERBOUND;

        play.flow(flow).add(type, codec, (payload, context) -> {
            if (context.isClientSide()) {
                S2CPacketHandler<P> handler = Handlers.getHandler(resourceLocation);
                if (handler != null) {
                    context.enqueueWork(() -> handler.handle(payload.source()));
                }
            }
            context.setPacketHandled(true);
        });
    }

    private static <P extends Packet> StreamCodec<RegistryFriendlyByteBuf, PayloadWrapper<P>> forgeCodec(
            FSBCodec<P> delegate
    ) {
        return new StreamCodec<>() {
            @Override
            public PayloadWrapper<P> decode(RegistryFriendlyByteBuf buffer) {
                return delegate.decode(buffer);
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buffer, PayloadWrapper<P> payload) {
                delegate.encode(buffer, payload);
            }
        };
    }

    public static void send(Packet packet) {
        Channel<CustomPacketPayload> current = channel;
        if (current == null) {
            throw new IllegalStateException("Figura FSB networking has not been initialized");
        }
        current.send(new PayloadWrapper<>(packet), PacketDistributor.SERVER.noArg());
    }
}