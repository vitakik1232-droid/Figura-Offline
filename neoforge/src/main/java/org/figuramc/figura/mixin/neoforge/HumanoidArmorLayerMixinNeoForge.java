package org.figuramc.figura.mixin.neoforge;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.21.11 changed armor rendering from MultiBufferSource to SubmitNodeCollector.
 * The legacy loader-specific armor hook is intentionally disabled here;
 * common Figura rendering remains active while this hook is ported.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixinNeoForge {
}
