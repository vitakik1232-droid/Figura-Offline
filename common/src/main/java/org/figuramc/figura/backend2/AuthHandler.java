package org.figuramc.figura.backend2;

/**
 * Authentication is intentionally disabled in Figura-Offline.
 *
 * Player identity and authorization are provided by the connected Minecraft server.
 * Avatar data and pings use the server-side Figura Server Backend (FSB).
 */
public final class AuthHandler {
    private AuthHandler() {
    }

    public static void auth(boolean reAuth) {
        // Intentionally empty: never call Mojang joinServer or the remote Figura auth API.
    }
}
