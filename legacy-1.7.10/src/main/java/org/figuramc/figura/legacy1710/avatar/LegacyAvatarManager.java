package org.figuramc.figura.legacy1710.avatar;

import org.figuramc.figura.legacy1710.FiguraLegacyMod;

import java.nio.file.Path;

/**
 * Owns the one local avatar currently previewed by the legacy client.
 * Remote players and server avatar storage are intentionally outside this class.
 */
public final class LegacyAvatarManager {
    private static LegacyAvatarPackage activeAvatar;
    private static LegacyLuaRuntime activeRuntime;
    private static Path activePath;

    private LegacyAvatarManager() {
    }

    public static synchronized void load(Path path) throws Exception {
        if (path == null)
            throw new IllegalArgumentException("Avatar path cannot be null");

        LegacyAvatarPackage nextAvatar = LegacyAvatarFolderLoader.load(path);
        LegacyLuaRuntime nextRuntime = new LegacyLuaRuntime(nextAvatar);
        if (!nextRuntime.initialize()) {
            String error = nextRuntime.getLastError();
            nextRuntime.close();
            throw new IllegalStateException(error == null ? "Avatar scripts failed to initialize" : error);
        }

        closeCurrent();
        activeAvatar = nextAvatar;
        activeRuntime = nextRuntime;
        activePath = nextAvatar.getSourceDirectory();
        FiguraLegacyMod.LOGGER.info(
                "Loaded local Figura avatar '{}' with {} model(s), {} script(s)",
                activePath.getFileName(),
                activeAvatar.getModels().size(),
                activeAvatar.getScripts().size()
        );
    }

    public static synchronized void reload() throws Exception {
        if (activePath == null)
            throw new IllegalStateException("No local avatar is loaded");
        load(activePath);
    }

    public static synchronized void unload() {
        closeCurrent();
        activeAvatar = null;
        activeRuntime = null;
        activePath = null;
    }

    private static void closeCurrent() {
        if (activeRuntime != null) {
            activeRuntime.close();
            activeRuntime = null;
        }
        LegacyAvatarRenderer.clear();
    }

    public static synchronized void tick() {
        if (activeRuntime != null)
            activeRuntime.tick();
    }

    public static synchronized void worldTick() {
        if (activeRuntime != null)
            activeRuntime.worldTick();
    }

    public static synchronized void render(float partialTick) {
        if (activeRuntime != null)
            activeRuntime.render(partialTick);
    }

    public static synchronized LegacyAvatarPackage getAvatar() {
        return activeAvatar;
    }

    public static synchronized LegacyLuaRuntime getRuntime() {
        return activeRuntime;
    }

    public static synchronized Path getActivePath() {
        return activePath;
    }

    public static synchronized boolean isLoaded() {
        return activeAvatar != null;
    }
}
