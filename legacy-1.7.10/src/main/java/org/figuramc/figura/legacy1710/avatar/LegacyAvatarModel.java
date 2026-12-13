package org.figuramc.figura.legacy1710.avatar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minecraft-independent representation of a Blockbench model.
 *
 * The modern Figura model parser writes this data into modern Minecraft NBT.
 * The legacy port keeps a neutral representation first, so the renderer can be
 * implemented against 1.7.10 without coupling file parsing to either NBT API.
 */
public final class LegacyAvatarModel {
    private final String name;
    private final int textureWidth;
    private final int textureHeight;
    private final Map<String, TextureSet> textures;
    private final Map<Integer, TextureSet> textureIds;
    private final Map<String, Element> elements;
    private final List<Node> outliner;
    private final List<Animation> animations;

    LegacyAvatarModel(String name, int textureWidth, int textureHeight,
                      Map<String, TextureSet> textures,
                      Map<Integer, TextureSet> textureIds,
                      Map<String, Element> elements,
                      List<Node> outliner,
                      List<Animation> animations) {
        this.name = name;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        this.textures = Collections.unmodifiableMap(new LinkedHashMap<String, TextureSet>(textures));
        this.textureIds = Collections.unmodifiableMap(new LinkedHashMap<Integer, TextureSet>(textureIds));
        this.elements = Collections.unmodifiableMap(new LinkedHashMap<String, Element>(elements));
        this.outliner = Collections.unmodifiableList(new ArrayList<Node>(outliner));
        this.animations = Collections.unmodifiableList(new ArrayList<Animation>(animations));
    }

    public String getName() { return name; }
    public int getTextureWidth() { return textureWidth; }
    public int getTextureHeight() { return textureHeight; }
    public Map<String, TextureSet> getTextures() { return textures; }
    public Map<Integer, TextureSet> getTextureIds() { return textureIds; }
    public Map<String, Element> getElements() { return elements; }
    public List<Node> getOutliner() { return outliner; }
    public List<Animation> getAnimations() { return animations; }

    public enum ElementType { CUBE, MESH }

    public static final class TextureSet {
        private final String name;
        private TextureSource diffuse;
        private TextureSource emissive;
        private TextureSource normal;
        private TextureSource specular;

        TextureSet(String name) { this.name = name; }

        public String getName() { return name; }
        public TextureSource getDiffuse() { return diffuse; }
        public TextureSource getEmissive() { return emissive; }
        public TextureSource getNormal() { return normal; }
        public TextureSource getSpecular() { return specular; }

        void set(String channel, TextureSource source) {
            if ("d".equals(channel)) diffuse = source;
            else if ("e".equals(channel)) emissive = source;
            else if ("n".equals(channel)) normal = source;
            else if ("s".equals(channel)) specular = source;
        }
    }

    public static final class TextureSource {
        private final String path;
        private final byte[] png;
        private final int width;
        private final int height;
        private final float uvScaleX;
        private final float uvScaleY;

        TextureSource(String path, byte[] png, int width, int height, float uvScaleX, float uvScaleY) {
            this.path = path;
            this.png = png.clone();
            this.width = width;
            this.height = height;
            this.uvScaleX = uvScaleX;
            this.uvScaleY = uvScaleY;
        }

        public String getPath() { return path; }
        public byte[] getPng() { return png.clone(); }
        public int getWidth() { return width; }
        public int getHeight() { return height; }
        public float getUvScaleX() { return uvScaleX; }
        public float getUvScaleY() { return uvScaleY; }
    }

    public static final class Element {
        private final String id;
        private final String name;
        private final ElementType type;
        private final float[] from;
        private final float[] to;
        private final float[] pivot;
        private final float[] rotation;
        private final float inflate;
        private final boolean visible;
        private final Map<String, CubeFace> cubeFaces;
        private final Map<String, float[]> vertices;
        private final List<MeshFace> meshFaces;

        Element(String id, String name, ElementType type, float[] from, float[] to,
                float[] pivot, float[] rotation, float inflate, boolean visible,
                Map<String, CubeFace> cubeFaces, Map<String, float[]> vertices,
                List<MeshFace> meshFaces) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.from = copy(from);
            this.to = copy(to);
            this.pivot = copy(pivot);
            this.rotation = copy(rotation);
            this.inflate = inflate;
            this.visible = visible;
            this.cubeFaces = Collections.unmodifiableMap(new LinkedHashMap<String, CubeFace>(cubeFaces));
            Map<String, float[]> vertexCopy = new LinkedHashMap<String, float[]>();
            for (Map.Entry<String, float[]> entry : vertices.entrySet())
                vertexCopy.put(entry.getKey(), copy(entry.getValue()));
            this.vertices = Collections.unmodifiableMap(vertexCopy);
            this.meshFaces = Collections.unmodifiableList(new ArrayList<MeshFace>(meshFaces));
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public ElementType getType() { return type; }
        public float[] getFrom() { return copy(from); }
        public float[] getTo() { return copy(to); }
        public float[] getPivot() { return copy(pivot); }
        public float[] getRotation() { return copy(rotation); }
        public float getInflate() { return inflate; }
        public boolean isVisible() { return visible; }
        public Map<String, CubeFace> getCubeFaces() { return cubeFaces; }
        public Map<String, float[]> getVertices() {
            Map<String, float[]> result = new LinkedHashMap<String, float[]>();
            for (Map.Entry<String, float[]> entry : vertices.entrySet())
                result.put(entry.getKey(), copy(entry.getValue()));
            return Collections.unmodifiableMap(result);
        }
        public List<MeshFace> getMeshFaces() { return meshFaces; }
    }

    public static final class CubeFace {
        private final String direction;
        private final String textureName;
        private final float[] uv;
        private final float rotation;

        CubeFace(String direction, String textureName, float[] uv, float rotation) {
            this.direction = direction;
            this.textureName = textureName;
            this.uv = copy(uv);
            this.rotation = rotation;
        }

        public String getDirection() { return direction; }
        public String getTextureName() { return textureName; }
        public float[] getUv() { return copy(uv); }
        public float getRotation() { return rotation; }
    }

    public static final class MeshFace {
        private final String textureName;
        private final List<String> vertices;
        private final Map<String, float[]> uv;

        MeshFace(String textureName, List<String> vertices, Map<String, float[]> uv) {
            this.textureName = textureName;
            this.vertices = Collections.unmodifiableList(new ArrayList<String>(vertices));
            Map<String, float[]> uvCopy = new LinkedHashMap<String, float[]>();
            for (Map.Entry<String, float[]> entry : uv.entrySet())
                uvCopy.put(entry.getKey(), copy(entry.getValue()));
            this.uv = Collections.unmodifiableMap(uvCopy);
        }

        public String getTextureName() { return textureName; }
        public List<String> getVertices() { return vertices; }
        public Map<String, float[]> getUv() {
            Map<String, float[]> result = new LinkedHashMap<String, float[]>();
            for (Map.Entry<String, float[]> entry : uv.entrySet())
                result.put(entry.getKey(), copy(entry.getValue()));
            return Collections.unmodifiableMap(result);
        }
    }

    public static final class Group {
        private final String id;
        private final String name;
        private final float[] origin;
        private final float[] rotation;
        private final boolean visible;

        Group(String id, String name, float[] origin, float[] rotation, boolean visible) {
            this.id = id;
            this.name = name;
            this.origin = copy(origin);
            this.rotation = copy(rotation);
            this.visible = visible;
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public float[] getOrigin() { return copy(origin); }
        public float[] getRotation() { return copy(rotation); }
        public boolean isVisible() { return visible; }
    }

    public static final class Node {
        private final Group group;
        private final Element element;
        private final List<Node> children;

        private Node(Group group, Element element, List<Node> children) {
            this.group = group;
            this.element = element;
            this.children = Collections.unmodifiableList(new ArrayList<Node>(children));
        }

        static Node group(Group group, List<Node> children) {
            return new Node(group, null, children);
        }

        static Node element(Element element) {
            return new Node(null, element, Collections.<Node>emptyList());
        }

        public boolean isGroup() { return group != null; }
        public Group getGroup() { return group; }
        public Element getElement() { return element; }
        public List<Node> getChildren() { return children; }
    }

    public static final class Animation {
        private final String name;
        private final String loop;
        private final boolean override;
        private final float length;
        private final JsonObject source;

        Animation(String name, String loop, boolean override, float length, JsonObject source) {
            this.name = name;
            this.loop = loop;
            this.override = override;
            this.length = length;
            this.source = copyJson(source);
        }

        public String getName() { return name; }
        public String getLoop() { return loop; }
        public boolean isOverride() { return override; }
        public float getLength() { return length; }
        public JsonObject getSource() { return copyJson(source); }
    }

    private static JsonObject copyJson(JsonObject input) {
        return new JsonParser().parse(input.toString()).getAsJsonObject();
    }

    private static float[] copy(float[] input) {
        return input == null ? new float[]{0f, 0f, 0f} : input.clone();
    }
}
