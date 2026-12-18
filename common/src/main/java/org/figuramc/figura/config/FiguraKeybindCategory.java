package org.figuramc.figura.config;

import net.minecraft.client.KeyMapping;
import org.figuramc.figura.utils.FiguraIdentifier;

/**
 * Keeps Figura's key category independent from FiguraMod class initialization.
 *
 * Configs can be initialized while Minecraft is still initializing its input
 * constants. Loading FiguraMod at that point touches Forge's ModList before it
 * is ready, so the category lives in this small, dependency-safe holder.
 */
public final class FiguraKeybindCategory {
    public static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(new FiguraIdentifier("keys"));

    private FiguraKeybindCategory() {
    }
}
