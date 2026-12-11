package org.figuramc.figura.mixin.forge;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The Forge-specific armor hook still targets an API signature unavailable
 * in this Minecraft version. Shared Figura armor rendering remains active.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixinForge {
}
