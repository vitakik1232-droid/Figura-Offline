package org.figuramc.figura.mixin.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.render.state.pip.GuiEntityRenderState;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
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
public abstract class GuiRendererMixinNeoForge {

    @Shadow
    @Final
    private GuiRenderState renderState;

    @Unique
    private FiguraGuiEntityRenderer figura$paperDollRenderer;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void figura$initializePaperDollRenderer(
            GuiRenderState guiRenderState,
            MultiBufferSource.BufferSource bufferSource,
            SubmitNodeCollector submitNodeCollector,
            FeatureRenderDispatcher featureRenderDispatcher,
            List<?> pictureInPictureRendererFactories,
            CallbackInfo ci
    ) {
        figura$paperDollRenderer = new FiguraGuiEntityRenderer(
                bufferSource,
                Minecraft.getInstance().getEntityRenderDispatcher()
        );
    }

    @Inject(method = "preparePictureInPictureState", at = @At("HEAD"), cancellable = true)
    private <T extends PictureInPictureRenderState> void figura$renderPaperDoll(
            T state,
            int guiScale,
            boolean firstPass,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (state instanceof GuiEntityRenderStateExtension extension
                && extension.getRenderMode() == EntityRenderMode.PAPERDOLL) {
            figura$paperDollRenderer.prepare((GuiEntityRenderState) state, renderState, guiScale);
            // Mark the state as prepared so NeoForge does not process it again in pass two.
            cir.setReturnValue(true);
        }
    }

    @Inject(
            method = "close",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER
            )
    )
    private void figura$closePaperDollRenderer(CallbackInfo ci) {
        figura$paperDollRenderer.close();
    }
}
