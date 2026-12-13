package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarManager;

public final class ClientAvatarTickHandler {
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        LegacyAvatarManager.tick();
        LegacyAvatarManager.worldTick();
    }
}
