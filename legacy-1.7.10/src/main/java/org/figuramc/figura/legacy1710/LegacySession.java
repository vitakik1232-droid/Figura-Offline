package org.figuramc.figura.legacy1710;

import java.util.UUID;

public final class LegacySession {
    private static volatile boolean connected;
    private static volatile UUID playerId;
    private static volatile boolean onlineMode;

    private LegacySession() {
    }

    public static void accept(ServerHelloMessage message) {
        if (message == null || message.getPlayerId() == null) {
            reset();
            return;
        }

        playerId = message.getPlayerId();
        onlineMode = message.isOnlineMode();
        connected = true;
    }

    public static void reset() {
        connected = false;
        playerId = null;
        onlineMode = false;
    }

    public static boolean isConnected() {
        return connected;
    }

    public static UUID getPlayerId() {
        return playerId;
    }

    public static boolean isOnlineMode() {
        return onlineMode;
    }
}
