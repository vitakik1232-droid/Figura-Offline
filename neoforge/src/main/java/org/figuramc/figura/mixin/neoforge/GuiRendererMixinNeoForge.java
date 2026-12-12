package org.figuramc.figura.mixin.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.figuramc.figura.ducks.GuiEntityRenderStateExtension;
import org.figuramc.figura.gui.FiguraGuiEntityRenderer;
import org.figuramc.figura.model.rendering.EntityRenderMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(GuiRenderer.class)
public class GuiRendererMixinNeoForge {
    @Shadow @Final
    private GuiRenderState renderState;

    @Shadow @Final
    private FeatureRenderDispatcher featureRenderDispatcher;

    @Unique
    private FiguraGuiEntityRenderer figura$paperDollRenderer;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void figura$initializePaperDollRenderer(GuiRenderState renderState, FeatureRenderDispatcher featureRenderDispatcher, List pictureInPictureRenderers, CallbackInfo ci) {
        figura$paperDollRenderer = new FiguraGuiEntityRenderer(Minecraft.getInstance().getEntityRenderDispatcher());
    }

    @Inject(method = "preparePictureInPictureState", at = @At("HEAD"), cancellable = true)
    private <T extends PictureInPictureRenderState> void figura$renderPaperDoll(T state, int index, boolean bl, CallbackInfoReturnable<Boolean> cir) {
        if (state instanceof GuiEntityRenderStateExtension extension && extension.getRenderMode() == EntityRenderMode.PAPERDOLL) {
            figura$paperDollRenderer.prepare((GuiEntityRenderState) state, this.renderState, featureRenderDispatcher, index);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "close", at = @At(value = "INVOKE", target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V", ordinal = 0, shift = At.Shift.AFTER))
    private void figura$close(CallbackInfo ci) {
        figura$paperDollRenderer.close();
    }
}
