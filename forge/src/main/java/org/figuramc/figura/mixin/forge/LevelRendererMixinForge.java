package org.figuramc.figura.mixin.forge;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The Forge-only first-person hook targets the older LevelRenderer pipeline.
 * Keep the loader shim compatible while the shared Figura renderer remains
 * active; a version-specific first-person hook can be restored separately.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixinForge {
}
