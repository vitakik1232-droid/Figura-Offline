package org.figuramc.figura.model.rendering.texture;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.figuramc.figura.utils.FiguraIdentifier;

import java.util.function.BiFunction;
import java.util.function.Function;

public enum FiguraRenderTypes {
    NONE(null),

    CUTOUT(RenderTypes::entityCutout),
    CUTOUT_CULL(RenderTypes::entityCutoutCull),
    CUTOUT_EMISSIVE_SOLID(resourceLocation -> FiguraRenderType.CUTOUT_EMISSIVE_SOLID.apply(resourceLocation, true)),

    TRANSLUCENT(RenderTypes::entityTranslucent),
    TRANSLUCENT_CULL(RenderTypes::entityTranslucentCull),

    EMISSIVE(RenderTypes::eyes),
    EMISSIVE_SOLID(resourceLocation -> RenderTypes.beaconBeam(resourceLocation, false)),
    EYES(RenderTypes::eyes),

    END_PORTAL(t -> RenderTypes.endPortal(), false),
    END_GATEWAY(t -> RenderTypes.endGateway(), false),
    TEXTURED_PORTAL(FiguraRenderType.TEXTURED_PORTAL),

    GLINT(t -> RenderTypes.patternedShieldGlint(), false, false),
    GLINT2(t -> RenderTypes.trimmedArmorGlint(), false, false),
    TEXTURED_GLINT(FiguraRenderType.TEXTURED_GLINT, true, false),

    LINES(t -> RenderTypes.lines(), false),
    LINES_STRIP(t -> RenderTypes.lines(), false),
    SOLID(RenderTypes::entitySolid),

    BLURRY(FiguraRenderType.BLURRY);

    private final Function<Identifier, RenderType> func;
    private final boolean texture, offset;

    FiguraRenderTypes(Function<Identifier, RenderType> func) {
        this(func, true);
    }

    FiguraRenderTypes(Function<Identifier, RenderType> func, boolean texture) {
        this(func, texture, true);
    }

    FiguraRenderTypes(Function<Identifier, RenderType> func, boolean texture, boolean offset) {
        this.func = func;
        this.texture = texture;
        this.offset = offset;
    }

    public boolean isOffset() {
        return offset;
    }

    public RenderType get(Identifier id) {
        if (!texture)
            return func.apply(id);

        return id == null || func == null ? null : func.apply(id);
    }

    private static class FiguraRenderType {
        private static final BiFunction<Identifier, Boolean, RenderType> CUTOUT_EMISSIVE_SOLID = Util.memoize(
                (texture, affectsOutline) -> RenderTypes.entityTranslucentEmissive(texture)
        );

        public static final Function<Identifier, RenderType> TEXTURED_PORTAL = Util.memoize(
                texture -> RenderTypes.endGateway()
        );

        public static final Function<Identifier, RenderType> BLURRY = Util.memoize(
                RenderTypes::entityTranslucent
        );

        public static final Function<Identifier, RenderType> TEXTURED_GLINT = Util.memoize(
                texture -> RenderTypes.patternedShieldGlint()
        );
    }

    public static class FiguraRenderPipelines {
        public static final RenderPipeline FIGURA_SOLID = buildFiguraSolid();

        private static RenderPipeline buildFiguraSolid() {
            RenderPipeline base = RenderPipelines.entity(new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.SOLID, null));

            RenderPipeline.Builder builder = RenderPipeline.builder()
                    .withLocation(FiguraIdentifier.of("pipeline/solid"))
                    .withPolygonMode(base.getPolygonMode())
                    .withCull(base.isCull())
                    .withPushConstantSize(base.pushConstantSize())
                    .withPrimitiveTopology(base.getPrimitiveTopology());

            if (base.getDepthStencilState() != null)
                builder.withDepthStencilState(base.getDepthStencilState());

            for (var shader : base.getShaders().entrySet()) {
                if (shader.getKey().equals(ShaderType.FRAGMENT))
                    builder = builder.withFragmentShader(shader.getValue());

                if (shader.getKey().equals(ShaderType.VERTEX))
                    builder = builder.withVertexShader(shader.getValue());
            }

            var j = 0;

            for (var color : base.getColorTargetStates()) {
                builder = builder.withColorTargetState(j, color);
                j++;
            }

            for (var define : base.getShaderDefines().values().entrySet()) {
                builder = builder.withShaderDefine(define.getKey(), Integer.parseInt(define.getValue()));
            }

            for (var layoutGroup : base.getBindGroupLayouts()) {
                builder = builder.withBindGroupLayout(layoutGroup);
            }

            var bindings = base.getVertexFormatBindings();

            for (int i = 0; i < bindings.size(); i++) {
                var vertexFormat = bindings.get(i);

                if (vertexFormat != null)
                    builder.withVertexBinding(i, vertexFormat);
            }

            return builder.build();
        }
    }
}