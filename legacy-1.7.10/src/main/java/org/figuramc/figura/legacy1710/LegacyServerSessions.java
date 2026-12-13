package org.figuramc.figura.legacy1710;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Server-side state for clients that completed the Figura legacy handshake.
 * Player UUIDs are supplied by the running Minecraft server, including in offline mode.
 */
public final class LegacyServerSessions {
    private static final ConcurrentMap<UUID, Session> SESSIONS =
            new ConcurrentHashMap<UUID, Session>();

    private LegacyServerSessions() {
    }

    public static void begin(UUID playerId, boolean onlineMode) {
        if (playerId == null) {
            return;
        }
        SESSIONS.put(playerId, new Session(onlineMode));
    }

    public static boolean acknowledge(UUID playerId, int protocolVersion) {
        if (playerId == null) {
            return false;
        }

        Session session = SESSIONS.get(playerId);
        if (session == null) {
            return false;
        }

        if (protocolVersion != FiguraLegacyMod.PROTOCOL_VERSION) {
            SESSIONS.remove(playerId);
            return false;
        }

        session.ready = true;
        return true;
    }

    public static void disconnect(UUID playerId) {
        if (playerId != null) {
            SESSIONS.remove(playerId);
        }
    }

    public static boolean isReady(UUID playerId) {
        Session session = playerId == null ? null : SESSIONS.get(playerId);
        return session != null && session.ready;
    }

    public static boolean isOnlineMode(UUID playerId) {
        Session session = playerId == null ? null : SESSIONS.get(playerId);
        return session != null && session.onlineMode;
    }

    private static final class Session {
        private final boolean onlineMode;
        private volatile boolean ready;

        private Session(boolean onlineMode) {
            this.onlineMode = onlineMode;
            this.ready = false;
        }
    }
}
