package org.figuramc.figura.legacy1710.avatar;

import org.junit.Test;

import static org.junit.Assert.*;

public class LegacyBlockbenchParserTest {
    private static final String MODEL =
            "{"
            + "\"meta\":{\"format_version\":\"4.9\",\"model_format\":\"free\"},"
            + "\"resolution\":{\"width\":64,\"height\":64},"
            + "\"textures\":[{"
            + "\"name\":\"body.png\","
            + "\"source\":\"data:image/png;base64,aGVsbG8=\","
            + "\"width\":64,\"height\":64,\"uv_width\":64,\"uv_height\":64"
            + "}],"
            + "\"elements\":[{"
            + "\"name\":\"Body\",\"uuid\":\"body-id\",\"type\":\"cube\","
            + "\"from\":[-4,0,-2],\"to\":[4,12,2],\"origin\":[0,6,0],"
            + "\"faces\":{\"north\":{\"uv\":[0,0,16,16],\"texture\":0}}"
            + "},{"
            + "\"name\":\"Triangle\",\"uuid\":\"mesh-id\",\"type\":\"mesh\","
            + "\"origin\":[1,2,3],"
            + "\"vertices\":{\"a\":[0,0,0],\"b\":[1,0,0],\"c\":[0,1,0]},"
            + "\"faces\":{\"face\":{"
            + "\"texture\":0,\"vertices\":[\"a\",\"b\",\"c\"],"
            + "\"uv\":{\"a\":[0,0],\"b\":[1,0],\"c\":[0,1]}"
            + "}}"
            + "}],"
            + "\"outliner\":[{"
            + "\"name\":\"BodyGroup\",\"uuid\":\"group-id\","
            + "\"origin\":[0,6,0],\"children\":[\"body-id\",\"mesh-id\"]"
            + "}],"
            + "\"animations\":[{\"name\":\"idle\",\"loop\":\"loop\",\"length\":1.5,\"animators\":{}}]"
            + "}";

    @Test
    public void parsesCubeMeshTexturesOutlinerAndAnimation() {
        LegacyAvatarModel model = LegacyBlockbenchParser.parse(MODEL, "humanoid");

        assertEquals("humanoid", model.getName());
        assertEquals(64, model.getTextureWidth());
        assertEquals(64, model.getTextureHeight());
        assertEquals(1, model.getTextures().size());
        assertEquals(1, model.getTextureIds().size());

        LegacyAvatarModel.TextureSet texture = model.getTextures().get("humanoid.body");
        assertNotNull(texture);
        assertNotNull(texture.getDiffuse());
        assertArrayEquals("hello".getBytes(), texture.getDiffuse().getPng());
        assertEquals(1f, texture.getDiffuse().getUvScaleX(), 0.0001f);

        LegacyAvatarModel.Element cube = model.getElements().get("body-id");
        assertNotNull(cube);
        assertEquals(LegacyAvatarModel.ElementType.CUBE, cube.getType());
        assertEquals(1, cube.getCubeFaces().size());
        assertEquals("humanoid.body", cube.getCubeFaces().get("north").getTextureName());

        LegacyAvatarModel.Element mesh = model.getElements().get("mesh-id");
        assertNotNull(mesh);
        assertEquals(LegacyAvatarModel.ElementType.MESH, mesh.getType());
        assertEquals(3, mesh.getVertices().size());
        assertEquals(1, mesh.getMeshFaces().size());
        assertArrayEquals(new float[]{1f, 2f, 3f}, mesh.getVertices().get("a"), 0.0001f);

        assertEquals(1, model.getOutliner().size());
        LegacyAvatarModel.Node group = model.getOutliner().get(0);
        assertTrue(group.isGroup());
        assertEquals("BodyGroup", group.getGroup().getName());
        assertEquals(2, group.getChildren().size());
        assertFalse(group.getChildren().get(0).isGroup());

        assertEquals(1, model.getAnimations().size());
        assertEquals("idle", model.getAnimations().get(0).getName());
        assertEquals("loop", model.getAnimations().get(0).getLoop());
        assertEquals(1.5f, model.getAnimations().get(0).getLength(), 0.0001f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOldBlockbenchFormat() {
        LegacyBlockbenchParser.parse(
                "{\"meta\":{\"format_version\":\"3.0\",\"model_format\":\"free\"}}",
                "old");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnsupportedModelFormat() {
        LegacyBlockbenchParser.parse(
                "{\"meta\":{\"format_version\":\"4.0\",\"model_format\":\"modded_entity\"}}",
                "unsupported");
    }
}
