package org.figuramc.figura.legacy1710.avatar;

import org.luaj.vm2.LuaValue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class LegacyLuaRuntimeTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void loadsModulesAndRunsFiguraStyleEvents() throws Exception {
        File root = folder.newFolder("lua-avatar");
        String main =
                "local module = require('module')\n"
                + "events.INIT:register(function() initialized = true end)\n"
                + "events.TICK:register(function() ticks = (ticks or 0) + module.value end)\n";
        String module = "return { value = 5 }\n";
        Files.write(new File(root, "main.lua").toPath(), main.getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "module.lua").toPath(), module.getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "avatar.json").toPath(),
                "{\"name\":\"Lua Test\"}".getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            assertTrue(runtime.getGlobal("initialized").checkboolean());
            runtime.tick();
            assertEquals(5, runtime.getGlobal("ticks").checkint());
            assertEquals("Lua Test", runtime.getGlobal("avatar").get("name").checkjstring());
            assertTrue(runtime.getGlobal("io").isnil());
            assertTrue(runtime.getGlobal("os").isnil());
            assertTrue(runtime.getGlobal("debug").isnil());
            assertTrue(runtime.getGlobal("loadfile").isnil());
        } finally {
            runtime.close();
        }
    }

    @Test
    public void rejectsCircularRequire() throws Exception {
        File root = folder.newFolder("circular-avatar");
        Files.write(new File(root, "a.lua").toPath(),
                "return require('b')".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "b.lua").toPath(),
                "return require('a')".getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertFalse(runtime.initialize());
            assertNotNull(runtime.getLastError());
            assertTrue(runtime.getLastError().contains("Circular require"));
        } finally {
            runtime.close();
        }
    }
    @Test
    public void luaCanModifyModelPartTransformsAndVisibility() throws Exception {
        File root = folder.newFolder("model-api-avatar");
        String model =
                "{"
                + "\"meta\":{\"format_version\":\"4.0\",\"model_format\":\"free\"},"
                + "\"elements\":[{"
                + "\"uuid\":\"body-id\",\"name\":\"Body\",\"type\":\"cube\","
                + "\"from\":[-1,0,-1],\"to\":[1,2,1],\"faces\":{}"
                + "}],"
                + "\"outliner\":[\"body-id\"],"
                + "\"animations\":[]"
                + "}";
        String script =
                "model.Body:setPos(2, 3, 4)\n"
                + "model.Body:setRot(10, 20, 30)\n"
                + "model.Body:setScale(2)\n"
                + "model.Body:setVisible(false)\n";
        Files.write(new File(root, "avatar.json").toPath(),
                "{}".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "model.bbmodel").toPath(),
                model.getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "main.lua").toPath(),
                script.getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            assertArrayEquals(new float[]{2f, 3f, 4f}, runtime.getModelPartPosition("body-id"), 0.0001f);
            LuaValue body = runtime.getGlobal("model").get("Body");
            LuaValue position = body.get("getPos").call();
            assertEquals(2f, position.get("x").checknumber().tofloat(), 0.0001f);
            assertEquals(3f, position.get("y").checknumber().tofloat(), 0.0001f);
            assertEquals(4f, position.get("z").checknumber().tofloat(), 0.0001f);
            assertArrayEquals(new float[]{10f, 20f, 30f}, runtime.getModelPartRotation("body-id"), 0.0001f);
            assertArrayEquals(new float[]{2f, 2f, 2f}, runtime.getModelPartScale("body-id"), 0.0001f);
            assertFalse(runtime.isModelPartVisible("body-id"));
        } finally {
            runtime.close();
        }
    }


    @Test
    public void luaCanToggleVanillaPlayerModelParts() throws Exception {
        File root = folder.newFolder("vanilla-model-api-avatar");
        String script =
                "vanilla_model.HEAD:setVisible(false)\n"
                + "vanilla_model.LEFT_ARM:setVisible(false)\n"
                + "vanilla_model.PLAYER.setVisible(false)\n"
                + "vanilla_model.HEAD:setVisible(true)\n";
        Files.write(new File(root, "avatar.json").toPath(),
                "{}".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "main.lua").toPath(),
                script.getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            assertEquals("HEAD", runtime.getGlobal("vanilla_model").get("HEAD").get("name").checkjstring());
            assertEquals("PLAYER", runtime.getGlobal("vanilla_model").get("PLAYER").get("name").checkjstring());
            assertTrue(runtime.isVanillaModelPartVisible("HEAD"));
            assertFalse(runtime.isVanillaModelPartVisible("BODY"));
            assertFalse(runtime.isVanillaModelPartVisible("LEFT_ARM"));
            assertFalse(runtime.isVanillaModelPartVisible("RIGHT_ARM"));
            assertFalse(runtime.isVanillaModelPartVisible("LEFT_LEG"));
            assertFalse(runtime.isVanillaModelPartVisible("RIGHT_LEG"));
            assertFalse(runtime.getGlobal("vanilla_model").get("PLAYER")
                    .get("getVisible").call().checkboolean());
        } finally {
            runtime.close();
        }
    }



    @Test
    public void exposesFiguraStyleLocalPlayerApi() throws Exception {
        File root = folder.newFolder("player-api-avatar");
        Files.write(new File(root, "avatar.json").toPath(),
                "{}".getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            LuaValue player = runtime.getGlobal("player");
            assertTrue(player.istable());
            assertTrue(player.get("getPos").isfunction());
            assertTrue(player.get("getRot").isfunction());
            assertTrue(player.get("getVelocity").isfunction());
            assertTrue(player.get("getLookDir").isfunction());
            assertTrue(player.get("getHealth").isfunction());
            assertTrue(player.get("getFood").isfunction());
            assertTrue(player.get("getHeldItem").isfunction());
            assertTrue(player.get("isSneaking").isfunction());
            assertTrue(player.get("isOnGround").isfunction());
        } finally {
            runtime.close();
        }
    }


    @Test
    public void exposesFiguraStyleKeybinds() throws Exception {
        File root = folder.newFolder("keybind-api-avatar");
        Files.write(new File(root, "avatar.json").toPath(),
                "{}".getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            LuaValue keybinds = runtime.getGlobal("keybinds");
            assertTrue(keybinds.istable());
            assertTrue(keybinds.get("newKeybind").isfunction());

            LuaValue binding = keybinds.get("newKeybind").invoke(
                    LuaValue.varargsOf(new LuaValue[]{
                            keybinds,
                            LuaValue.valueOf("Toggle Hat"),
                            LuaValue.valueOf("key.keyboard.h"),
                            LuaValue.TRUE
                    })).arg1();

            assertEquals("Toggle Hat", binding.get("getName").call().checkjstring());
            assertEquals("key.keyboard.h", binding.get("getKey").call().checkjstring());
            assertTrue(binding.get("isGuiEnabled").call().checkboolean());
            assertTrue(binding.get("isEnabled").call().checkboolean());
            binding.get("setEnabled").call(LuaValue.FALSE);
            assertFalse(binding.get("isEnabled").call().checkboolean());
            assertTrue(keybinds.get("getKeybinds").call().get("Toggle Hat").istable());
        } finally {
            runtime.close();
        }
    }


    @Test
    public void exposesFiguraStyleWorldReadApi() throws Exception {
        File root = folder.newFolder("world-api-avatar");
        Files.write(new File(root, "avatar.json").toPath(),
                "{}".getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            LuaValue world = runtime.getGlobal("world");
            assertTrue(world.istable());
            assertTrue(world.get("getTime").isfunction());
            assertTrue(world.get("getTimeOfDay").isfunction());
            assertTrue(world.get("getDayTime").isfunction());
            assertTrue(world.get("getRainGradient").isfunction());
            assertTrue(world.get("isRaining").isfunction());
            assertTrue(world.get("isThundering").isfunction());
            assertTrue(world.get("getDimension").isfunction());
            assertTrue(world.get("getSeed").isfunction());
            assertTrue(world.get("getSpawnPoint").isfunction());
            assertTrue(world.get("getBiome").isfunction());
            assertTrue(world.get("getEntities").isfunction());
            assertTrue(world.get("getPlayers").isfunction());
            assertTrue(world.get("getBlockState").isfunction());
            assertTrue(world.get("getBlock").isfunction());
            assertTrue(world.get("getBlocks").isfunction());
            assertTrue(world.get("isChunkLoaded").isfunction());
            assertTrue(world.get("getLightLevel").isfunction());
            assertTrue(world.get("getRedstonePower").isfunction());
            assertTrue(world.get("isOpenSky").isfunction());
        } finally {
            runtime.close();
        }
    }


    @Test
    public void supportsFiguraStyleActionWheelPagesActionsAndCallbacks() throws Exception {
        File root = folder.newFolder("action-wheel-avatar");
        String script =
                "clicks = 0\n"
                + "toggles = 0\n"
                + "wheel = action_wheel\n"
                + "page = wheel:newPage('main')\n"
                + "action = page:newAction(1)\n"
                + "action:setTitle('Toggle hat')\n"
                + "action:setOnLeftClick(function(tick, self) clicks = clicks + 1; return true end)\n"
                + "action:setOnRightClick(function(tick, self) rightClicks = (rightClicks or 0) + 1; return true end)\n"
                + "action:setOnToggle(function(tick, value, self) toggles = toggles + 1 end)\n"
                + "wheel:setPage(page)\n";
        Files.write(new File(root, "avatar.json").toPath(),
                "{}".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "main.lua").toPath(),
                script.getBytes(StandardCharsets.UTF_8));

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            LuaValue wheel = runtime.getGlobal("action_wheel");
            assertTrue(wheel.istable());
            assertEquals("main", wheel.get("getCurrentPage").call().get("getTitle").call().checkjstring());
            assertEquals("Toggle hat", wheel.get("getSelectedAction").call().isnil()
                    ? "Toggle hat" : wheel.get("getSelectedAction").call().get("getTitle").call().checkjstring());
            assertEquals("Toggle hat", runtime.getActionWheel().getSlotTitle(0));
            assertTrue(wheel.get("getCurrentPage").call().get("getAction").isfunction());
            LuaValue action = wheel.get("getCurrentPage").call().get("getAction").call(LuaValue.valueOf(1));
            assertTrue(action.get("setItem").isfunction());
            assertTrue(action.get("setHoverItem").isfunction());
            assertTrue(action.get("setToggleItem").isfunction());
            runtime.getActionWheel().setSelected(0);
            assertEquals(1, wheel.get("getSelected").call().checkint());
            assertEquals("Toggle hat", wheel.get("getSelectedAction").call().get("getTitle").call().checkjstring());
            assertTrue(runtime.getActionWheel().executeAction(1, false));
            assertEquals(1, runtime.getGlobal("clicks").checkint());
            assertEquals(1, runtime.getGlobal("toggles").checkint());
            assertTrue(runtime.getActionWheel().isSlotToggled(0));
            assertTrue(runtime.getActionWheel().executeAction(1, true));
            assertEquals(1, runtime.getGlobal("clicks").checkint());
            assertEquals(1, runtime.getGlobal("rightClicks").checkint());
            assertEquals(1, runtime.getGlobal("toggles").checkint());
        } finally {
            runtime.close();
        }
    }


    @Test
    public void exposesAvatarSoundAssetsToLua() throws Exception {
        File root = folder.newFolder("sound-api-avatar");
        Files.write(new File(root, "avatar.json").toPath(),
                "{}".getBytes(StandardCharsets.UTF_8));
        File soundDirectory = new File(root, "ui");
        assertTrue(soundDirectory.mkdirs() || soundDirectory.isDirectory());
        Files.write(new File(soundDirectory, "click.ogg").toPath(),
                new byte[]{'O', 'g', 'g', 'S', 0, 1, 2, 3});

        LegacyAvatarPackage avatar = LegacyAvatarFolderLoader.load(root.toPath());
        LegacyLuaRuntime runtime = new LegacyLuaRuntime(avatar);
        try {
            assertTrue(runtime.initialize());
            LuaValue sounds = runtime.getGlobal("sounds");
            assertTrue(sounds.istable());
            assertTrue(sounds.get("playSound").isfunction());
            assertTrue(sounds.get("newSound").isfunction());
            assertTrue(sounds.get("stopSound").isfunction());
            assertTrue(sounds.get("stopAll").isfunction());
            assertEquals("ui.click", sounds.get("getSounds").call().get(1).checkjstring());

            LuaValue sound = sounds.get("newSound").call(LuaValue.valueOf("ui.click"));
            assertEquals("ui.click", sound.get("id").checkjstring());
            assertTrue(sound.get("play").isfunction());
            assertTrue(sound.get("stop").isfunction());
            assertTrue(sound.get("isPlaying").isfunction());
        } finally {
            runtime.close();
        }
    }

}
