package org.figuramc.figura.legacy1710;

import cpw.mods.fml.client.registry.ClientRegistry;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

/** Client-only key mappings for Figura interfaces. */
public final class LegacyKeyBindings {
    public static final KeyBinding ACTION_WHEEL = new KeyBinding(
            "key.figura.action_wheel",
            Keyboard.KEY_B,
            "key.categories.figura"
    );

    private static boolean registered;

    private LegacyKeyBindings() {
    }

    public static void register() {
        if (registered)
            return;
        ClientRegistry.registerKeyBinding(ACTION_WHEEL);
        registered = true;
    }
}
