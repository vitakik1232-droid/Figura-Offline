# Forge 1.7.10 port status

The legacy port lives in `legacy-1.7.10/` and is built independently from the Architectury projects.

## Design constraints

- Keep the existing modern branches and build untouched.
- Target Forge 10.13.4.1614 and Java 8.
- Use Gradle 4.4.1 with the GTNH ForgeGradle 1.2.11 fork.
- Preserve Figura's avatar format and Lua-facing behavior where possible, but adapt all Minecraft integration to the 1.7.10 APIs.
- Do not let the 1.7.10 client depend on Mojang/Yggdrasil identity or the remote Figura cloud backend.

## Client-side milestones

1. **Avatar source loader and Blockbench parser** — load avatar.json, Blockbench cube/mesh elements, texture channels, outliner groups, animation source and local script/audio assets. Initial neutral data model and parser are implemented with tests.
2. **Lua runtime** — execute local avatar scripts in a restricted LuaJ environment and expose Figura-style avatar, model, event and animation APIs.
3. **Model bridge and renderer** — map parsed groups/elements onto a Forge 1.7.10 player model, including cubes, meshes, UVs and textures.
4. **Animation runtime** — evaluate Blockbench keyframes and apply position, rotation and scale transforms to model parts.
5. **Figura UI and interactions** — avatar selection/editor entry points, action wheel, keybinds, nameplates and other client-facing features.
6. **Compatibility and validation** — test local avatars, nested model folders, multiple textures, meshes, Lua callbacks, model reload and client startup on a real Forge 1.7.10 profile.

## Backend milestone (deferred)

Only after the local client-side Figura experience is usable:

- port the FSB handshake and packet descriptors;
- add userdata and avatar upload/download streams;
- implement server-side persistence and permissions;
- test offline-mode multiplayer and reconnect synchronization.

A successful Gradle build proves compilation only. Runtime rendering and Lua integration must be tested separately.
