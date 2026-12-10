package org.figuramc.figura.server;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Set;

public class SpigotUtils {
    private static final Class<?>[] CHANNEL_ARGS = new Class<?>[] {String.class};

    public static Object call(Object o, String methodName, Class<?>[] types, Object... args) {
        try {
            Method method = o.getClass().getDeclaredMethod(methodName, types);
            return method.invoke(o, args);
        } catch (InvocationTargetException | IllegalAccessException | NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Registers an outgoing plugin channel for a player.
     *
     * Paper 1.21.11 removed CraftPlayer.addChannel(String) and exposes the
     * player's mutable channel set through CraftPlayer.channels(). Older
     * implementations are still supported through the legacy method.
     */
    @SuppressWarnings("unchecked")
    public static void addChannel(Object player, String channel) {
        mutatePlayerChannel(player, channel, true);
    }

    /**
     * Unregisters an outgoing plugin channel for a player.
     */
    @SuppressWarnings("unchecked")
    public static void removeChannel(Object player, String channel) {
        mutatePlayerChannel(player, channel, false);
    }

    @SuppressWarnings("unchecked")
    private static void mutatePlayerChannel(Object player, String channel, boolean add) {
        try {
            Method channelsMethod = player.getClass().getDeclaredMethod("channels");
            Object value = channelsMethod.invoke(player);
            if (value instanceof Set<?> channels) {
                Set<String> mutableChannels = (Set<String>) channels;
                if (add) {
                    mutableChannels.add(channel);
                } else {
                    mutableChannels.remove(channel);
                }
                return;
            }
        } catch (NoSuchMethodException ignored) {
            // Older CraftBukkit/Paper versions expose addChannel/removeChannel.
        } catch (InvocationTargetException | IllegalAccessException e) {
            throw new RuntimeException("Failed to access the player's plugin channel set", e);
        }

        call(player, add ? "addChannel" : "removeChannel", CHANNEL_ARGS, channel);
    }
}