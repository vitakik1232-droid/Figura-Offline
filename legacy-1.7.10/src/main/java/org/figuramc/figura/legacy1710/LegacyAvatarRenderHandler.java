package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraftforge.client.event.RenderPlayerEvent;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarManager;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarPackage;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarRenderer;
import org.figuramc.figura.legacy1710.avatar.LegacyLuaRuntime;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Local-player avatar rendering and scoped vanilla-model visibility overrides.
 * The original ModelBiped flags are restored after every render pass.
 */
public final class LegacyAvatarRenderHandler {
    private final Map<ModelBiped, boolean[]> visibilitySnapshots =
            new IdentityHashMap<ModelBiped, boolean[]>();

    @SubscribeEvent
    public void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || event.entityPlayer != minecraft.thePlayer)
            return;

        ModelBiped model = event.renderer == null ? null : event.renderer.modelBipedMain;
        if (model == null)
            return;

        // Restore a stale snapshot first, e.g. if another mod cancelled a render
        // after our Pre callback and Forge never posted its matching Post event.
        restoreVisibility(model);

        LegacyLuaRuntime runtime = LegacyAvatarManager.getRuntime();
        if (runtime == null)
            return;

        boolean[] original = captureVisibility(model);
        visibilitySnapshots.put(model, original);

        setVisible(model.bipedHead, original[0] && runtime.isVanillaModelPartVisible("HEAD"));
        setVisible(model.bipedHeadwear, original[1] && runtime.isVanillaModelPartVisible("HAT"));
        setVisible(model.bipedBody, original[2] && runtime.isVanillaModelPartVisible("BODY"));
        setVisible(model.bipedLeftArm, original[3] && runtime.isVanillaModelPartVisible("LEFT_ARM"));
        setVisible(model.bipedRightArm, original[4] && runtime.isVanillaModelPartVisible("RIGHT_ARM"));
        setVisible(model.bipedLeftLeg, original[5] && runtime.isVanillaModelPartVisible("LEFT_LEG"));
        setVisible(model.bipedRightLeg, original[6] && runtime.isVanillaModelPartVisible("RIGHT_LEG"));
    }

    @SubscribeEvent
    public void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        ModelBiped model = event.renderer == null ? null : event.renderer.modelBipedMain;
        restoreVisibility(model);

        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || event.entityPlayer != minecraft.thePlayer)
            return;

        LegacyAvatarPackage avatar = LegacyAvatarManager.getAvatar();
        if (avatar == null)
            return;

        try {
            LegacyAvatarManager.render(event.partialRenderTick);
            LegacyAvatarRenderer.render(avatar, LegacyAvatarManager.getRuntime(),
                    event.renderer == null ? null : event.renderer.modelBipedMain);
        } catch (Throwable error) {
            FiguraLegacyMod.LOGGER.error("Failed to render local Figura avatar", error);
        }
    }

    private boolean[] captureVisibility(ModelBiped model) {
        return new boolean[]{
                model.bipedHead.showModel,
                model.bipedHeadwear.showModel,
                model.bipedBody.showModel,
                model.bipedLeftArm.showModel,
                model.bipedRightArm.showModel,
                model.bipedLeftLeg.showModel,
                model.bipedRightLeg.showModel
        };
    }

    private void restoreVisibility(ModelBiped model) {
        if (model == null)
            return;
        boolean[] original = visibilitySnapshots.remove(model);
        if (original == null)
            return;

        setVisible(model.bipedHead, original[0]);
        setVisible(model.bipedHeadwear, original[1]);
        setVisible(model.bipedBody, original[2]);
        setVisible(model.bipedLeftArm, original[3]);
        setVisible(model.bipedRightArm, original[4]);
        setVisible(model.bipedLeftLeg, original[5]);
        setVisible(model.bipedRightLeg, original[6]);
    }

    private static void setVisible(ModelRenderer part, boolean visible) {
        if (part != null)
            part.showModel = visible;
    }
}
