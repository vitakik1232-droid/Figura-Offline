package org.figuramc.figura.neoforge;

import net.minecraft.client.KeyMapping;
import java.util.ArrayList;
import java.util.List;

/** Safe keybind storage isolated from the NeoForge entrypoint class. */
public final class NeoForgeKeybinds {
    public static final List<KeyMapping> KEYBINDS = new ArrayList<>();
    private NeoForgeKeybinds() {}
}
