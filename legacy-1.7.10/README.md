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
- A per-avatar LuaJ runtime with script modules, Figura-style event registration, model/metadata globals and per-callback instruction limits.
- Tests for model parsing, folder loading, Lua modules and lifecycle events.

The parser and local Lua runtime are implemented. The first local-player rendering pass now draws Blockbench cube and mesh geometry with dynamic diffuse textures. Numeric Blockbench position/rotation/scale keyframes are sampled and applied during rendering, and Lua can control model-part transforms and visibility. Advanced texture channels, expression-valued keyframes, full model-space alignment, the complete Figura API surface and the full UI remain in progress.

Use `/figura load <folder>` to load a local avatar directory, `/figura reload` to reload it, `/figura status` to inspect the active path and `/figura unload` to remove it. Relative paths are resolved from the Minecraft game directory.
