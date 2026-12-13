package org.figuramc.figura.legacy1710.avatar;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class LegacyAvatarFolderLoaderTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void loadsAvatarMetadataModelsScriptsAndSounds() throws Exception {
        File root = folder.newFolder("avatar");
        Files.write(new File(root, "avatar.json").toPath(),
                "{\"name\":\"Test Avatar\"}".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "main.lua").toPath(),
                "function tick() end".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "sfx.ogg").toPath(),
                new byte[]{1, 2, 3, 4});

        String model = "{"
                + "\"meta\":{\"format_version\":\"4.0\",\"model_format\":\"free\"},"
                + "\"resolution\":{\"width\":16,\"height\":16},"
                + "\"textures\":[],\"elements\":[],\"outliner\":[],\"animations\":[]"
                + "}";
        Files.write(new File(root, "model.bbmodel").toPath(), model.getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        assertEquals("Test Avatar", avatar.getMetadata().get("name").getAsString());
        assertEquals(1, avatar.getModels().size());
        assertEquals(1, avatar.getScripts().size());
        assertEquals("function tick() end", avatar.getScripts().get("main"));
        assertArrayEquals(new byte[]{1, 2, 3, 4}, avatar.getSounds().get("sfx"));
    }
}
