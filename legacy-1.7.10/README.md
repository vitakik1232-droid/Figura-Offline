# Figura Offline — Forge 1.7.10

This directory is an isolated legacy Forge build. It deliberately does not use Architectury Loom or the modern source set, because those APIs target much newer Minecraft versions.

## Build

- Minecraft: 1.7.10
- Forge: 10.13.4.1614
- Java: 8
- Gradle: 2.14.1
- ForgeGradle: 1.2

Run `gradle clean build` from this directory. The jar is written to `build/libs/`.

## Current milestone

The first milestone establishes a real Forge 1.7.10 mod entrypoint and a server-authoritative connection handshake. The server sends the UUID it assigned to the player; the client does not need to contact Mojang to calculate or prove that identity. The handshake records whether the server is in online mode.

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
