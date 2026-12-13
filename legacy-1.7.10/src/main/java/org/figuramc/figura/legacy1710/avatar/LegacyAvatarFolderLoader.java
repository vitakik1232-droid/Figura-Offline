package org.figuramc.figura.legacy1710.avatar;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Loads a Figura-style avatar directory: avatar.json, Blockbench models,
 * Lua scripts, and OGG assets. It does not execute Lua or contact a backend.
 */
public final class LegacyAvatarFolderLoader {
    private static final long MAX_ASSET_BYTES = 64L * 1024L * 1024L;

    private LegacyAvatarFolderLoader() {
    }

    public static LegacyAvatarPackage load(Path directory) throws IOException {
        final Path root = directory.toRealPath();
        if (!Files.isDirectory(root))
            throw new IOException("Avatar source is not a directory: " + directory);

        List<Path> files = new ArrayList<Path>();
        try (Stream<Path> stream = Files.walk(root)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> isVisible(root.relativize(path)))
                    .forEach(files::add);
        }
        files.sort(Comparator.comparing(path -> root.relativize(path).toString().toLowerCase(Locale.ROOT)));

        JsonObject metadata = readMetadata(root, root.resolve("avatar.json"));
        List<LegacyAvatarModel> models = new ArrayList<LegacyAvatarModel>();
        Map<String, String> scripts = new LinkedHashMap<String, String>();
        Map<String, byte[]> sounds = new LinkedHashMap<String, byte[]>();

        for (Path file : files) {
            Path real = file.toRealPath();
            if (!real.startsWith(root))
                throw new IOException("Avatar asset escapes its source directory: " + file);
            String name = file.getFileName().toString();
            String lower = name.toLowerCase(Locale.ROOT);

            if (lower.endsWith(".bbmodel")) {
                models.add(LegacyBlockbenchParser.parseFile(root, real));
            } else if (lower.endsWith(".lua")) {
                String key = assetKey(root, file, 4);
                scripts.put(key, readText(real));
            } else if (lower.endsWith(".ogg")) {
                String key = assetKey(root, file, 4);
                sounds.put(key, readBytes(real));
            }
        }

        return new LegacyAvatarPackage(root, metadata, models, scripts, sounds);
    }

    private static JsonObject readMetadata(Path root, Path file) throws IOException {
        if (!Files.exists(file))
            return new JsonObject();
        Path real = file.toRealPath();
        if (!real.startsWith(root))
            throw new IOException("avatar.json is outside the avatar folder");
        String json = readText(real);
        JsonElement parsed = new JsonParser().parse(json);
        if (parsed == null || !parsed.isJsonObject())
            throw new IOException("avatar.json must contain a JSON object: " + file);
        return parsed.getAsJsonObject();
    }

    private static String readText(Path path) throws IOException {
        long size = Files.size(path);
        if (size > MAX_ASSET_BYTES)
            throw new IOException("Avatar asset exceeds 64 MiB: " + path);
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(Path path) throws IOException {
        long size = Files.size(path);
        if (size > MAX_ASSET_BYTES)
            throw new IOException("Avatar asset exceeds 64 MiB: " + path);
        return Files.readAllBytes(path);
    }

    private static String assetKey(Path root, Path file, int suffixLength) {
        String relative = root.relativize(file).toString();
        relative = relative.substring(0, relative.length() - suffixLength);
        return relative.replace('\\', '.').replace('/', '.');
    }

    private static boolean isVisible(Path relative) {
        for (Path part : relative) {
            String name = part.toString();
            if (name.startsWith("."))
                return false;
        }
        return true;
    }
}
