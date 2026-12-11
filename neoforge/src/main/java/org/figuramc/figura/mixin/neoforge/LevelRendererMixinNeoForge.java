package org.figuramc.figura.mixin.neoforge;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The old NeoForge-only first-person hooks targeted the pre-1.21.11
 * FogParameters/addMainPass pipeline. Vanilla 1.21.11 moved this path to
 * renderLevel/LevelRenderState; core Figura world rendering is handled by
 * the shared LevelRendererMixin. Keep this platform shim empty until the
 * first-person render path is ported to the new frame graph.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixinNeoForge {
}
