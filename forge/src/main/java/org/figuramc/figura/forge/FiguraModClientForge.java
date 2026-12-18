package org.figuramc.figura.forge;

import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.EventNetworkChannel;
import org.figuramc.figura.FiguraMod;
import org.figuramc.figura.config.ConfigManager;
import org.figuramc.figura.config.forge.ModConfig;
import org.figuramc.figura.utils.forge.FiguraResourceListenerImpl;
import org.figuramc.figura.backend2.ForgeNetworking;
import org.figuramc.figura.backend2.FSBForge;
import org.figuramc.figura.server.packets.Packet;
import org.figuramc.figura.server.packets.handlers.s2c.Handlers;
import org.figuramc.figura.server.packets.handlers.s2c.S2CPacketHandler;
import org.figuramc.figura.server.utils.Identifier;
import org.figuramc.figura.utils.FriendlyByteBufWrapper;

import java.util.function.Consumer;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = FiguraMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class FiguraModClientForge extends FiguraMod {
    // keybinds stored here
    public static List<KeyMapping> KEYBINDS = ForgeKeybinds.KEYBINDS;

    @SubscribeEvent
    public static void onInitializeClient(FMLClientSetupEvent event) {
        ForgeNetworking.init();
        new FSBForge();
        onClientInit();
        ModConfig.registerConfigScreen();
    }

    @SubscribeEvent
    public static void registerResourceListener(RegisterClientReloadListenersEvent event) {
        getResourceListeners().forEach(figuraResourceListener -> event.registerReloadListener((FiguraResourceListenerImpl)figuraResourceListener));
    }

    public static void registerPacketListener(Identifier id, EventNetworkChannel channel) {
        S2CPacketHandler<?> handler = Handlers.getHandler(id);
        if (handler != null) {
            channel.addListener(new ForgeNetworkListener<>(id, handler));
        }
    }

    private static final class ForgeNetworkListener<P extends Packet> implements Consumer<CustomPayloadEvent> {
        private final Identifier id;
        private final S2CPacketHandler<P> handler;

        private ForgeNetworkListener(Identifier id, S2CPacketHandler<P> handler) {
            this.id = id;
            this.handler = handler;
        }

        @Override
        public void accept(CustomPayloadEvent event) {
            if (event.getPayload() == null) return;
            CustomPayloadEvent.Context context = event.getSource();
            if (!context.isClientSide()) return;

            try {
                P packet = handler.serialize(new FriendlyByteBufWrapper(event.getPayload()));
                context.enqueueWork(() -> handler.handle(packet));
                context.setPacketHandled(true);
            } catch (Exception e) {
                FiguraMod.LOGGER.error("Failed to handle FSB packet " + id, e);
            }
        }
    }

    @SubscribeEvent
    public static void registerKeyBinding(RegisterKeyMappingsEvent event) {
        // Config has to be initialized here, so that the keybinds exist on time
        ConfigManager.init();
        for (KeyMapping value : KEYBINDS) {
            if(value != null)
                event.register(value);
        }
    }
}
