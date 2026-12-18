package org.figuramc.figura.forge;

import net.minecraft.client.KeyMapping;

import java.util.ArrayList;
import java.util.List;

/**
 * Keybind storage that can be used without initializing FiguraModClientForge.
 * The latter extends FiguraMod and must not be loaded during early Forge setup.
 */
public final class ForgeKeybinds {
    public static final List<KeyMapping> KEYBINDS = new ArrayList<>();

    private ForgeKeybinds() {
    }
}
