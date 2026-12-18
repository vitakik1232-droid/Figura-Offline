package org.figuramc.figura.neoforge;

import net.minecraft.client.KeyMapping;
import java.util.ArrayList;
import java.util.List;

/** Safe keybind storage separated from the NeoForge mod entrypoint. */
public final class NeoForgeKeybinds {
    public static final List<KeyMapping> KEYBINDS = new ArrayList<>();
    private NeoForgeKeybinds() {}
}
