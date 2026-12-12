package org.figuramc.figura.entries;

import dev.architectury.injectables.annotations.ExpectPlatform;
import org.figuramc.figura.gui.widgets.PanelSelectorWidget;
import org.figuramc.figura.lua.FiguraAPIManager;
import org.figuramc.figura.lua.api.event.EventsAPI;
import org.figuramc.figura.lua.api.vanilla_model.VanillaModelAPI;
import org.figuramc.figura.lua.docs.FiguraDocsManager;
import org.figuramc.figura.permissions.PermissionManager;

import java.util.Set;

public class EntryPointManager {

    public static void init() {
        // APIs
        Set<FiguraAPI> apis = load("figura_api", FiguraAPI.class);
        FiguraAPIManager.initEntryPoints(apis);
        FiguraDocsManager.initEntryPoints(apis);

        // other
        PermissionManager.initEntryPoints(load("figura_permissions", FiguraPermissions.class));
        PanelSelectorWidget.initEntryPoints(load("figura_screen", FiguraScreen.class));
        VanillaModelAPI.initEntryPoints(load("figura_vanilla_part", FiguraVanillaPart.class));
        EventsAPI.initEntryPoints(load("figura_event", FiguraEvent.class));
    }

    public static void reinit() {
        PermissionManager.initEntryPoints(load("figura_permissions", FiguraPermissions.class));
    }

    @ExpectPlatform
    private static <T> Set<T> load(String name, Class<T> clazz) {
        // The merged common source set in the NeoForge dev launcher does not
        // receive Architectury's ExpectPlatform rewrite. Entry points are
        // optional extensions; omit them only in the isolated CI smoke test.
        if (Boolean.getBoolean("figura.standalone_testing"))
            return Set.of();
        throw new AssertionError();
    }
}
