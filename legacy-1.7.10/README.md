# Figura Offline — Forge 1.7.10

This directory is an isolated legacy Forge build. It deliberately does not use Architectury Loom or the modern source set, because those APIs target much newer Minecraft versions.

## Build

- Minecraft: 1.7.10
- Forge: 10.13.4.1614
- Java: 8
- Gradle: 4.4.1
- ForgeGradle: GTNH 1.2.11

Use Java 8 and Gradle 4.4.1, then run `gradle clean setupDecompWorkspace build` from this directory. The jar is written to `build/libs/`.

## Porting order

The first target is Figura's client-side functionality, not backend transport:

1. Local avatar folder loading and Blockbench model data.
2. Lua runtime and Figura's avatar scripting API.
3. 1.7.10 player model attachment and rendering.
4. Animation playback, textures, sounds, action wheel and avatar UI.
5. Only after those are usable: FSB packets, remote userdata and server avatar storage.

## Implemented foundation

- Forge 1.7.10 bootstrap and a server-authoritative login handshake.
- A Minecraft-independent Blockbench data model and JSON parser.
- Parsing for cube elements, mesh vertices/faces, texture channels, nested outliner groups and animation source data.
- Local folder loading for `avatar.json`, `.bbmodel`, `.lua` and `.ogg` assets.
- Tests for model parsing and folder loading.

The parser does not yet execute Lua or render models. Those are the next client-side milestones.
