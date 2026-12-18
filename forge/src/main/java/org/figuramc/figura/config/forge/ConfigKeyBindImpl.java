package org.figuramc.figura.config.forge;

import org.figuramc.figura.config.ConfigKeyBind;
import org.figuramc.figura.forge.ForgeKeybinds;

public class ConfigKeyBindImpl {
    public static void addKeyBind(ConfigKeyBind keyBind) {
        ForgeKeybinds.KEYBINDS.add(keyBind);
    }
}
