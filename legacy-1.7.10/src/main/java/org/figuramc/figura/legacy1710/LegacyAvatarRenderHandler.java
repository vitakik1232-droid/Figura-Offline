package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderPlayerEvent;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarManager;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarPackage;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarRenderer;

/**
 * First rendering milestone: draw the currently loaded local avatar only.
 * Remote-player rendering is deferred until the real FSB/avatar identity path exists.
 */
public final class LegacyAvatarRenderHandler {
    @SubscribeEvent
    public void onRenderPlayer(RenderPlayerEvent.Post event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || event.entityPlayer != minecraft.thePlayer)
            return;

        LegacyAvatarPackage avatar = LegacyAvatarManager.getAvatar();
        if (avatar == null)
            return;

        try {
            LegacyAvatarManager.render(event.partialRenderTick);
            LegacyAvatarRenderer.render(avatar, LegacyAvatarManager.getRuntime());
        } catch (Throwable error) {
            FiguraLegacyMod.LOGGER.error("Failed to render local Figura avatar", error);
        }
    }
}
