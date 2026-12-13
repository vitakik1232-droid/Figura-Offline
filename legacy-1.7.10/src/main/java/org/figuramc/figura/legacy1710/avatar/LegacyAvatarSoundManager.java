package org.figuramc.figura.legacy1710.avatar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import org.figuramc.figura.legacy1710.FiguraLegacyMod;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.ZeroArgFunction;
import paulscode.sound.SoundSystem;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Local OGG playback for one avatar package. Audio bytes are kept in memory
 * and exposed to Paulscode through a private URL handler; no resource-pack
 * reload, network request, or persistent temp file is required.
 */
public final class LegacyAvatarSoundManager implements AutoCloseable {
    private static final int MAX_ACTIVE_SOUNDS = 24;
    private static final int ATTENUATION_NONE = 0;
    private static final int ATTENUATION_LINEAR = 2;
    private static final float POSITIONAL_ROLLOFF = 16f;

    private final Map<String, byte[]> sounds = new LinkedHashMap<String, byte[]>();
    private final Map<String, ActiveSound> active = new LinkedHashMap<String, ActiveSound>();
    private boolean closed;
    private static boolean reflectionWarningLogged;

    public LegacyAvatarSoundManager(Map<String, byte[]> source) {
        if (source != null) {
            for (Map.Entry<String, byte[]> entry : source.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null)
                    sounds.put(entry.getKey(), entry.getValue().clone());
            }
        }
    }

    public LuaTable createLuaApi() {
        final LuaTable api = new LuaTable();

        api.set("getSounds", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                LuaTable result = new LuaTable();
                int index = 1;
                for (String id : sounds.keySet())
                    result.set(index++, LuaValue.valueOf(id));
                return result;
            }
        });
        api.set("newSound", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                String id = argument(args, api, 1).checkjstring();
                requireSound(id);
                return createSoundDefinition(id);
            }
        });
        api.set("playSound", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                int start = offset(args, api);
                String id = args.arg(start).checkjstring();
                int index = start + 1;
                float x = 0f, y = 0f, z = 0f;
                boolean positional = false;
                LuaValue position = args.arg(index);
                if (position.istable()) {
                    x = vectorComponent(position, "x", 1);
                    y = vectorComponent(position, "y", 2);
                    z = vectorComponent(position, "z", 3);
                    positional = true;
                    index++;
                }
                float volume = numberAt(args, index++, 1f);
                float pitch = numberAt(args, index++, 1f);
                boolean loop = booleanAt(args, index, false);
                return play(id, volume, pitch, loop, positional, x, y, z);
            }
        });
        api.set("stopSound", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                String id = argument(args, api, 1).checkjstring();
                stopBySoundId(id);
                return api;
            }
        });
        api.set("stopAll", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                stopAll();
                return api;
            }
        });
        api.set("getActiveSounds", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                LuaTable result = new LuaTable();
                int index = 1;
                for (ActiveSound sound : active.values())
                    result.set(index++, sound.handle);
                return result;
            }
        });
        return api;
    }

    private LuaTable createSoundDefinition(final String id) {
        final LuaTable definition = new LuaTable();
        definition.set("id", LuaValue.valueOf(id));
        definition.set("play", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                int start = offset(args, definition);
                float volume = numberAt(args, start, 1f);
                float pitch = numberAt(args, start + 1, 1f);
                boolean loop = booleanAt(args, start + 2, false);
                return play(id, volume, pitch, loop, false, 0f, 0f, 0f);
            }
        });
        definition.set("stop", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                stopBySoundId(id);
                return definition;
            }
        });
        definition.set("isPlaying", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(isSoundPlaying(id));
            }
        });
        return definition;
    }

    private LuaValue play(String soundId, float volume, float pitch, boolean loop,
                          boolean positional, float x, float y, float z) {
        ensureOpen();
        byte[] data = requireSound(soundId);
        SoundSystem system = getSoundSystem();
        if (system == null)
            return LuaValue.NIL;

        while (active.size() >= MAX_ACTIVE_SOUNDS) {
            ActiveSound oldest = active.values().iterator().next();
            oldest.stop();
        }

        String sourceName = "figura_" + UUID.randomUUID().toString().replace("-", "");
        try {
            URL url = createMemoryUrl(sourceName, data);
            system.newSource(false, sourceName, url, soundId + ".ogg", loop,
                    x, y, z, positional ? ATTENUATION_LINEAR : ATTENUATION_NONE,
                    positional ? POSITIONAL_ROLLOFF : 0f);
            system.setVolume(sourceName, clamp(volume, 0f, 1f));
            system.setPitch(sourceName, clamp(pitch, 0.5f, 2f));
            system.play(sourceName);

            ActiveSound instance = new ActiveSound(sourceName, soundId, system,
                    volume, pitch, loop, positional, x, y, z);
            active.put(sourceName, instance);
            return instance.handle;
        } catch (Throwable error) {
            FiguraLegacyMod.LOGGER.warn("Failed to play avatar sound '{}'", soundId, error);
            try {
                system.stop(sourceName);
                system.removeSource(sourceName);
            } catch (Throwable ignored) {
                // Keep cleanup best-effort; the original play failure is logged above.
            }
            return LuaValue.NIL;
        }
    }

    private static URL createMemoryUrl(final String sourceName, final byte[] data) throws Exception {
        return new URL(null, "figura://" + sourceName + "/" + sourceName + ".ogg",
                new URLStreamHandler() {
                    @Override
                    protected URLConnection openConnection(URL url) {
                        return new URLConnection(url) {
                            @Override
                            public void connect() {
                                connected = true;
                            }

                            @Override
                            public InputStream getInputStream() {
                                connect();
                                return new ByteArrayInputStream(data);
                            }

                            @Override
                            public int getContentLength() {
                                return data.length;
                            }
                        };
                    }
                });
    }

    private byte[] requireSound(String id) {
        byte[] bytes = sounds.get(id);
        if (bytes == null)
            throw new LuaError("Avatar sound not found: " + id);
        return bytes;
    }

    private void stopBySoundId(String id) {
        for (ActiveSound sound : new ArrayList<ActiveSound>(active.values()))
            if (sound.soundId.equals(id))
                sound.stop();
    }

    private boolean isSoundPlaying(String id) {
        for (ActiveSound sound : active.values())
            if (sound.soundId.equals(id) && sound.isPlaying())
                return true;
        return false;
    }

    private void stopAll() {
        for (ActiveSound sound : new ArrayList<ActiveSound>(active.values()))
            sound.stop();
    }

    private static SoundSystem getSoundSystem() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null)
            return null;
        try {
            SoundHandler handler = minecraft.getSoundHandler();
            if (handler == null)
                return null;

            Object manager = getFieldByType(handler, SoundManager.class);
            if (manager == null)
                return null;
            Object system = getFieldByType(manager, SoundSystem.class);
            return system instanceof SoundSystem ? (SoundSystem) system : null;
        } catch (Throwable error) {
            if (!reflectionWarningLogged) {
                reflectionWarningLogged = true;
                FiguraLegacyMod.LOGGER.warn("Unable to access Minecraft's sound system for avatar audio", error);
            }
            return null;
        }
    }

    private static Object getFieldByType(Object owner, Class<?> targetType) throws Exception {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (targetType.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    Object value = field.get(owner);
                    if (value != null)
                        return value;
                }
            }
        }
        return null;
    }

    private final class ActiveSound {
        private final String sourceName;
        private final String soundId;
        private final SoundSystem system;
        private final LuaTable handle = new LuaTable();
        private float volume;
        private float pitch;
        private boolean loop;
        private boolean positional;
        private float x, y, z;
        private boolean stopped;

        private ActiveSound(String sourceName, String soundId, SoundSystem system,
                            float volume, float pitch, boolean loop,
                            boolean positional, float x, float y, float z) {
            this.sourceName = sourceName;
            this.soundId = soundId;
            this.system = system;
            this.volume = clamp(volume, 0f, 1f);
            this.pitch = clamp(pitch, 0.5f, 2f);
            this.loop = loop;
            this.positional = positional;
            this.x = x;
            this.y = y;
            this.z = z;
            installHandle();
        }

        private void installHandle() {
            handle.set("id", LuaValue.valueOf(soundId));
            handle.set("source", LuaValue.valueOf(sourceName));
            handle.set("stop", new ZeroArgFunction() {
                @Override public LuaValue call() { stop(); return handle; }
            });
            handle.set("pause", new ZeroArgFunction() {
                @Override public LuaValue call() {
                    if (!stopped) system.pause(sourceName);
                    return handle;
                }
            });
            handle.set("resume", new ZeroArgFunction() {
                @Override public LuaValue call() {
                    if (!stopped) system.play(sourceName);
                    return handle;
                }
            });
            handle.set("isPlaying", new ZeroArgFunction() {
                @Override public LuaValue call() { return LuaValue.valueOf(ActiveSound.this.isPlaying()); }
            });
            handle.set("setVolume", new VarArgFunction() {
                @Override public Varargs invoke(Varargs args) {
                    volume = clamp(lastNumber(args), 0f, 1f);
                    if (!stopped) system.setVolume(sourceName, volume);
                    return handle;
                }
            });
            handle.set("setPitch", new VarArgFunction() {
                @Override public Varargs invoke(Varargs args) {
                    pitch = clamp(lastNumber(args), 0.5f, 2f);
                    if (!stopped) system.setPitch(sourceName, pitch);
                    return handle;
                }
            });
            handle.set("setPos", new VarArgFunction() {
                @Override public Varargs invoke(Varargs args) {
                    LuaValue pos = args.arg(args.narg());
                    x = vectorComponent(pos, "x", 1);
                    y = vectorComponent(pos, "y", 2);
                    z = vectorComponent(pos, "z", 3);
                    positional = true;
                    if (!stopped) {
                        system.setAttenuation(sourceName, ATTENUATION_LINEAR);
                        system.setDistOrRoll(sourceName, POSITIONAL_ROLLOFF);
                        system.setPosition(sourceName, x, y, z);
                    }
                    return handle;
                }
            });
        }

        private boolean isPlaying() {
            return !stopped && system.playing(sourceName);
        }

        private void stop() {
            if (stopped)
                return;
            stopped = true;
            try {
                system.stop(sourceName);
                system.removeSource(sourceName);
            } catch (Throwable error) {
                FiguraLegacyMod.LOGGER.debug("Unable to remove avatar sound source '{}'", sourceName, error);
            } finally {
                active.remove(sourceName);
            }
        }
    }

    private static LuaValue argument(Varargs args, LuaTable self, int index) {
        return args.arg(offset(args, self) + index - 1);
    }

    private static int offset(Varargs args, LuaTable self) {
        return args.arg1() == self ? 1 : 0;
    }

    private static float numberAt(Varargs args, int index, float fallback) {
        LuaValue value = args.arg(index);
        return value.isnumber() ? value.tofloat() : fallback;
    }

    private static boolean booleanAt(Varargs args, int index, boolean fallback) {
        LuaValue value = args.arg(index);
        return value.isnil() ? fallback : value.checkboolean();
    }

    private static float vectorComponent(LuaValue vector, String name, int index) {
        LuaValue value = vector.get(name);
        if (!value.isnumber())
            value = vector.get(index);
        return value.checknumber().tofloat();
    }

    private static float lastNumber(Varargs args) {
        if (args.narg() == 0)
            throw new LuaError("sound parameter expects a number");
        return args.arg(args.narg()).checknumber().tofloat();
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value) || Float.isInfinite(value))
            return min;
        return Math.max(min, Math.min(max, value));
    }

    private void ensureOpen() {
        if (closed)
            throw new LuaError("Avatar sound manager is closed");
    }

    @Override
    public void close() {
        if (closed)
            return;
        stopAll();
        sounds.clear();
        closed = true;
    }
}
