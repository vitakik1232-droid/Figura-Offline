package org.figuramc.figura.fabric;

import io.netty.buffer.Unpooled;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.figuramc.figura.backend2.FabricNetworking;
import org.figuramc.figura.commands.fabric.FiguraServerCommandsFabric;
import org.figuramc.figura.server.FiguraModServer;
import org.figuramc.figura.server.FiguraPermissionNodes;
import org.figuramc.figura.server.PayloadWrapper;
import org.figuramc.figura.server.packets.Packet;
import org.figuramc.figura.server.packets.Side;
import org.figuramc.figura.server.packets.handlers.c2s.C2SPacketHandler;

import java.util.Optional;
import java.lang.reflect.Method;
import java.util.UUID;

public class FiguraServerFabric extends FiguraModServer implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        init();
        FabricNetworking.init(this::registerHandler, Side.SERVER);
        FiguraServerCommandsFabric.init();

        // FiguraModServer needs the live MinecraftServer before it can send packets.
        ServerLifecycleEvents.SERVER_STARTED.register(this::finishInitialization);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> close());
    }

    public <P extends Packet> void registerHandler(CustomPacketPayload.Type<PayloadWrapper<P>> type) {
        C2SPacketHandler<P> handler = getPacketHandler(type.id());
        if (handler != null) {
            ServerPlayNetworking.registerGlobalReceiver(type, new FabricServerHandler<>(handler));
        }
    }

    @Override
    protected void sendPacketInternal(UUID receiver, Packet packet) {
        ServerPlayer player = getServer().getPlayerList().getPlayer(receiver);
        if (player != null) {
            ServerPlayNetworking.send(player, new PayloadWrapper<>(packet));
        }
    }

    @Override
    public boolean getPermission(UUID uuid, FiguraPermissionNodes permission) {
        ServerPlayer player = getServer().getPlayerList().getPlayer(uuid);
        if (player == null) return false;
        Object result = invokePermissionApi("me.lucko.fabric.api.permissions.v0.Permissions", "check", player, permission.toString());
        return Boolean.TRUE.equals(result);
    }

    @Override
    public Optional<String> getOption(UUID uuid, FiguraPermissionNodes option) {
        ServerPlayer player = getServer().getPlayerList().getPlayer(uuid);
        if (player == null) return Optional.empty();
        Object result = invokePermissionApi("me.lucko.fabric.api.permissions.v0.Options", "get", player, option.toString());
        if (result instanceof Optional<?> optional) {
            return optional.map(String::valueOf);
        }
        return Optional.empty();
    }

    private static Object invokePermissionApi(String className, String methodName, ServerPlayer player, String key) {
        try {
            Class<?> api = Class.forName(className);
            for (Method method : api.getMethods()) {
                Class<?>[] parameters = method.getParameterTypes();
                if (method.getName().equals(methodName)
                        && parameters.length == 2
                        && parameters[0].isAssignableFrom(player.getClass())
                        && parameters[1] == String.class) {
                    return method.invoke(null, player, key);
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Permissions API is optional; deny permissions and return no option when unavailable.
        }
        return null;
    }

    private static class FabricServerHandler<P extends Packet> implements ServerPlayNetworking.PlayPayloadHandler<PayloadWrapper<P>> {

        private final C2SPacketHandler<P> parent;

        private FabricServerHandler(C2SPacketHandler<P> parent) {
            this.parent = parent;
        }

        @Override
        public void receive(PayloadWrapper<P> payload, ServerPlayNetworking.Context context) {
            P source = payload.source();
            parent.handle(context.player().getUUID(), source);
        }
    }
}
