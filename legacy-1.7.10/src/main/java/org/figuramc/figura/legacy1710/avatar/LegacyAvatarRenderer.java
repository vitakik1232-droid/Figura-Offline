package org.figuramc.figura.legacy1710.avatar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Initial Forge 1.7.10 renderer for Blockbench cube and mesh geometry.
 * It draws the loaded local avatar over the local player model.
 */
public final class LegacyAvatarRenderer {
    private static final Map<LegacyAvatarModel.TextureSource, ResourceLocation> TEXTURES =
            new IdentityHashMap<LegacyAvatarModel.TextureSource, ResourceLocation>();
    private static int textureSequence;
    private static final Map<LegacyAvatarModel, LegacyAnimationController> ANIMATIONS =
            new IdentityHashMap<LegacyAvatarModel, LegacyAnimationController>();

    private LegacyAvatarRenderer() {
    }

    public static void render(LegacyAvatarPackage avatar, LegacyLuaRuntime runtime) {
        render(avatar, runtime, null);
    }

    public static void render(LegacyAvatarPackage avatar, LegacyLuaRuntime runtime, ModelBiped playerModel) {
        if (avatar == null)
            return;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColor4f(1f, 1f, 1f, 1f);

            // Figura's Blockbench space is 16 units per block, Y-up, and centered
            // on the feet. Convert it to the vanilla player model coordinate space.
            GL11.glScalef(1f / 16f, 1f / 16f, 1f / 16f);
            GL11.glRotatef(180f, 0f, 0f, 1f);
            GL11.glTranslatef(0f, 24f, 0f);

            for (LegacyAvatarModel model : avatar.getModels()) {
                LegacyAnimationController controller = getAnimationController(model);
                for (LegacyAvatarModel.Node node : model.getOutliner())
                    renderNode(model, node, controller, runtime, playerModel);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    public static synchronized void clear() {
        TextureManager manager = Minecraft.getMinecraft().getTextureManager();
        for (ResourceLocation location : TEXTURES.values()) {
            try {
                manager.deleteTexture(location);
            } catch (Throwable ignored) {
            }
        }
        TEXTURES.clear();
        ANIMATIONS.clear();
    }

    private static synchronized LegacyAnimationController getAnimationController(LegacyAvatarModel model) {
        LegacyAnimationController controller = ANIMATIONS.get(model);
        if (controller == null) {
            controller = new LegacyAnimationController(model);
            ANIMATIONS.put(model, controller);
        }
        return controller;
    }

    private static void renderNode(LegacyAvatarModel model, LegacyAvatarModel.Node node,
                                   LegacyAnimationController controller, LegacyLuaRuntime runtime,
                                   ModelBiped playerModel) {
        if (node == null)
            return;

        GL11.glPushMatrix();
        try {
            if (node.isGroup()) {
                LegacyAvatarModel.Group group = node.getGroup();
                if (group == null || !group.isVisible()
                        || runtime != null && !runtime.isModelPartVisible(group.getId()))
                    return;
                LegacyVanillaPart vanillaPart = LegacyVanillaPart.fromGroupName(group.getName());
                if (playerModel != null && vanillaPart != null)
                    vanillaPart.apply(playerModel);
                LegacyAnimationController.Transform transform =
                        animatedTransform(model, group.getId(), controller, runtime);
                applyTransform(group.getOrigin(), group.getRotation(), transform);
                for (LegacyAvatarModel.Node child : node.getChildren())
                    renderNode(model, child, controller, runtime, playerModel);
            } else {
                LegacyAvatarModel.Element element = node.getElement();
                if (element == null || !element.isVisible()
                        || runtime != null && !runtime.isModelPartVisible(element.getId()))
                    return;
                LegacyAnimationController.Transform transform =
                        animatedTransform(model, element.getId(), controller, runtime);
                applyTransform(element.getPivot(), element.getRotation(), transform);
                if (element.getType() == LegacyAvatarModel.ElementType.CUBE)
                    renderCube(model, element);
                else
                    renderMesh(model, element);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void applyTransform(float[] pivot, float[] rotation,
                                       LegacyAnimationController.Transform transform) {
        float[] position = transform.getPosition();
        float[] animatedRotation = transform.getRotation();
        float[] scale = transform.getScale();

        GL11.glTranslatef(pivot[0], pivot[1], pivot[2]);
        GL11.glRotatef(rotation[2] + animatedRotation[2], 0f, 0f, 1f);
        GL11.glRotatef(rotation[1] + animatedRotation[1], 0f, 1f, 0f);
        GL11.glRotatef(rotation[0] + animatedRotation[0], 1f, 0f, 0f);
        GL11.glScalef(scale[0], scale[1], scale[2]);
        GL11.glTranslatef(-pivot[0] + position[0], -pivot[1] + position[1], -pivot[2] + position[2]);
    }

    private static LegacyAnimationController.Transform animatedTransform(
            LegacyAvatarModel model, String targetId,
            LegacyAnimationController controller, LegacyLuaRuntime runtime) {
        LegacyAnimationController.Transform result = LegacyAnimationController.Transform.identity();
        if (runtime == null)
            return result;

        for (LegacyAvatarModel.Animation animation : model.getAnimations()) {
            String key = runtime.resolveAnimationKey(model.getName(), animation.getName());
            if (!runtime.isAnimationPlaying(key))
                continue;
            LegacyAnimationController.Transform sampled =
                    controller.sample(animation.getName(), targetId, runtime.getAnimationTime(key));
            result = result.combine(sampled);
        }

        result = result.combine(LegacyAnimationController.Transform.of(
                runtime.getModelPartPosition(targetId),
                runtime.getModelPartRotation(targetId),
                runtime.getModelPartScale(targetId)
        ));
        return result;
    }

    private static void renderCube(LegacyAvatarModel model, LegacyAvatarModel.Element element) {
        float[] from = element.getFrom();
        float[] to = element.getTo();
        float inflate = element.getInflate();

        float x0 = Math.min(from[0], to[0]) - inflate;
        float y0 = Math.min(from[1], to[1]) - inflate;
        float z0 = Math.min(from[2], to[2]) - inflate;
        float x1 = Math.max(from[0], to[0]) + inflate;
        float y1 = Math.max(from[1], to[1]) + inflate;
        float z1 = Math.max(from[2], to[2]) + inflate;

        for (LegacyAvatarModel.CubeFace face : element.getCubeFaces().values()) {
            LegacyAvatarModel.TextureSource diffuse = getDiffuse(model, face.getTextureName());
            LegacyAvatarModel.TextureSource emissive = getEmissive(model, face.getTextureName());
            if (diffuse == null && emissive == null)
                continue;
            float[] uv = face.getUv();
            float[][] vertices = cubeFaceVertices(face.getDirection(), x0, y0, z0, x1, y1, z1);
            if (vertices == null)
                continue;
            float[][] faceUvs = rotateUvs(uv, face.getRotation());
            if (diffuse != null)
                drawTexturedQuad(diffuse, vertices, faceUvs);
            if (emissive != null)
                drawEmissiveQuad(emissive, vertices, faceUvs);
        }
    }

    private static float[][] cubeFaceVertices(String face,
                                               float x0, float y0, float z0,
                                               float x1, float y1, float z1) {
        if ("north".equals(face)) return quad(
                x0,y0,z0, x1,y0,z0, x1,y1,z0, x0,y1,z0);
        if ("south".equals(face)) return quad(
                x1,y0,z1, x0,y0,z1, x0,y1,z1, x1,y1,z1);
        if ("west".equals(face)) return quad(
                x0,y0,z1, x0,y0,z0, x0,y1,z0, x0,y1,z1);
        if ("east".equals(face)) return quad(
                x1,y0,z0, x1,y0,z1, x1,y1,z1, x1,y1,z0);
        if ("up".equals(face)) return quad(
                x0,y1,z0, x1,y1,z0, x1,y1,z1, x0,y1,z1);
        if ("down".equals(face)) return quad(
                x0,y0,z1, x1,y0,z1, x1,y0,z0, x0,y0,z0);
        return null;
    }

    private static float[][] quad(float... values) {
        float[][] result = new float[4][3];
        for (int i = 0; i < 4; i++) {
            result[i][0] = values[i * 3];
            result[i][1] = values[i * 3 + 1];
            result[i][2] = values[i * 3 + 2];
        }
        return result;
    }

    private static float[][] rotateUvs(float[] uv, float rotation) {
        float u0 = uv[0];
        float v0 = uv[1];
        float u1 = uv[2];
        float v1 = uv[3];
        float[][] corners = new float[][]{
                {u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}
        };
        int turns = Math.round(rotation / 90f);
        turns = ((turns % 4) + 4) % 4;
        float[][] result = new float[4][2];
        for (int i = 0; i < 4; i++)
            result[i] = corners[(i + turns) % 4];
        return result;
    }

    private static void drawTexturedQuad(LegacyAvatarModel.TextureSource texture,
                                         float[][] vertices, float[][] uv) {
        ResourceLocation location = getTexture(texture);
        if (location == null)
            return;

        Minecraft.getMinecraft().getTextureManager().bindTexture(location);
        float[] normal = normal(vertices[0], vertices[1], vertices[2]);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setNormal(normal[0], normal[1], normal[2]);
        for (int i = 0; i < 4; i++) {
            float[] tex = toNormalizedUv(texture, uv[i][0], uv[i][1]);
            tessellator.addVertexWithUV(
                    vertices[i][0], vertices[i][1], vertices[i][2], tex[0], tex[1]);
        }
        tessellator.draw();
    }

    private static void renderMesh(LegacyAvatarModel model, LegacyAvatarModel.Element element) {
        Map<String, float[]> vertices = element.getVertices();
        for (LegacyAvatarModel.MeshFace face : element.getMeshFaces()) {
            LegacyAvatarModel.TextureSource diffuse = getDiffuse(model, face.getTextureName());
            LegacyAvatarModel.TextureSource emissive = getEmissive(model, face.getTextureName());
            if (diffuse == null && emissive == null)
                continue;

            List<String> names = face.getVertices();
            Map<String, float[]> faceUvs = face.getUv();
            float[][] positions = new float[names.size()][3];
            float[][] uvValues = new float[names.size()][2];
            boolean valid = true;
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                float[] position = vertices.get(name);
                float[] uv = faceUvs.get(name);
                if (position == null || uv == null || position.length < 3 || uv.length < 2) {
                    valid = false;
                    break;
                }
                positions[i] = position;
                uvValues[i] = uv;
            }
            if (!valid)
                continue;

            if (diffuse != null)
                drawTexturedMesh(diffuse, positions, uvValues, names.size());
            if (emissive != null)
                drawEmissiveMesh(emissive, positions, uvValues, names.size());
        }
    }

    private static void drawTexturedMesh(LegacyAvatarModel.TextureSource texture,
                                         float[][] positions, float[][] uvValues, int vertexCount) {
        ResourceLocation location = getTexture(texture);
        if (location == null)
            return;
        Minecraft.getMinecraft().getTextureManager().bindTexture(location);

        float[] normal = normal(positions[0], positions[1], positions[2]);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawing(vertexCount == 3 ? GL11.GL_TRIANGLES : GL11.GL_QUADS);
        tessellator.setNormal(normal[0], normal[1], normal[2]);
        for (int i = 0; i < vertexCount; i++) {
            float[] tex = toNormalizedUv(texture, uvValues[i][0], uvValues[i][1]);
            tessellator.addVertexWithUV(
                    positions[i][0], positions[i][1], positions[i][2], tex[0], tex[1]);
        }
        tessellator.draw();
    }

    private static void drawEmissiveQuad(LegacyAvatarModel.TextureSource texture,
                                         float[][] vertices, float[][] uv) {
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_LIGHTING);
        try {
            drawTexturedQuad(texture, vertices, uv);
        } finally {
            if (lighting)
                GL11.glEnable(GL11.GL_LIGHTING);
        }
    }

    private static void drawEmissiveMesh(LegacyAvatarModel.TextureSource texture,
                                         float[][] positions, float[][] uvValues, int vertexCount) {
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_LIGHTING);
        try {
            drawTexturedMesh(texture, positions, uvValues, vertexCount);
        } finally {
            if (lighting)
                GL11.glEnable(GL11.GL_LIGHTING);
        }
    }

    private static float[] normal(float[] a, float[] b, float[] c) {
        float abx = b[0] - a[0];
        float aby = b[1] - a[1];
        float abz = b[2] - a[2];
        float acx = c[0] - a[0];
        float acy = c[1] - a[1];
        float acz = c[2] - a[2];
        float nx = aby * acz - abz * acy;
        float ny = abz * acx - abx * acz;
        float nz = abx * acy - aby * acx;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 0.000001f)
            return new float[]{0f, 1f, 0f};
        return new float[]{nx / length, ny / length, nz / length};
    }

    private static float[] toNormalizedUv(LegacyAvatarModel.TextureSource texture, float u, float v) {
        float width = Math.max(1, texture.getWidth());
        float height = Math.max(1, texture.getHeight());
        return new float[]{
                u * texture.getUvScaleX() / width,
                v * texture.getUvScaleY() / height
        };
    }

    private static LegacyAvatarModel.TextureSource getDiffuse(
            LegacyAvatarModel model, String textureName) {
        LegacyAvatarModel.TextureSet set = model.getTextures().get(textureName);
        return set == null ? null : set.getDiffuse();
    }

    private static LegacyAvatarModel.TextureSource getEmissive(
            LegacyAvatarModel model, String textureName) {
        LegacyAvatarModel.TextureSet set = model.getTextures().get(textureName);
        return set == null ? null : set.getEmissive();
    }

    private static synchronized ResourceLocation getTexture(LegacyAvatarModel.TextureSource source) {
        ResourceLocation cached = TEXTURES.get(source);
        if (cached != null)
            return cached;
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(source.getPng()));
            if (image == null)
                return null;
            DynamicTexture dynamicTexture = new DynamicTexture(image);
            ResourceLocation location = Minecraft.getMinecraft().getTextureManager()
                    .getDynamicTextureLocation("figura_legacy_" + (++textureSequence), dynamicTexture);
            TEXTURES.put(source, location);
            return location;
        } catch (Exception error) {
            return null;
        }
    }
}
