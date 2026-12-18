package org.figuramc.figura.config.neoforge;

import org.figuramc.figura.config.ConfigKeyBind;
import org.figuramc.figura.neoforge.NeoForgeKeybinds;

public class ConfigKeyBindImpl {
    public static void addKeyBind(ConfigKeyBind keyBind) {
        NeoForgeKeybinds.KEYBINDS.add(keyBind);
    }
}
