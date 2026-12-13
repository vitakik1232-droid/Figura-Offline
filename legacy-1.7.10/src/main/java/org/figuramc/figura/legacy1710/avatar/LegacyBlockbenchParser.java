package org.figuramc.figura.legacy1710.avatar;

import com.google.gson.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses Blockbench Generic Model JSON into the legacy model representation.
 * No Minecraft NBT or renderer classes are used here.
 */
public final class LegacyBlockbenchParser {
    private static final String[] CUBE_FACES = {
            "north", "south", "west", "east", "up", "down"
    };

    private LegacyBlockbenchParser() {
    }

    public static LegacyAvatarModel parseFile(Path avatarRoot, Path modelFile) throws IOException {
        Path root = avatarRoot.toRealPath();
        Path source = modelFile.toRealPath();
        if (!source.startsWith(root))
            throw new IOException("Model file is outside the avatar folder: " + modelFile);
        String json = new String(Files.readAllBytes(source), StandardCharsets.UTF_8);
        String fileName = source.getFileName().toString();
        String modelName = fileName.toLowerCase(Locale.ROOT).endsWith(".bbmodel")
                ? fileName.substring(0, fileName.length() - 8) : fileName;
        return parse(json, modelName, root, source);
    }

    public static LegacyAvatarModel parse(String json, String modelName) {
        return parse(json, modelName, null, null);
    }

    private static LegacyAvatarModel parse(String json, String modelName, Path avatarRoot, Path sourceFile) {
        JsonElement parsed = new JsonParser().parse(json);
        if (parsed == null || !parsed.isJsonObject())
            throw new IllegalArgumentException("Blockbench model must be a JSON object");

        JsonObject root = parsed.getAsJsonObject();
        JsonObject meta = object(root, "meta");
        String format = string(meta, "model_format", "free");
        if (!"free".equalsIgnoreCase(format) && !format.toLowerCase(Locale.ROOT).contains("figura"))
            throw new IllegalArgumentException("Unsupported Blockbench model format: " + format);

        String formatVersion = string(meta, "format_version", "0");
        int major = parseMajorVersion(formatVersion);
        if (major < 4)
            throw new IllegalArgumentException("Blockbench model format " + formatVersion + " is too old; version 4.0 or newer is required");

        JsonObject resolution = object(root, "resolution");
        int textureWidth = positiveInt(resolution, "width", 16);
        int textureHeight = positiveInt(resolution, "height", 16);

        Map<String, LegacyAvatarModel.TextureSet> textures = new LinkedHashMap<String, LegacyAvatarModel.TextureSet>();
        Map<Integer, LegacyAvatarModel.TextureSet> textureIds = new LinkedHashMap<Integer, LegacyAvatarModel.TextureSet>();
        parseTextures(root, modelName, avatarRoot, sourceFile, textureWidth, textureHeight, textures, textureIds);

        Map<String, LegacyAvatarModel.Element> elements = parseElements(root, textureIds);
        List<LegacyAvatarModel.Node> outliner = parseOutliner(array(root, "outliner"), elements);
        List<LegacyAvatarModel.Animation> animations = parseAnimations(array(root, "animations"));

        return new LegacyAvatarModel(modelName, textureWidth, textureHeight,
                textures, textureIds, elements, outliner, animations);
    }

    private static void parseTextures(JsonObject root, String modelName, Path avatarRoot, Path sourceFile,
                                      int modelWidth, int modelHeight,
                                      Map<String, LegacyAvatarModel.TextureSet> textures,
                                      Map<Integer, LegacyAvatarModel.TextureSet> textureIds) {
        JsonArray values = array(root, "textures");
        for (int i = 0; i < values.size(); i++) {
            if (!values.get(i).isJsonObject())
                continue;
            JsonObject texture = values.get(i).getAsJsonObject();
            String originalName = string(texture, "name", "texture_" + i + ".png");
            String name = stripPng(originalName);
            String channel = "d";
            if (name.endsWith("_e") || name.endsWith("_n") || name.endsWith("_s")) {
                channel = name.substring(name.length() - 1);
                name = name.substring(0, name.length() - 2);
            }

            byte[] png = readTextureBytes(texture, avatarRoot, sourceFile);
            int[] dimensions = imageDimensions(png);
            int width = positiveInt(texture, "width", dimensions[0]);
            int height = positiveInt(texture, "height", dimensions[1]);
            float uvWidth = positiveFloat(texture, "uv_width", modelWidth);
            float uvHeight = positiveFloat(texture, "uv_height", modelHeight);
            if (texture.has("width") && texture.has("uv_width")) {
                // Blockbench stores the texture image size and the UV editor resolution separately.
            } else {
                uvWidth = modelWidth;
                uvHeight = modelHeight;
            }

            String textureName = modelName + "." + name;
            LegacyAvatarModel.TextureSet set = textures.get(textureName);
            if (set == null) {
                set = new LegacyAvatarModel.TextureSet(textureName);
                textures.put(textureName, set);
            }

            if (getChannel(set, channel) != null)
                throw new IllegalArgumentException("Duplicate " + channel + " texture for " + textureName);

            String relativePath = string(texture, "relative_path", textureName + ".png");
            LegacyAvatarModel.TextureSource source = new LegacyAvatarModel.TextureSource(
                    relativePath, png, width, height,
                    width / safeDivisor(uvWidth), height / safeDivisor(uvHeight));
            set.set(channel, source);
            textureIds.put(i, set);
        }
    }

    private static LegacyAvatarModel.TextureSource getChannel(LegacyAvatarModel.TextureSet set, String channel) {
        if ("d".equals(channel)) return set.getDiffuse();
        if ("e".equals(channel)) return set.getEmissive();
        if ("n".equals(channel)) return set.getNormal();
        if ("s".equals(channel)) return set.getSpecular();
        return null;
    }

    private static byte[] readTextureBytes(JsonObject texture, Path avatarRoot, Path sourceFile) {
        String relative = string(texture, "relative_path", "");
        if (!relative.isEmpty() && sourceFile != null && avatarRoot != null) {
            try {
                Path candidate = sourceFile.getParent().resolve(relative).normalize();
                Path real = candidate.toRealPath();
                if (real.startsWith(avatarRoot) && Files.isRegularFile(real)) {
                    long size = Files.size(real);
                    if (size > 32L * 1024L * 1024L)
                        throw new IllegalArgumentException("Texture exceeds 32 MiB: " + relative);
                    return Files.readAllBytes(real);
                }
            } catch (IOException ignored) {
                // Embedded texture data is the standard Blockbench fallback.
            }
        }

        String source = string(texture, "source", "");
        int comma = source.indexOf(',');
        if (comma >= 0)
            source = source.substring(comma + 1);
        if (source.isEmpty())
            throw new IllegalArgumentException("Texture has neither a readable relative_path nor embedded source");
        try {
            byte[] bytes = Base64.getDecoder().decode(source);
            if (bytes.length > 32 * 1024 * 1024)
                throw new IllegalArgumentException("Embedded texture exceeds 32 MiB");
            return bytes;
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid embedded texture data", ex);
        }
    }

    private static int[] imageDimensions(byte[] png) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
            if (image != null)
                return new int[]{image.getWidth(), image.getHeight()};
        } catch (IOException ignored) {
        }
        return new int[]{16, 16};
    }

    private static Map<String, LegacyAvatarModel.Element> parseElements(
            JsonObject root, Map<Integer, LegacyAvatarModel.TextureSet> textureIds) {
        Map<String, LegacyAvatarModel.Element> result = new LinkedHashMap<String, LegacyAvatarModel.Element>();
        JsonArray values = array(root, "elements");

        for (int i = 0; i < values.size(); i++) {
            if (!values.get(i).isJsonObject())
                continue;
            JsonObject json = values.get(i).getAsJsonObject();
            if (json.has("export") && !bool(json, "export", true))
                continue;

            String type = string(json, "type", "cube").toLowerCase(Locale.ROOT);
            LegacyAvatarModel.ElementType elementType;
            if ("cube".equals(type)) elementType = LegacyAvatarModel.ElementType.CUBE;
            else if ("mesh".equals(type)) elementType = LegacyAvatarModel.ElementType.MESH;
            else continue;

            String id = string(json, "uuid", "element-" + i);
            String name = string(json, "name", id);
            float[] from = vector(json, "from", 3);
            float[] to = vector(json, "to", 3);
            float[] pivot = vector(json, "origin", 3);
            float[] rotation = vector(json, "rotation", 3);
            float inflate = number(json, "inflate", 0f);
            boolean visible = bool(json, "visibility", true);

            Map<String, LegacyAvatarModel.CubeFace> cubeFaces = new LinkedHashMap<String, LegacyAvatarModel.CubeFace>();
            Map<String, float[]> vertices = new LinkedHashMap<String, float[]>();
            List<LegacyAvatarModel.MeshFace> meshFaces = new ArrayList<LegacyAvatarModel.MeshFace>();

            if (elementType == LegacyAvatarModel.ElementType.CUBE)
                parseCubeFaces(object(json, "faces"), textureIds, cubeFaces);
            else
                parseMesh(object(json, "vertices"), object(json, "faces"), pivot, textureIds, vertices, meshFaces);

            LegacyAvatarModel.Element element = new LegacyAvatarModel.Element(
                    id, name, elementType, from, to, pivot, rotation, inflate, visible,
                    cubeFaces, vertices, meshFaces);
            result.put(id, element);
        }
        return result;
    }

    private static void parseCubeFaces(JsonObject faces,
                                       Map<Integer, LegacyAvatarModel.TextureSet> textureIds,
                                       Map<String, LegacyAvatarModel.CubeFace> result) {
        for (String direction : CUBE_FACES) {
            if (!faces.has(direction) || !faces.get(direction).isJsonObject())
                continue;
            JsonObject face = faces.getAsJsonObject(direction);
            Integer texture = integerOrNull(face.get("texture"));
            if (texture == null || !textureIds.containsKey(texture))
                continue;
            float[] uv = vector(face, "uv", 4);
            result.put(direction, new LegacyAvatarModel.CubeFace(
                    direction, textureIds.get(texture).getName(), uv, number(face, "rotation", 0f)));
        }
    }

    private static void parseMesh(JsonObject verticesJson, JsonObject facesJson, float[] pivot,
                                  Map<Integer, LegacyAvatarModel.TextureSet> textureIds,
                                  Map<String, float[]> vertices,
                                  List<LegacyAvatarModel.MeshFace> meshFaces) {
        for (Map.Entry<String, JsonElement> entry : verticesJson.entrySet()) {
            if (!entry.getValue().isJsonArray())
                continue;
            float[] point = vector(entry.getValue().getAsJsonArray(), 3);
            point[0] += pivot[0];
            point[1] += pivot[1];
            point[2] += pivot[2];
            vertices.put(entry.getKey(), point);
        }

        for (Map.Entry<String, JsonElement> entry : facesJson.entrySet()) {
            if (!entry.getValue().isJsonObject())
                continue;
            JsonObject face = entry.getValue().getAsJsonObject();
            Integer texture = integerOrNull(face.get("texture"));
            if (texture == null || !textureIds.containsKey(texture))
                continue;
            JsonArray indices = array(face, "vertices");
            JsonObject uvJson = object(face, "uv");
            if (indices.size() < 3 || indices.size() > 4)
                continue;

            List<String> faceVertices = new ArrayList<String>();
            Map<String, float[]> uv = new LinkedHashMap<String, float[]>();
            boolean valid = true;
            for (int i = 0; i < indices.size(); i++) {
                String vertex = indices.get(i).getAsString();
                if (!vertices.containsKey(vertex) || !uvJson.has(vertex) || !uvJson.get(vertex).isJsonArray()) {
                    valid = false;
                    break;
                }
                faceVertices.add(vertex);
                uv.put(vertex, vector(uvJson.getAsJsonArray(vertex), 2));
            }
            if (!valid)
                continue;

            meshFaces.add(new LegacyAvatarModel.MeshFace(
                    textureIds.get(texture).getName(), faceVertices, uv));
        }
    }

    private static List<LegacyAvatarModel.Node> parseOutliner(
            JsonArray outliner, Map<String, LegacyAvatarModel.Element> elements) {
        if (outliner == null)
            return Collections.emptyList();
        List<LegacyAvatarModel.Node> result = new ArrayList<LegacyAvatarModel.Node>();
        for (int i = 0; i < outliner.size(); i++) {
            LegacyAvatarModel.Node node = parseNode(outliner.get(i), elements);
            if (node != null)
                result.add(node);
        }
        return result;
    }

    private static LegacyAvatarModel.Node parseNode(
            JsonElement value, Map<String, LegacyAvatarModel.Element> elements) {
        if (value == null || value.isJsonNull())
            return null;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            LegacyAvatarModel.Element element = elements.get(value.getAsString());
            return element == null ? null : LegacyAvatarModel.Node.element(element);
        }
        if (!value.isJsonObject())
            return null;

        JsonObject json = value.getAsJsonObject();
        if (json.has("export") && !bool(json, "export", true))
            return null;
        String id = string(json, "uuid", "");
        LegacyAvatarModel.Group group = new LegacyAvatarModel.Group(
                id, string(json, "name", "group"),
                vector(json, "origin", 3), vector(json, "rotation", 3),
                bool(json, "visibility", true));
        List<LegacyAvatarModel.Node> children = new ArrayList<LegacyAvatarModel.Node>();
        JsonArray childValues = array(json, "children");
        for (int i = 0; i < childValues.size(); i++) {
            LegacyAvatarModel.Node child = parseNode(childValues.get(i), elements);
            if (child != null)
                children.add(child);
        }
        return LegacyAvatarModel.Node.group(group, children);
    }

    private static List<LegacyAvatarModel.Animation> parseAnimations(JsonArray values) {
        if (values == null)
            return Collections.emptyList();
        List<LegacyAvatarModel.Animation> result = new ArrayList<LegacyAvatarModel.Animation>();
        for (int i = 0; i < values.size(); i++) {
            if (!values.get(i).isJsonObject())
                continue;
            JsonObject animation = values.get(i).getAsJsonObject();
            result.add(new LegacyAvatarModel.Animation(
                    string(animation, "name", "animation_" + i),
                    string(animation, "loop", "once"),
                    bool(animation, "override", false),
                    number(animation, "length", 0f),
                    animation));
        }
        return result;
    }

    private static JsonObject object(JsonObject parent, String key) {
        if (parent == null || !parent.has(key) || !parent.get(key).isJsonObject())
            return new JsonObject();
        return parent.getAsJsonObject(key);
    }

    private static JsonArray array(JsonObject parent, String key) {
        if (parent == null || !parent.has(key) || !parent.get(key).isJsonArray())
            return new JsonArray();
        return parent.getAsJsonArray(key);
    }

    private static String string(JsonObject parent, String key, String fallback) {
        if (parent == null || !parent.has(key) || parent.get(key).isJsonNull())
            return fallback;
        try { return parent.get(key).getAsString(); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static boolean bool(JsonObject parent, String key, boolean fallback) {
        if (parent == null || !parent.has(key) || parent.get(key).isJsonNull())
            return fallback;
        try { return parent.get(key).getAsBoolean(); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static float number(JsonObject parent, String key, float fallback) {
        if (parent == null || !parent.has(key) || parent.get(key).isJsonNull())
            return fallback;
        try { return parent.get(key).getAsFloat(); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static int positiveInt(JsonObject parent, String key, int fallback) {
        if (parent == null || !parent.has(key) || parent.get(key).isJsonNull())
            return fallback;
        try {
            int value = parent.get(key).getAsInt();
            return value > 0 ? value : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static float positiveFloat(JsonObject parent, String key, float fallback) {
        if (parent == null || !parent.has(key) || parent.get(key).isJsonNull())
            return fallback;
        try {
            float value = parent.get(key).getAsFloat();
            return value > 0f ? value : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static Integer integerOrNull(JsonElement value) {
        if (value == null || value.isJsonNull())
            return null;
        try { return value.getAsInt(); }
        catch (RuntimeException ignored) { return null; }
    }

    private static float[] vector(JsonObject parent, String key, int size) {
        if (parent == null || !parent.has(key) || !parent.get(key).isJsonArray())
            return zeros(size);
        return vector(parent.getAsJsonArray(key), size);
    }

    private static float[] vector(JsonArray values, int size) {
        float[] result = zeros(size);
        if (values == null)
            return result;
        for (int i = 0; i < Math.min(size, values.size()); i++) {
            try { result[i] = values.get(i).getAsFloat(); }
            catch (RuntimeException ignored) { result[i] = 0f; }
        }
        return result;
    }

    private static float[] zeros(int size) {
        return new float[size];
    }

    private static float safeDivisor(float value) {
        return value == 0f ? 1f : value;
    }

    private static String stripPng(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") ? name.substring(0, name.length() - 4) : name;
    }

    private static int parseMajorVersion(String version) {
        try {
            int dot = version.indexOf('.');
            return Integer.parseInt(dot < 0 ? version : version.substring(0, dot));
        } catch (RuntimeException ignored) {
            return 0;
        }
    }
}
