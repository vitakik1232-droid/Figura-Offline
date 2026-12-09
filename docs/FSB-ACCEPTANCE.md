# FSB offline-mode acceptance checklist

Target branch: `1.20` (Minecraft 1.20.1).

## Automated checks

- [ ] Gradle build completes for Fabric.
- [ ] Gradle build completes for Forge.
- [ ] Gradle build completes for Spigot.
- [ ] GitHub Actions uploads all three artifact groups.

## Manual server checks

Run these checks with two clients using the same game version and loader.

1. Start a Fabric or Forge dedicated server with Figura installed, or a Paper/Spigot server with the shaded Figura Spigot plugin.
2. Start both clients in offline mode and connect them to that server.
3. Confirm both clients receive the FSB-connected notification without any Mojang session-authentication attempt.
4. Upload an avatar from client A; verify client B receives the avatar and renders it.
5. Change the avatar and repeat; verify the new data replaces the previous selection.
6. Send a Figura ping from A and verify B receives it.
7. Disconnect and reconnect both clients; verify player state is cleaned up and avatars can be fetched again.
8. Restart the server; verify avatar/user data persisted.

## Identity note

The server supplies the player UUID used by FSB. On a vanilla offline-mode server this is normally name-derived; server operators who need authenticated identities should use a trusted authentication plugin or proxy.
