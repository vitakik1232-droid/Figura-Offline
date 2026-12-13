# Figura Offline — Forge 1.7.10

This directory is an isolated legacy Forge build. It deliberately does not use Architectury Loom or the modern source set, because those APIs target much newer Minecraft versions.

## Build

- Minecraft: 1.7.10
- Forge: 10.13.4.1614
- Java: 8
- Gradle: 4.4.1
- ForgeGradle: GTNH 1.2.11

Use Java 8 and Gradle 4.4.1, then run `gradle clean setupDecompWorkspace build` from this directory. The jar is written to `build/libs/`.

The upstream ForgeGradle 1.2 plugin still references a retired Minecraft download endpoint. This project uses the maintained GTNH 1.2.11 fork to avoid that broken download path. The decompiled workspace setup task must run before compilation so the legacy Forge binary is present on the compile classpath.

## Current milestone

The Forge 1.7.10 bootstrap has a server-authoritative connection handshake. The server sends the UUID it assigned to the player and whether the server is in online mode; the client does not contact Mojang to calculate or prove that identity. The server tracks protocol acknowledgements and clears its session state on logout.

Both client and server must have this legacy mod installed for the channel to be used.

## Not ported yet

This is not yet a full Figura feature port. The following systems still need dedicated 1.7.10 implementations and tests:

- Blockbench avatar model parsing and rendering
- player model replacement, armor and held-item rendering
- animations, texture and mesh handling
- Lua runtime and Figura API
- avatar upload/download, chunked FSB packets and persistence
- Figura GUI, permissions and scripting safety limits

The code is intentionally kept in a separate Gradle root so the existing 1.16.5–1.21 builds remain unchanged while the legacy implementation is developed.
