package org.figuramc.figura.forge;

import net.minecraft.client.KeyMapping;
import java.util.ArrayList;
import java.util.List;

/** Safe keybind storage separated from the Forge mod entrypoint. */
public final class ForgeKeybinds {
    public static final List<KeyMapping> KEYBINDS = new ArrayList<>();
    private ForgeKeybinds() {}
}
