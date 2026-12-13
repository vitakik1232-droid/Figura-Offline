package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarManager;
import org.figuramc.figura.legacy1710.avatar.LegacyActionWheelScreen;
import org.figuramc.figura.legacy1710.avatar.LegacyLuaRuntime;

public final class ClientAvatarTickHandler {
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        LegacyAvatarManager.tick();
        LegacyAvatarManager.worldTick();

        if (LegacyKeyBindings.ACTION_WHEEL.isPressed()) {
            Minecraft minecraft = Minecraft.getMinecraft();
            LegacyLuaRuntime runtime = LegacyAvatarManager.getRuntime();
            if (minecraft.currentScreen == null && runtime != null
                    && runtime.getActionWheel().isEnabled()) {
                minecraft.displayGuiScreen(new LegacyActionWheelScreen(runtime.getActionWheel()));
            }
        }
    }
}
