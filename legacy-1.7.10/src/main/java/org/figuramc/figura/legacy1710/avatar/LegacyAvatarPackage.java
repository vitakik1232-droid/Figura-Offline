package org.figuramc.figura.legacy1710.avatar;

import com.google.gson.JsonObject;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parsed local avatar folder. Scripts and audio remain raw assets until their
 * Lua and sound adapters are attached to the 1.7.10 client.
 */
public final class LegacyAvatarPackage {
    private final Path sourceDirectory;
    private final JsonObject metadata;
    private final List<LegacyAvatarModel> models;
    private final Map<String, String> scripts;
    private final Map<String, byte[]> sounds;

    LegacyAvatarPackage(Path sourceDirectory, JsonObject metadata,
                        List<LegacyAvatarModel> models,
                        Map<String, String> scripts,
                        Map<String, byte[]> sounds) {
        this.sourceDirectory = sourceDirectory;
        this.metadata = new com.google.gson.JsonParser().parse(metadata.toString()).getAsJsonObject();
        this.models = Collections.unmodifiableList(new ArrayList<LegacyAvatarModel>(models));
        this.scripts = Collections.unmodifiableMap(new LinkedHashMap<String, String>(scripts));
        Map<String, byte[]> soundCopy = new LinkedHashMap<String, byte[]>();
        for (Map.Entry<String, byte[]> entry : sounds.entrySet())
            soundCopy.put(entry.getKey(), entry.getValue().clone());
        this.sounds = Collections.unmodifiableMap(soundCopy);
    }

    public Path getSourceDirectory() { return sourceDirectory; }
    public JsonObject getMetadata() { return new com.google.gson.JsonParser().parse(metadata.toString()).getAsJsonObject(); }
    public List<LegacyAvatarModel> getModels() { return models; }
    public Map<String, String> getScripts() { return scripts; }
    public Map<String, byte[]> getSounds() {
        Map<String, byte[]> result = new LinkedHashMap<String, byte[]>();
        for (Map.Entry<String, byte[]> entry : sounds.entrySet())
            result.put(entry.getKey(), entry.getValue().clone());
        return Collections.unmodifiableMap(result);
    }
}
