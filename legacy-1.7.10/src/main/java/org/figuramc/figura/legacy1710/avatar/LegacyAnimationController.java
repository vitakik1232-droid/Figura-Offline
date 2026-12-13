package org.figuramc.figura.legacy1710.avatar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight Blockbench animation sampler for the initial legacy renderer.
 * Numeric position/rotation/scale keyframes are supported; Lua expressions in
 * keyframe values and global-space rotation are left for a later API pass.
 */
public final class LegacyAnimationController {
    private final Map<String, Map<String, PartTrack>> clips =
            new LinkedHashMap<String, Map<String, PartTrack>>();

    public LegacyAnimationController(LegacyAvatarModel model) {
        for (LegacyAvatarModel.Animation animation : model.getAnimations())
            parseAnimation(animation);
    }

    private void parseAnimation(LegacyAvatarModel.Animation animation) {
        JsonObject source = animation.getSource();
        if (!source.has("animators") || !source.get("animators").isJsonObject())
            return;

        JsonObject animators = source.getAsJsonObject("animators");
        Map<String, PartTrack> partTracks = new LinkedHashMap<String, PartTrack>();

        for (Map.Entry<String, JsonElement> animatorEntry : animators.entrySet()) {
            String targetId = animatorEntry.getKey();
            if ("effects".equalsIgnoreCase(targetId) || !animatorEntry.getValue().isJsonObject())
                continue;

            JsonObject animator = animatorEntry.getValue().getAsJsonObject();
            if (!animator.has("keyframes") || !animator.get("keyframes").isJsonArray())
                continue;

            PartTrack partTrack = new PartTrack();
            JsonArray keyframes = animator.getAsJsonArray("keyframes");
            for (int i = 0; i < keyframes.size(); i++) {
                if (!keyframes.get(i).isJsonObject())
                    continue;

                JsonObject keyframe = keyframes.get(i).getAsJsonObject();
                String channel = string(keyframe, "channel", "");
                if (!"position".equals(channel) && !"rotation".equals(channel) && !"scale".equals(channel))
                    continue;

                float time = number(keyframe, "time", 0f);
                JsonArray dataPoints = array(keyframe, "data_points");
                if (dataPoints.size() == 0 || !dataPoints.get(0).isJsonObject())
                    continue;

                float fallback = "scale".equals(channel) ? 1f : 0f;
                float[] pre = vector(dataPoints.get(0).getAsJsonObject(), fallback);
                float[] end = pre.clone();
                if (dataPoints.size() > 1 && dataPoints.get(1).isJsonObject())
                    end = vector(dataPoints.get(1).getAsJsonObject(), fallback);

                partTrack.add(channel, new Keyframe(
                        time,
                        string(keyframe, "interpolation", "linear"),
                        pre,
                        end,
                        vector(keyframe, "bezier_left_value", 0f),
                        vector(keyframe, "bezier_right_value", 0f),
                        vector(keyframe, "bezier_left_time", -0.1f),
                        vector(keyframe, "bezier_right_time", 0.1f)
                ));
            }

            if (!partTrack.isEmpty())
                partTracks.put(targetId, partTrack);
        }

        if (!partTracks.isEmpty())
            clips.put(animation.getName(), partTracks);
    }

    public Transform sample(String animationName, String targetId, float time) {
        Map<String, PartTrack> animation = clips.get(animationName);
        if (animation == null)
            return Transform.identity();
        PartTrack track = animation.get(targetId);
        return track == null ? Transform.identity() : track.sample(time);
    }

    private static String string(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
            return fallback;
        try { return object.get(key).getAsString(); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static float number(JsonObject object, String key, float fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
            return fallback;
        try { return object.get(key).getAsFloat(); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static JsonArray array(JsonObject object, String key) {
        if (object == null || !object.has(key) || !object.get(key).isJsonArray())
            return new JsonArray();
        return object.getAsJsonArray(key);
    }

    private static float[] vector(JsonObject object, float fallback) {
        return new float[]{
                axis(object, "x", fallback),
                axis(object, "y", fallback),
                axis(object, "z", fallback)
        };
    }

    private static float[] vector(JsonObject object, String key, float fallback) {
        if (object == null || !object.has(key) || !object.get(key).isJsonArray())
            return new float[]{fallback, fallback, fallback};
        JsonArray array = object.getAsJsonArray(key);
        return new float[]{
                array.size() > 0 ? numeric(array.get(0), fallback) : fallback,
                array.size() > 1 ? numeric(array.get(1), fallback) : fallback,
                array.size() > 2 ? numeric(array.get(2), fallback) : fallback
        };
    }

    private static float axis(JsonObject object, String key, float fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
            return fallback;
        return numeric(object.get(key), fallback);
    }

    private static float numeric(JsonElement element, float fallback) {
        try {
            if (element.isJsonPrimitive())
                return Float.parseFloat(element.getAsString());
        } catch (RuntimeException ignored) {
        }
        // Blockbench supports Lua expressions here; numeric literals are the safe first pass.
        return fallback;
    }

    private static final class PartTrack {
        private final Map<String, List<Keyframe>> channels = new LinkedHashMap<String, List<Keyframe>>();

        private void add(String channel, Keyframe keyframe) {
            List<Keyframe> frames = channels.get(channel);
            if (frames == null) {
                frames = new ArrayList<Keyframe>();
                channels.put(channel, frames);
            }
            frames.add(keyframe);
            Collections.sort(frames, new Comparator<Keyframe>() {
                @Override
                public int compare(Keyframe left, Keyframe right) {
                    return Float.compare(left.time, right.time);
                }
            });
        }

        private boolean isEmpty() {
            return channels.isEmpty();
        }

        private Transform sample(float time) {
            float[] position = sampleChannel("position", time, 0f);
            float[] rotation = sampleChannel("rotation", time, 0f);
            float[] scale = sampleChannel("scale", time, 1f);
            return new Transform(position, rotation, scale);
        }

        private float[] sampleChannel(String name, float time, float fallback) {
            List<Keyframe> frames = channels.get(name);
            if (frames == null || frames.isEmpty())
                return new float[]{fallback, fallback, fallback};
            if (frames.size() == 1 || time <= frames.get(0).time)
                return frames.get(0).pre.clone();

            Keyframe last = frames.get(frames.size() - 1);
            if (time >= last.time)
                return last.end.clone();

            for (int i = 0; i < frames.size() - 1; i++) {
                Keyframe current = frames.get(i);
                Keyframe next = frames.get(i + 1);
                if (time < current.time || time > next.time)
                    continue;

                float duration = next.time - current.time;
                float delta = duration <= 0f ? 1f : clamp((time - current.time) / duration, 0f, 1f);
                String interpolation = "bezier".equalsIgnoreCase(next.interpolation)
                        ? "bezier" : current.interpolation;

                if ("step".equalsIgnoreCase(interpolation))
                    return current.end.clone();

                if ("catmullrom".equalsIgnoreCase(interpolation)) {
                    Keyframe previous = i > 0 ? frames.get(i - 1) : current;
                    Keyframe afterNext = i + 2 < frames.size() ? frames.get(i + 2) : next;
                    return catmullRom(previous.end, current.end, next.pre, afterNext.pre, delta);
                }

                if ("bezier".equalsIgnoreCase(interpolation))
                    return bezier(current, next, delta);

                return lerp(current.end, next.pre, delta);
            }
            return last.end.clone();
        }
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{
                a[0] + (b[0] - a[0]) * t,
                a[1] + (b[1] - a[1]) * t,
                a[2] + (b[2] - a[2]) * t
        };
    }

    private static float[] catmullRom(float[] p0, float[] p1, float[] p2, float[] p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        float[] result = new float[3];
        for (int i = 0; i < 3; i++) {
            result[i] = 0.5f * (
                    (2f * p1[i])
                    + (-p0[i] + p2[i]) * t
                    + (2f * p0[i] - 5f * p1[i] + 4f * p2[i] - p3[i]) * t2
                    + (-p0[i] + 3f * p1[i] - 3f * p2[i] + p3[i]) * t3
            );
        }
        return result;
    }

    private static float[] bezier(Keyframe previous, Keyframe next, float delta) {
        float[] result = new float[3];
        for (int axis = 0; axis < 3; axis++) {
            float p0 = previous.end[axis];
            float p1 = p0 + previous.bezierRight[axis];
            float p3 = next.pre[axis];
            float p2 = p3 + next.bezierLeft[axis];
            float time1 = previous.bezierRightTime[axis];
            float time2 = next.bezierLeftTime[axis];
            float t = findBezierT(delta, time1, time2);
            result[axis] = cubicBezier(t, p0, p1, p2, p3);
        }
        return result;
    }

    private static float findBezierT(float value, float firstControl, float secondControl) {
        float low = 0f;
        float high = 1f;
        float t = value;
        for (int i = 0; i < 16; i++) {
            float estimate = cubicBezier(t, 0f, firstControl, secondControl, 1f);
            if (estimate < value)
                low = t;
            else
                high = t;
            t = (low + high) * 0.5f;
        }
        return t;
    }

    private static float cubicBezier(float t, float p0, float p1, float p2, float p3) {
        float inverse = 1f - t;
        return inverse * inverse * inverse * p0
                + 3f * inverse * inverse * t * p1
                + 3f * inverse * t * t * p2
                + t * t * t * p3;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class Keyframe {
        private final float time;
        private final String interpolation;
        private final float[] pre;
        private final float[] end;
        private final float[] bezierLeft;
        private final float[] bezierRight;
        private final float[] bezierLeftTime;
        private final float[] bezierRightTime;

        private Keyframe(float time, String interpolation, float[] pre, float[] end,
                         float[] bezierLeft, float[] bezierRight,
                         float[] bezierLeftTime, float[] bezierRightTime) {
            this.time = time;
            this.interpolation = interpolation;
            this.pre = pre;
            this.end = end;
            this.bezierLeft = bezierLeft;
            this.bezierRight = bezierRight;
            this.bezierLeftTime = bezierLeftTime;
            this.bezierRightTime = bezierRightTime;
        }
    }

    public static final class Transform {
        private final float[] position;
        private final float[] rotation;
        private final float[] scale;

        private Transform(float[] position, float[] rotation, float[] scale) {
            this.position = position.clone();
            this.rotation = rotation.clone();
            this.scale = scale.clone();
        }

        public static Transform of(float[] position, float[] rotation, float[] scale) {
            return new Transform(position, rotation, scale);
        }

        public static Transform identity() {
            return new Transform(
                    new float[]{0f, 0f, 0f},
                    new float[]{0f, 0f, 0f},
                    new float[]{1f, 1f, 1f});
        }

        public float[] getPosition() { return position.clone(); }
        public float[] getRotation() { return rotation.clone(); }
        public float[] getScale() { return scale.clone(); }

        public Transform combine(Transform other) {
            if (other == null)
                return this;
            float[] pos = new float[3];
            float[] rot = new float[3];
            float[] scl = new float[3];
            for (int i = 0; i < 3; i++) {
                pos[i] = position[i] + other.position[i];
                rot[i] = rotation[i] + other.rotation[i];
                scl[i] = scale[i] * other.scale[i];
            }
            return new Transform(pos, rot, scl);
        }
    }
}
