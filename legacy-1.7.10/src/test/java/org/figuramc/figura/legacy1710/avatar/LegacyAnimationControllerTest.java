package org.figuramc.figura.legacy1710.avatar;

import org.junit.Test;

import static org.junit.Assert.*;

public class LegacyAnimationControllerTest {
    @Test
    public void samplesLinearPositionAndScaleKeyframes() {
        String modelJson =
                "{"
                + "\"meta\":{\"format_version\":\"4.0\",\"model_format\":\"free\"},"
                + "\"elements\":[{\"uuid\":\"body\",\"name\":\"Body\",\"from\":[0,0,0],\"to\":[1,1,1],"
                + "\"faces\":{}}],"
                + "\"outliner\":[\"body\"],"
                + "\"animations\":[{"
                + "\"name\":\"move\",\"loop\":\"loop\",\"length\":1,"
                + "\"animators\":{"
                + "\"body\":{\"keyframes\":["
                + "{\"channel\":\"position\",\"time\":0,\"interpolation\":\"linear\",\"data_points\":[{\"x\":\"0\",\"y\":\"0\",\"z\":\"0\"}]},"
                + "{\"channel\":\"position\",\"time\":1,\"interpolation\":\"linear\",\"data_points\":[{\"x\":\"10\",\"y\":\"2\",\"z\":\"-4\"}]},"
                + "{\"channel\":\"scale\",\"time\":0,\"interpolation\":\"linear\",\"data_points\":[{\"x\":\"1\",\"y\":\"1\",\"z\":\"1\"}]},"
                + "{\"channel\":\"scale\",\"time\":1,\"interpolation\":\"linear\",\"data_points\":[{\"x\":\"2\",\"y\":\"3\",\"z\":\"4\"}]}"
                + "]}"
                + "}}]}";

        LegacyAvatarModel model = LegacyBlockbenchParser.parse(modelJson, "test");
        LegacyAnimationController controller = new LegacyAnimationController(model);
        LegacyAnimationController.Transform value = controller.sample("move", "body", 0.5f);

        assertArrayEquals(new float[]{5f, 1f, -2f}, value.getPosition(), 0.0001f);
        assertArrayEquals(new float[]{1.5f, 2f, 2.5f}, value.getScale(), 0.0001f);
        assertArrayEquals(new float[]{0f, 0f, 0f}, value.getRotation(), 0.0001f);
    }

    @Test
    public void supportsStepKeyframes() {
        String modelJson =
                "{"
                + "\"meta\":{\"format_version\":\"4.0\",\"model_format\":\"free\"},"
                + "\"elements\":[{\"uuid\":\"body\",\"name\":\"Body\",\"from\":[0,0,0],\"to\":[1,1,1],"
                + "\"faces\":{}}],"
                + "\"outliner\":[\"body\"],"
                + "\"animations\":[{"
                + "\"name\":\"blink\",\"length\":1,"
                + "\"animators\":{\"body\":{\"keyframes\":["
                + "{\"channel\":\"position\",\"time\":0,\"interpolation\":\"step\",\"data_points\":[{\"x\":\"1\",\"y\":\"2\",\"z\":\"3\"}]},"
                + "{\"channel\":\"position\",\"time\":1,\"interpolation\":\"linear\",\"data_points\":[{\"x\":\"9\",\"y\":\"9\",\"z\":\"9\"}]}"
                + "]}}}]}";

        LegacyAvatarModel model = LegacyBlockbenchParser.parse(modelJson, "test");
        LegacyAnimationController.Transform value =
                new LegacyAnimationController(model).sample("blink", "body", 0.75f);

        assertArrayEquals(new float[]{1f, 2f, 3f}, value.getPosition(), 0.0001f);
    }
}
