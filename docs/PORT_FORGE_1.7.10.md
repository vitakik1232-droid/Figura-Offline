# Forge 1.7.10 port status

The legacy client lives in `legacy-1.7.10/` and is built independently from the Architectury projects.

## Target and design constraints

- Minecraft 1.7.10, Forge 10.13.4.1614, Java 8.
- Gradle 4.4.1 with the GTNH ForgeGradle 1.2.11 fork.
- Keep modern source sets and build untouched.
- Preserve Figura avatar formats and Lua-facing behavior where practical; adapt all Minecraft integration to 1.7.10.
- The local client does not require Mojang/Yggdrasil identity or the remote Figura cloud backend.
- FSB transport, userdata upload/download and server avatar persistence remain deliberately deferred until the local client experience is substantially complete.

## Implemented and covered by Forge CI

- Forge bootstrap, local avatar commands and a minimal login/session handshake.
- Local folder loading for `avatar.json`, `.bbmodel`, `.lua` and `.ogg` assets, with safe relative file handling.
- Blockbench generic-model parsing for cube and mesh elements, cube UV faces, vertices/faces, nested outliner groups, pivots, static transforms and animation source.
- Per-avatar LuaJ runtime with module loading, circular-require checks, instruction budget, restricted globals and Figura-style lifecycle events.
- Lua model-part transforms and visibility; basic `vanilla_model` visibility control for head, hat, body, arms, legs and the whole player model.
- Blockbench keyframe playback for numeric position, rotation and scale channels, with linear, step, Catmull-Rom and cubic Bezier interpolation and common loop modes.
- First-pass local-player renderer for cubes and meshes with dynamic diffuse textures. Standard head/body/arm/leg group names are attached to the live 1.7.10 `ModelBiped` part transforms.
- Local `player` getters for position, rotation, velocity, look direction, body yaw, health, armor, food, experience, held/active item and common movement state.
- Read-only `world` API for time, weather, dimension, seed, height, spawn, biome, block state, light, redstone and sky visibility. Region reads are capped at 9×9×9 and do not load missing chunks.
- Read-only enumeration of currently loaded entities and players, including basic identity, transform, living-state and held-item information.
- Lua keybind API with keyboard/mouse bindings, press/release callbacks and GUI enablement.
- Action wheel Lua API: named pages, indexed actions, eight visible slots per group, title and color state, toggle callbacks, left/right click callbacks, scroll callbacks and page-group switching.
- Initial radial action wheel GUI, opened with **B**, with mouse selection, left/right click and scroll. It does not pause singleplayer.
- JUnit coverage for parser, package loading, Lua lifecycle, player/world API registration, keybinds, vanilla-model visibility, rig names and action-wheel page/action callbacks.

## Known gaps — not yet a complete Figura replacement

- No remote-player avatar synchronization/rendering; current preview is local-player only.
- The player rig mapping is a first compatibility layer, not a complete replacement for every vanilla/armor/cape/elytra pose or every custom parent type.
- Only diffuse textures are currently drawn. Emissive, normal and specular channels are parsed/preserved but not rendered.
- Expression-valued animation keyframes are not evaluated; only numeric keyframe values are supported.
- Audio assets are loaded into the avatar package, but in-game custom sound playback is not implemented yet.
- The action wheel is a functional first UI, but it does not yet include Figura's full icon/item/texture rendering and all page/action styling options.
- Nameplates, avatar editor, permission controls, full network synchronization and the remaining Figura API surface are not implemented.
- Forge CI proves compilation and JUnit behavior, not a real in-game visual test. Client startup, model alignment, GUI interaction and compatibility with other mods still require validation in a Forge 1.7.10 profile.

## Local use

Use `/figura load <folder>` to load a local avatar directory, `/figura reload` to reload it, `/figura status` to inspect the active path and `/figura unload` to remove it. Relative paths resolve from the Minecraft game directory.

The action wheel opens with **B** when the current avatar has an active page. Scroll changes the visible group; left/right mouse clicks invoke the corresponding action callbacks.
