package org.figuramc.figura.legacy1710.avatar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Vec3;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import cpw.mods.fml.common.registry.GameRegistry;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.figuramc.figura.legacy1710.FiguraLegacyMod;
import org.luaj.vm2.*;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.*;
import org.luaj.vm2.lib.jse.JseMathLib;
import org.luaj.vm2.lib.jse.JseStringLib;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Stack;

/**
 * Per-avatar Lua runtime for the legacy client.
 *
 * Only Lua's language and data libraries are installed. File, OS, Java bridge,
 * package and debug globals are not exposed to avatar scripts. The debug hook
 * is retained privately to enforce an instruction budget on every callback.
 */
public final class LegacyLuaRuntime implements AutoCloseable {
    private static final int HOOK_INTERVAL = 1000;
    private static final int MAX_INSTRUCTIONS_PER_CALL = 250000;

    private final LegacyAvatarPackage avatar;
    private final Globals globals = new Globals();
    private final LuaFunction setHookFunction;
    private final Map<String, String> scripts;
    private final Map<String, LuaValue> loadedScripts = new LinkedHashMap<String, LuaValue>();
    private final Stack<String> loadingScripts = new Stack<String>();
    private final Map<String, LegacyEvent> events = new LinkedHashMap<String, LegacyEvent>();
    private final Map<String, AnimationState> animations = new LinkedHashMap<String, AnimationState>();
    private final Map<String, ModelPartState> modelPartStates = new LinkedHashMap<String, ModelPartState>();
    private final Map<String, Boolean> vanillaModelVisibility = new LinkedHashMap<String, Boolean>();
    private final List<KeybindState> keybindStates = new ArrayList<KeybindState>();
    private long tickCount;
    private final LegacyActionWheel actionWheel;
    private final LegacyAvatarSoundManager soundManager;
    private static final String[] VANILLA_MODEL_PARTS = new String[]{
            "HEAD", "HAT", "BODY", "LEFT_ARM", "RIGHT_ARM", "LEFT_LEG", "RIGHT_LEG"
    };

    private boolean initialized;
    private boolean closed;
    private String lastError;

    public LegacyLuaRuntime(LegacyAvatarPackage avatar) {
        if (avatar == null)
            throw new IllegalArgumentException("avatar cannot be null");
        this.avatar = avatar;
        this.scripts = avatar.getScripts();
        this.actionWheel = new LegacyActionWheel(this, globals);
        this.soundManager = new LegacyAvatarSoundManager(avatar.getSounds());

        // Base Lua language plus deterministic libraries; no JSE IO, OS, or Java bridge.
        globals.load(new BaseLib());
        globals.load(new Bit32Lib());
        globals.load(new TableLib());
        globals.load(new StringLib());
        globals.load(new CoroutineLib());
        globals.load(new JseStringLib());
        globals.load(new JseMathLib());
        LuaC.install(globals);

        // Keep the debug hook privately for instruction accounting, then hide it.
        globals.load(new DebugLib());
        LuaValue debug = globals.get("debug");
        this.setHookFunction = debug.get("sethook").checkfunction();
        globals.set("debug", LuaValue.NIL);

        // These BaseLib helpers are not needed by Figura scripts and may load arbitrary files.
        globals.set("dofile", LuaValue.NIL);
        globals.set("loadfile", LuaValue.NIL);
        globals.set("io", LuaValue.NIL);
        globals.set("os", LuaValue.NIL);
        globals.set("luajava", LuaValue.NIL);
        globals.set("package", LuaValue.NIL);

        installCoreGlobals();
        installSoundGlobals();
        installPlayerGlobals();
        installWorldGlobals();
        installKeybindGlobals();
        installModelGlobals();
        installVanillaModelGlobals();
        installAnimationGlobals();
        installEvents();
        installScriptFunctions();
    }


    private void installSoundGlobals() {
        globals.set("sounds", soundManager.createLuaApi());
    }

    private void installCoreGlobals() {
        LuaTable avatarTable = new LuaTable();
        JsonObject metadata = avatar.getMetadata();
        for (Map.Entry<String, JsonElement> entry : metadata.entrySet())
            avatarTable.set(entry.getKey(), jsonToLua(entry.getValue()));
        avatarTable.set("name", avatarTable.get("name").isnil()
                ? LuaValue.valueOf(avatar.getSourceDirectory().getFileName().toString())
                : avatarTable.get("name"));
        globals.set("avatar", avatarTable);

        globals.set("print", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                StringBuilder message = new StringBuilder();
                for (int i = 1; i <= args.narg(); i++) {
                    if (i > 1)
                        message.append('\t');
                    message.append(args.arg(i).tojstring());
                }
                FiguraLegacyMod.LOGGER.info("[Figura Lua] {}", message.toString());
                return LuaValue.NIL;
            }
        });

        globals.set("log", globals.get("print"));
    }


    /**
     * Live local-player API. Every call reads the current client player so scripts
     * do not retain stale snapshots across ticks, respawns, or dimension changes.
     */
    private void installPlayerGlobals() {
        LuaTable player = new LuaTable();

        player.set("getPos", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                float delta = partialTickArgument(args);
                return vectorTable(new float[]{
                        (float) (entity.prevPosX + (entity.posX - entity.prevPosX) * delta),
                        (float) (entity.prevPosY + (entity.posY - entity.prevPosY) * delta),
                        (float) (entity.prevPosZ + (entity.posZ - entity.prevPosZ) * delta)
                });
            }
        }));
        player.set("getRot", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                float delta = partialTickArgument(args);
                return vectorTable(new float[]{
                        entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * delta,
                        entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * delta
                });
            }
        }));
        player.set("getVelocity", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return vectorTable(new float[]{
                        (float) (entity.posX - entity.prevPosX),
                        (float) (entity.posY - entity.prevPosY),
                        (float) (entity.posZ - entity.prevPosZ)
                });
            }
        }));
        player.set("getLookDir", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                Vec3 look = entity.getLookVec();
                return vectorTable(new float[]{
                        (float) look.xCoord, (float) look.yCoord, (float) look.zCoord
                });
            }
        }));
        player.set("getBodyYaw", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                float delta = partialTickArgument(args);
                return LuaValue.valueOf(entity.prevRenderYawOffset
                        + (entity.renderYawOffset - entity.prevRenderYawOffset) * delta);
            }
        }));
        player.set("getName", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getCommandSenderName());
            }
        }));
        player.set("getUUID", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getUniqueID().toString());
            }
        }));
        player.set("getHealth", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getHealth());
            }
        }));
        player.set("getMaxHealth", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getMaxHealth());
            }
        }));
        player.set("getArmor", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getTotalArmorValue());
            }
        }));
        player.set("getFood", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getFoodStats().getFoodLevel());
            }
        }));
        player.set("getSaturation", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getFoodStats().getSaturationLevel());
            }
        }));
        player.set("getExperienceLevel", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.experienceLevel);
            }
        }));
        player.set("getExperienceProgress", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.experience);
            }
        }));
        player.set("getSwingProgress", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getSwingProgress(partialTickArgument(args)));
            }
        }));
        player.set("getSwingTime", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.swingProgressInt);
            }
        }));
        player.set("getEyeHeight", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getEyeHeight());
            }
        }));
        player.set("getHeldItem", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return itemStackToLua(entity.getCurrentEquippedItem());
            }
        }));
        player.set("getActiveItem", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return itemStackToLua(entity.getItemInUse());
            }
        }));
        player.set("getActiveItemTime", playerFunction(new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getItemInUseDuration());
            }
        }));

        addPlayerBoolean(player, "isSneaking", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.isSneaking());
            }
        });
        addPlayerBoolean(player, "isSprinting", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.isSprinting());
            }
        });
        addPlayerBoolean(player, "isOnGround", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.onGround);
            }
        });
        addPlayerBoolean(player, "isSwinging", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.isSwingInProgress);
            }
        });
        addPlayerBoolean(player, "isUsingItem", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.getItemInUse() != null);
            }
        });
        addPlayerBoolean(player, "isAlive", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.isEntityAlive());
            }
        });
        addPlayerBoolean(player, "isInWater", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.handleWaterMovement());
            }
        });
        addPlayerBoolean(player, "isInLava", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.handleLavaMovement());
            }
        });
        addPlayerBoolean(player, "isOnFire", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.isBurning());
            }
        });
        addPlayerBoolean(player, "isInvisible", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.isInvisible());
            }
        });
        addPlayerBoolean(player, "isRiding", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.ridingEntity != null);
            }
        });
        addPlayerBoolean(player, "isMoving", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(entity.posX != entity.prevPosX
                        || entity.posY != entity.prevPosY
                        || entity.posZ != entity.prevPosZ);
            }
        });
        addPlayerBoolean(player, "isFalling", new PlayerLuaMethod() {
            @Override
            public LuaValue invoke(EntityPlayerSP entity, Varargs args) {
                return LuaValue.valueOf(!entity.onGround && entity.posY < entity.prevPosY);
            }
        });

        globals.set("player", player);
    }

    private void addPlayerBoolean(LuaTable table, String name, PlayerLuaMethod method) {
        table.set(name, playerFunction(method));
    }

    private LuaFunction playerFunction(final PlayerLuaMethod method) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                EntityPlayerSP player = getClientPlayer();
                return player == null ? LuaValue.NIL : method.invoke(player, args);
            }
        };
    }

    private EntityPlayerSP getClientPlayer() {
        Minecraft minecraft = Minecraft.getMinecraft();
        return minecraft == null ? null : minecraft.thePlayer;
    }

    private static float partialTickArgument(Varargs args) {
        if (args.narg() == 0)
            return 1f;
        LuaValue candidate = args.arg(args.narg());
        if (!candidate.isnumber())
            return 1f;
        float value = candidate.tofloat();
        if (Float.isNaN(value) || Float.isInfinite(value))
            return 1f;
        return Math.max(0f, Math.min(1f, value));
    }

    private static LuaValue itemStackToLua(ItemStack stack) {
        if (stack == null)
            return LuaValue.NIL;
        LuaTable item = new LuaTable();
        item.set("name", LuaValue.valueOf(stack.getDisplayName()));
        item.set("count", LuaValue.valueOf(stack.stackSize));
        GameRegistry.UniqueIdentifier identifier =
                GameRegistry.findUniqueIdentifierFor(stack.getItem());
        if (identifier != null)
            item.set("id", LuaValue.valueOf(identifier.modId + ":" + identifier.name));
        item.set("empty", LuaValue.FALSE);
        return item;
    }

    private interface PlayerLuaMethod {
        LuaValue invoke(EntityPlayerSP player, Varargs args);
    }


    /**
     * Per-avatar keybinds. Input is polled on the client tick and callbacks
     * are executed through the same instruction-limited Lua invocation path.
     */

    /**
     * Read-only world information API. Values are fetched from the live client
     * world on every call; coordinate queries are bounded to the requested point.
     */
    private void installWorldGlobals() {
        final LuaTable worldTable = new LuaTable();

        worldTable.set("getEntities", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;
                return collectWorldEntities(world, false);
            }
        });
        worldTable.set("getPlayers", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;
                return collectWorldEntities(world, true);
            }
        });
        worldTable.set("getTime", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf((double) world.getTotalWorldTime() + optionalNumber(args, 0d));
            }
        }));
        worldTable.set("getTimeOfDay", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf((double) world.getWorldTime() + optionalNumber(args, 0d));
            }
        }));
        worldTable.set("getDayTime", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf((double) (world.getWorldTime() % 24000L)
                        + optionalNumber(args, 0d));
            }
        }));
        worldTable.set("getDay", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(Math.floor(((double) world.getWorldTime()
                        + optionalNumber(args, 0d)) / 24000d));
            }
        }));
        worldTable.set("getRainGradient", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(world.getRainStrength((float) optionalNumber(args, 1d)));
            }
        }));
        worldTable.set("isRaining", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(world.isRaining());
            }
        }));
        worldTable.set("isThundering", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(world.isThundering());
            }
        }));
        worldTable.set("getThunderGradient", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(world.getWeightedThunderStrength((float) optionalNumber(args, 1d)));
            }
        }));
        worldTable.set("isDay", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                long time = world.getWorldTime() % 24000L;
                return LuaValue.valueOf(time >= 0L && time < 12000L);
            }
        }));
        worldTable.set("getDimension", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(world.provider.dimensionId);
            }
        }));
        worldTable.set("getDimensionId", worldTable.get("getDimension"));
        worldTable.set("getSeed", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf((double) world.getSeed());
            }
        }));
        worldTable.set("getName", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(world.getWorldInfo().getWorldName());
            }
        }));
        worldTable.set("getHeight", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                return LuaValue.valueOf(world.provider.getActualHeight());
            }
        }));
        worldTable.set("getBuildHeight", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                LuaTable range = new LuaTable();
                range.set(1, LuaValue.ZERO);
                range.set(2, LuaValue.valueOf(world.provider.getActualHeight()));
                return range;
            }
        }));
        worldTable.set("getSpawnPoint", worldFunction(new WorldLuaMethod() {
            @Override
            public LuaValue invoke(World world, Varargs args) {
                ChunkCoordinates spawn = world.getSpawnPoint();
                return vectorTable(new float[]{spawn.posX, spawn.posY, spawn.posZ});
            }
        }));
        worldTable.set("getBlockState", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;
                int[] pos = parseWorldBlockCoordinates(args, worldTable);
                if (pos == null || !isBlockPositionLoaded(world, pos[0], pos[1], pos[2]))
                    return LuaValue.NIL;
                return createBlockStateTable(world, pos[0], pos[1], pos[2]);
            }
        });
        worldTable.set("getBlocks", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;

                int start = args.arg1() == worldTable ? 2 : 1;
                int[] min = new int[3];
                int[] max = new int[3];
                if (args.arg(start).istable() && args.arg(start + 1).istable()) {
                    LuaValue first = args.arg(start);
                    LuaValue second = args.arg(start + 1);
                    for (int axis = 0; axis < 3; axis++) {
                        String component = axis == 0 ? "x" : axis == 1 ? "y" : "z";
                        int coordinate = axis + 1;
                        double a = vectorComponent(first, component, coordinate);
                        double b = vectorComponent(second, component, coordinate);
                        min[axis] = (int) Math.floor(Math.min(a, b));
                        max[axis] = (int) Math.floor(Math.max(a, b));
                    }
                } else if (args.narg() >= start + 5) {
                    for (int axis = 0; axis < 3; axis++) {
                        double a = args.arg(start + axis).checkdouble();
                        double b = args.arg(start + axis + 3).checkdouble();
                        if (!isFiniteIntCoordinate(a) || !isFiniteIntCoordinate(b))
                            throw new LuaError("world block region coordinates must be finite integers");
                        min[axis] = (int) Math.floor(Math.min(a, b));
                        max[axis] = (int) Math.floor(Math.max(a, b));
                    }
                } else {
                    throw new LuaError("world.getBlocks expects two vectors or six coordinates");
                }

                for (int axis = 0; axis < 3; axis++) {
                    if ((long) max[axis] - (long) min[axis] > 8L)
                        throw new LuaError("world.getBlocks region is limited to 9 blocks per axis");
                }

                LuaTable blocks = new LuaTable();
                if (min[1] < 0 || max[1] >= world.getHeight())
                    return blocks;
                for (int x = min[0] >> 4; x <= max[0] >> 4; x++) {
                    for (int z = min[2] >> 4; z <= max[2] >> 4; z++) {
                        if (world.getChunkProvider() == null
                                || !world.getChunkProvider().chunkExists(x, z))
                            return blocks;
                    }
                }

                int index = 1;
                for (long x = min[0]; x <= (long) max[0]; x++) {
                    for (long y = min[1]; y <= (long) max[1]; y++) {
                        for (long z = min[2]; z <= (long) max[2]; z++) {
                            blocks.set(index++, createBlockStateTable(world, (int) x, (int) y, (int) z));
                        }
                    }
                }
                return blocks;
            }
        });
        worldTable.set("getBlock", worldTable.get("getBlockState"));
        worldTable.set("isChunkLoaded", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;
                int[] pos = parseWorldBlockCoordinates(args, worldTable);
                return pos == null ? LuaValue.FALSE
                        : LuaValue.valueOf(isChunkLoaded(world, pos[0], pos[2]));
            }
        });
        worldTable.set("getLightLevel", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;
                int[] pos = parseWorldBlockCoordinates(args, worldTable);
                if (pos == null || !isBlockPositionLoaded(world, pos[0], pos[1], pos[2]))
                    return LuaValue.NIL;
                return LuaValue.valueOf(world.getBlockLightValue(pos[0], pos[1], pos[2]));
            }
        });
        worldTable.set("getRedstonePower", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;
                int[] pos = parseWorldBlockCoordinates(args, worldTable);
                if (pos == null || !isBlockPositionLoaded(world, pos[0], pos[1], pos[2]))
                    return LuaValue.NIL;
                return LuaValue.valueOf(world.getBlockPowerInput(pos[0], pos[1], pos[2]));
            }
        });
        worldTable.set("isOpenSky", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;
                int[] pos = parseWorldBlockCoordinates(args, worldTable);
                if (pos == null || !isBlockPositionLoaded(world, pos[0], pos[1], pos[2]))
                    return LuaValue.NIL;
                return LuaValue.valueOf(world.canBlockSeeTheSky(pos[0], pos[1], pos[2]));
            }
        });
        worldTable.set("getBiome", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                if (world == null)
                    return LuaValue.NIL;

                int start = args.arg1() == worldTable ? 2 : 1;
                double x;
                double y;
                double z;
                if (args.narg() < start || args.arg(start).isnil()) {
                    EntityPlayerSP player = getClientPlayer();
                    if (player == null)
                        return LuaValue.NIL;
                    x = player.posX;
                    y = player.posY;
                    z = player.posZ;
                } else if (args.arg(start).istable()) {
                    LuaValue position = args.arg(start);
                    x = vectorComponent(position, "x", 1);
                    y = vectorComponent(position, "y", 2);
                    z = vectorComponent(position, "z", 3);
                } else {
                    x = args.arg(start).checkdouble();
                    if (args.arg(start + 2).isnumber()) {
                        y = args.arg(start + 1).checkdouble();
                        z = args.arg(start + 2).checkdouble();
                    } else {
                        y = 0d;
                        z = args.arg(start + 1).checkdouble();
                    }
                }

                int blockX = (int) Math.floor(x);
                int blockY = (int) Math.floor(y);
                int blockZ = (int) Math.floor(z);
                BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
                if (biome == null)
                    return LuaValue.NIL;

                LuaTable result = new LuaTable();
                result.set("id", LuaValue.valueOf(biome.biomeID));
                result.set("name", LuaValue.valueOf(biome.biomeName));
                result.set("temperature", LuaValue.valueOf(biome.getFloatTemperature(blockX, blockY, blockZ)));
                result.set("rainfall", LuaValue.valueOf(biome.getFloatRainfall()));
                result.set("highHumidity", LuaValue.valueOf(biome.isHighHumidity()));
                result.set("snowy", LuaValue.valueOf(biome.getEnableSnow()));
                result.set("pos", vectorTable(new float[]{blockX, blockY, blockZ}));
                return result;
            }
        });

        globals.set("world", worldTable);
    }


    private static int[] parseWorldBlockCoordinates(Varargs args, LuaTable receiver) {
        int start = args.arg1() == receiver ? 2 : 1;
        double x;
        double y;
        double z;
        if (args.narg() < start || args.arg(start).isnil()) {
            Minecraft minecraft = Minecraft.getMinecraft();
            EntityPlayerSP player = minecraft == null ? null : minecraft.thePlayer;
            if (player == null)
                return null;
            x = player.posX;
            y = player.posY;
            z = player.posZ;
        } else if (args.arg(start).istable()) {
            LuaValue vector = args.arg(start);
            x = vectorComponent(vector, "x", 1);
            y = vectorComponent(vector, "y", 2);
            z = vectorComponent(vector, "z", 3);
        } else {
            x = args.arg(start).checkdouble();
            if (args.arg(start + 2).isnumber()) {
                y = args.arg(start + 1).checkdouble();
                z = args.arg(start + 2).checkdouble();
            } else {
                y = 0d;
                z = args.arg(start + 1).checkdouble();
            }
        }
        if (!isFiniteIntCoordinate(x) || !isFiniteIntCoordinate(y) || !isFiniteIntCoordinate(z))
            throw new LuaError("world block position must contain finite integer-range coordinates");
        return new int[]{(int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)};
    }

    private static boolean isFiniteIntCoordinate(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value)
                && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE;
    }

    private static boolean isChunkLoaded(World world, int x, int z) {
        return world.getChunkProvider() != null
                && world.getChunkProvider().chunkExists(x >> 4, z >> 4);
    }

    private static boolean isBlockPositionLoaded(World world, int x, int y, int z) {
        return y >= 0 && y < world.getHeight() && isChunkLoaded(world, x, z);
    }

    private static LuaTable createBlockStateTable(final World world, final int x,
                                                   final int y, final int z) {
        final Block block = world.getBlock(x, y, z);
        final int metadata = world.getBlockMetadata(x, y, z);
        final String id = String.valueOf(Block.blockRegistry.getNameForObject(block));
        final LuaTable state = new LuaTable();
        state.set("id", LuaValue.valueOf(id));
        state.set("numericID", LuaValue.valueOf(Block.getIdFromBlock(block)));
        state.set("name", LuaValue.valueOf(block.getLocalizedName()));
        state.set("metadata", LuaValue.valueOf(metadata));
        state.set("pos", vectorTable(new float[]{x, y, z}));
        state.set("material", LuaValue.valueOf(String.valueOf(block.getMaterial())));
        state.set("hardness", LuaValue.valueOf(block.getBlockHardness(world, x, y, z)));
        state.set("light", LuaValue.valueOf(world.getBlockLightValue(x, y, z)));
        state.set("lightValue", LuaValue.valueOf(block.getLightValue(world, x, y, z)));
        state.set("lightOpacity", LuaValue.valueOf(block.getLightOpacity(world, x, y, z)));
        state.set("air", LuaValue.valueOf(block.isAir(world, x, y, z)));
        state.set("solid", LuaValue.valueOf(block.isNormalCube(world, x, y, z)));
        state.set("opaque", LuaValue.valueOf(block.isOpaqueCube()));
        state.set("canProvidePower", LuaValue.valueOf(block.canProvidePower()));
        state.set("blocksMovement", LuaValue.valueOf(block.getMaterial().blocksMovement()));

        state.set("getID", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(id);
            }
        });
        state.set("getNumericID", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(Block.getIdFromBlock(block));
            }
        });
        state.set("getName", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(block.getLocalizedName());
            }
        });
        state.set("getPos", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return vectorTable(new float[]{x, y, z});
            }
        });
        state.set("getMetadata", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(metadata);
            }
        });
        state.set("getHardness", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(block.getBlockHardness(world, x, y, z));
            }
        });
        state.set("getLightLevel", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(world.getBlockLightValue(x, y, z));
            }
        });
        state.set("getLightValue", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(block.getLightValue(world, x, y, z));
            }
        });
        state.set("getLightOpacity", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(block.getLightOpacity(world, x, y, z));
            }
        });
        state.set("isAir", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(block.isAir(world, x, y, z));
            }
        });
        state.set("isSolidBlock", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(block.isNormalCube(world, x, y, z));
            }
        });
        state.set("canProvidePower", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(block.canProvidePower());
            }
        });
        state.set("getRedstonePower", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(world.getBlockPowerInput(x, y, z));
            }
        });
        return state;
    }

    private LuaFunction worldFunction(final WorldLuaMethod method) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                World world = getClientWorld();
                return world == null ? LuaValue.NIL : method.invoke(world, args);
            }
        };
    }

    private World getClientWorld() {
        Minecraft minecraft = Minecraft.getMinecraft();
        return minecraft == null ? null : minecraft.theWorld;
    }

    private static double optionalNumber(Varargs args, double fallback) {
        if (args.narg() == 0)
            return fallback;
        LuaValue value = args.arg(args.narg());
        return value.isnumber() ? value.todouble() : fallback;
    }

    private static double vectorComponent(LuaValue vector, String name, int index) {
        LuaValue value = vector.get(name);
        if (!value.isnumber())
            value = vector.get(index);
        return value.checkdouble();
    }

    private interface WorldLuaMethod {
        LuaValue invoke(World world, Varargs args);
    }


    private static LuaTable collectWorldEntities(World world, boolean playersOnly) {
        LuaTable result = new LuaTable();
        List<?> loaded = world.getLoadedEntityList();
        if (loaded == null)
            return result;

        int index = 1;
        for (Object value : loaded) {
            if (!(value instanceof Entity))
                continue;
            Entity entity = (Entity) value;
            if (entity.isDead || (playersOnly && !(entity instanceof EntityPlayer)))
                continue;
            result.set(index++, createEntityLuaTable(entity));
            if (index > 513)
                break;
        }
        return result;
    }

    private static LuaTable createEntityLuaTable(final Entity entity) {
        final LuaTable result = new LuaTable();
        result.set("id", LuaValue.valueOf(entity.getEntityId()));
        result.set("uuid", LuaValue.valueOf(entity.getUniqueID().toString()));
        result.set("name", LuaValue.valueOf(entity.getCommandSenderName()));
        result.set("type", LuaValue.valueOf(entity.getClass().getSimpleName()));

        result.set("getID", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(entity.getEntityId());
            }
        });
        result.set("getUUID", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(entity.getUniqueID().toString());
            }
        });
        result.set("getName", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(entity.getCommandSenderName());
            }
        });
        result.set("getType", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(entity.getClass().getSimpleName());
            }
        });
        result.set("getPos", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                float delta = partialTickArgument(args);
                return vectorTable(new float[]{
                        (float) (entity.prevPosX + (entity.posX - entity.prevPosX) * delta),
                        (float) (entity.prevPosY + (entity.posY - entity.prevPosY) * delta),
                        (float) (entity.prevPosZ + (entity.posZ - entity.prevPosZ) * delta)
                });
            }
        });
        result.set("getRot", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                float delta = partialTickArgument(args);
                return vectorTable(new float[]{
                        entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * delta,
                        entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * delta
                });
            }
        });
        result.set("getVelocity", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return vectorTable(new float[]{
                        (float) (entity.posX - entity.prevPosX),
                        (float) (entity.posY - entity.prevPosY),
                        (float) (entity.posZ - entity.prevPosZ)
                });
            }
        });
        result.set("getLookDir", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                Vec3 look = entity.getLookVec();
                return vectorTable(new float[]{
                        (float) look.xCoord, (float) look.yCoord, (float) look.zCoord
                });
            }
        });
        result.set("getEyeHeight", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(entity.getEyeHeight());
            }
        });
        result.set("getHealth", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return entity instanceof EntityLivingBase
                        ? LuaValue.valueOf(((EntityLivingBase) entity).getHealth()) : LuaValue.NIL;
            }
        });
        result.set("getMaxHealth", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return entity instanceof EntityLivingBase
                        ? LuaValue.valueOf(((EntityLivingBase) entity).getMaxHealth()) : LuaValue.NIL;
            }
        });
        result.set("getArmor", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return entity instanceof EntityLivingBase
                        ? LuaValue.valueOf(((EntityLivingBase) entity).getTotalArmorValue()) : LuaValue.ZERO;
            }
        });
        result.set("getHeldItem", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return entity instanceof EntityLivingBase
                        ? itemStackToLua(((EntityLivingBase) entity).getHeldItem()) : LuaValue.NIL;
            }
        });
        result.set("getSwingProgress", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return entity instanceof EntityLivingBase
                        ? LuaValue.valueOf(((EntityLivingBase) entity).getSwingProgress(partialTickArgument(args)))
                        : LuaValue.ZERO;
            }
        });

        addEntityBoolean(result, "isLoaded", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return !e.isDead && e.worldObj != null; }
        });
        addEntityBoolean(result, "isOnGround", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.onGround; }
        });
        addEntityBoolean(result, "isWet", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.isWet(); }
        });
        addEntityBoolean(result, "isInWater", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.isInWater(); }
        });
        addEntityBoolean(result, "isInLava", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.handleLavaMovement(); }
        });
        addEntityBoolean(result, "isSprinting", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.isSprinting(); }
        });
        addEntityBoolean(result, "isSneaking", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.isSneaking(); }
        });
        addEntityBoolean(result, "isInvisible", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.isInvisible(); }
        });
        addEntityBoolean(result, "isOnFire", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.isBurning(); }
        });
        addEntityBoolean(result, "isAlive", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.isEntityAlive(); }
        });
        addEntityBoolean(result, "isMoving", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) {
                return e.posX != e.prevPosX || e.posY != e.prevPosY || e.posZ != e.prevPosZ;
            }
        });
        addEntityBoolean(result, "isFalling", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return !e.onGround && e.posY < e.prevPosY; }
        });
        addEntityBoolean(result, "isLiving", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e instanceof EntityLivingBase; }
        });
        addEntityBoolean(result, "isPlayer", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e instanceof EntityPlayer; }
        });
        addEntityBoolean(result, "isRiding", entity, new EntityBooleanGetter() {
            @Override public boolean get(Entity e) { return e.ridingEntity != null; }
        });
        return result;
    }

    private static void addEntityBoolean(LuaTable table, String name, final Entity entity,
                                         final EntityBooleanGetter getter) {
        table.set(name, new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(getter.get(entity));
            }
        });
    }

    private interface EntityBooleanGetter {
        boolean get(Entity entity);
    }

    private void installKeybindGlobals() {
        final LuaTable keybinds = new LuaTable();
        keybinds.set("newKeybind", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                int start = args.arg1() == keybinds ? 2 : 1;
                String name = args.arg(start).checkjstring();
                LuaValue keyValue = args.arg(start + 1);
                KeySpec key = keyValue.isnil() ? KeySpec.unknown() : KeySpec.parse(keyValue);
                LuaValue guiValue = args.arg(start + 2);
                boolean gui = !guiValue.isnil() && guiValue.checkboolean();
                return createKeybind(name, key, gui);
            }
        });
        keybinds.set("of", keybinds.get("newKeybind"));
        keybinds.set("getKeybinds", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                LuaTable result = new LuaTable();
                for (KeybindState state : keybindStates)
                    result.set(state.name, state.table);
                return result;
            }
        });
        globals.set("keybinds", keybinds);
    }

    private LuaTable createKeybind(final String name, KeySpec key, boolean gui) {
        if (name == null || name.trim().isEmpty())
            throw new LuaError("keybind name cannot be empty");

        final KeybindState state = new KeybindState(name, key, gui);
        final LuaTable table = new LuaTable();
        state.table = table;

        table.set("name", LuaValue.valueOf(name));
        table.set("enabled", LuaValue.TRUE);
        table.set("gui", LuaValue.valueOf(gui));
        table.set("setKey", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                LuaValue value = lastArgument(args);
                binding.key = KeySpec.parse(value);
                return binding.table;
            }
        }));
        table.set("key", table.get("setKey"));
        table.set("getKey", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.key.serialized);
            }
        }));
        table.set("getKeyName", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.key.displayName);
            }
        }));
        table.set("getID", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.key.code);
            }
        }));
        table.set("getName", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.name);
            }
        }));
        table.set("isDefault", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.key.equals(binding.defaultKey));
            }
        }));
        table.set("isPressed", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.down);
            }
        }));
        table.set("isEnabled", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.enabled);
            }
        }));
        table.set("setEnabled", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                binding.enabled = lastArgument(args).checkboolean();
                binding.table.set("enabled", LuaValue.valueOf(binding.enabled));
                return binding.table;
            }
        }));
        table.set("enabled", table.get("setEnabled"));
        table.set("isGuiEnabled", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                return LuaValue.valueOf(binding.gui);
            }
        }));
        table.set("setGUI", keybindMethod(state, new KeybindOperation() {
            @Override
            public LuaValue invoke(KeybindState binding, Varargs args) {
                binding.gui = lastArgument(args).checkboolean();
                binding.table.set("gui", LuaValue.valueOf(binding.gui));
                return binding.table;
            }
        }));
        table.set("gui", table.get("setGUI"));
        table.set("setOnPress", keybindCallbackSetter(state, "press"));
        table.set("onPress", table.get("setOnPress"));
        table.set("setOnRelease", keybindCallbackSetter(state, "release"));
        table.set("onRelease", table.get("setOnRelease"));

        keybindStates.add(state);
        return table;
    }

    private LuaFunction keybindCallbackSetter(final KeybindState state, final String field) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue callback = lastArgument(args);
                if (!callback.isnil() && !callback.isfunction())
                    throw new LuaError("keybind." + field + " expects a function or nil");
                state.table.set(field, callback);
                return state.table;
            }
        };
    }

    private LuaFunction keybindMethod(final KeybindState state, final KeybindOperation operation) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return operation.invoke(state, args);
            }
        };
    }

    private static LuaValue lastArgument(Varargs args) {
        return args.narg() == 0 ? LuaValue.NIL : args.arg(args.narg());
    }

    private void updateKeybinds() {
        if (keybindStates.isEmpty())
            return;

        Minecraft minecraft = Minecraft.getMinecraft();
        boolean guiOpen = minecraft != null && minecraft.currentScreen != null;
        int modifiers = getKeyModifiers();

        for (KeybindState state : new ArrayList<KeybindState>(keybindStates)) {
            boolean allowed = state.enabled && (state.gui || !guiOpen);
            boolean pressed = allowed && state.key.isDown();
            if (pressed == state.down)
                continue;

            state.down = pressed;
            String callbackName = pressed ? "press" : "release";
            LuaValue callback = state.table.get(callbackName);
            if (!callback.isfunction())
                continue;

            try {
                invoke(callback.checkfunction(), LuaValue.varargsOf(new LuaValue[]{
                        LuaValue.valueOf(tickCount),
                        LuaValue.valueOf(modifiers),
                        state.table
                }));
            } catch (Throwable error) {
                reportError("keybind." + state.name + "." + callbackName + " callback failed", error);
                state.table.set(callbackName, LuaValue.NIL);
            }
        }
    }

    private static int getKeyModifiers() {
        int modifiers = 0;
        if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT))
            modifiers |= 1;
        if (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL))
            modifiers |= 2;
        if (Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU))
            modifiers |= 4;
        return modifiers;
    }

    private interface KeybindOperation {
        LuaValue invoke(KeybindState state, Varargs args);
    }

    private static final class KeybindState {
        private final String name;
        private final KeySpec defaultKey;
        private KeySpec key;
        private LuaTable table;
        private boolean down;
        private boolean enabled = true;
        private boolean gui;

        private KeybindState(String name, KeySpec key, boolean gui) {
            this.name = name;
            this.key = key;
            this.defaultKey = key;
            this.gui = gui;
        }
    }

    private static final class KeySpec {
        private final boolean mouse;
        private final int code;
        private final String serialized;
        private final String displayName;

        private KeySpec(boolean mouse, int code, String serialized, String displayName) {
            this.mouse = mouse;
            this.code = code;
            this.serialized = serialized;
            this.displayName = displayName;
        }

        private static KeySpec unknown() {
            return new KeySpec(false, 0, "key.keyboard.unknown", "Unknown");
        }

        private static KeySpec parse(LuaValue value) {
            if (value.isnumber()) {
                int code = value.checkint();
                if (code < 0 || code > 255)
                    throw new LuaError("keyboard key code must be between 0 and 255");
                if (code == 0)
                    return unknown();
                String keyName = Keyboard.getKeyName(code);
                return new KeySpec(false, code,
                        "key.keyboard." + keyName.toLowerCase(Locale.ROOT), keyName);
            }
            if (!value.isstring())
                throw new LuaError("keybind key must be a key name or numeric key code");

            String raw = value.checkjstring().trim().toLowerCase(Locale.ROOT);
            if (raw.startsWith("key.mouse.")) {
                String buttonName = raw.substring("key.mouse.".length());
                int button;
                if ("left".equals(buttonName)) button = 0;
                else if ("right".equals(buttonName)) button = 1;
                else if ("middle".equals(buttonName)) button = 2;
                else {
                    try {
                        button = Integer.parseInt(buttonName) - 1;
                    } catch (NumberFormatException error) {
                        throw new LuaError("Invalid mouse key: " + raw);
                    }
                }
                if (button < 0 || button > 7)
                    throw new LuaError("Mouse button must be between 1 and 8");
                String canonical = button == 0 ? "left" : button == 1 ? "right"
                        : button == 2 ? "middle" : String.valueOf(button + 1);
                return new KeySpec(true, button, "key.mouse." + canonical,
                        "Mouse " + (button + 1));
            }

            if (raw.startsWith("key.keyboard."))
                raw = raw.substring("key.keyboard.".length());
            if ("unknown".equals(raw) || "none".equals(raw))
                return unknown();

            String lookup = raw;
            if ("left.shift".equals(lookup) || "leftshift".equals(lookup)) lookup = "LSHIFT";
            else if ("right.shift".equals(lookup) || "rightshift".equals(lookup)) lookup = "RSHIFT";
            else if ("left.control".equals(lookup) || "left.ctrl".equals(lookup)) lookup = "LCONTROL";
            else if ("right.control".equals(lookup) || "right.ctrl".equals(lookup)) lookup = "RCONTROL";
            else if ("left.alt".equals(lookup)) lookup = "LMENU";
            else if ("right.alt".equals(lookup)) lookup = "RMENU";
            else if ("escape".equals(lookup) || "esc".equals(lookup)) lookup = "ESCAPE";
            else if ("enter".equals(lookup)) lookup = "RETURN";
            else lookup = lookup.replace(".", "").toUpperCase(Locale.ROOT);

            int code = Keyboard.getKeyIndex(lookup);
            if (code == 0)
                throw new LuaError("Invalid keyboard key: " + raw);
            String display = Keyboard.getKeyName(code);
            return new KeySpec(false, code, "key.keyboard." + raw, display);
        }

        private boolean isDown() {
            return mouse ? Mouse.isButtonDown(code) : code > 0 && Keyboard.isKeyDown(code);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof KeySpec))
                return false;
            KeySpec key = (KeySpec) other;
            return mouse == key.mouse && code == key.code;
        }

        @Override
        public int hashCode() {
            return (mouse ? 31 : 0) + code;
        }
    }

    private void installModelGlobals() {
        LuaTable models = new LuaTable();
        boolean first = true;
        LuaTable firstModel = new LuaTable();

        for (LegacyAvatarModel model : avatar.getModels()) {
            LuaTable modelTable = new LuaTable();
            modelTable.set("name", LuaValue.valueOf(model.getName()));
            modelTable.set("texture_width", LuaValue.valueOf(model.getTextureWidth()));
            modelTable.set("texture_height", LuaValue.valueOf(model.getTextureHeight()));

            for (LegacyAvatarModel.Node node : model.getOutliner())
                addModelNode(modelTable, node);

            models.set(model.getName(), modelTable);
            if (first) {
                firstModel = modelTable;
                first = false;
            }
        }

        globals.set("models", models);
        // Convenience alias for the first Blockbench model in a multi-model avatar.
        globals.set("model", firstModel);
    }

    private void addModelNode(LuaTable parent, LegacyAvatarModel.Node node) {
        if (node.isGroup()) {
            LegacyAvatarModel.Group group = node.getGroup();
            LuaTable part = new LuaTable();
            part.set("name", LuaValue.valueOf(group.getName()));
            part.set("uuid", LuaValue.valueOf(group.getId()));
            part.set("type", LuaValue.valueOf("GROUP"));
            part.set("visible", LuaValue.valueOf(group.isVisible()));
            part.set("origin", vectorTable(group.getOrigin()));
            part.set("rotation", vectorTable(group.getRotation()));
            attachModelPartApi(part, group.getId(), group.isVisible());
            for (LegacyAvatarModel.Node child : node.getChildren())
                addModelNode(part, child);
            parent.set(group.getName(), part);
            return;
        }

        LegacyAvatarModel.Element element = node.getElement();
        LuaTable part = new LuaTable();
        part.set("name", LuaValue.valueOf(element.getName()));
        part.set("uuid", LuaValue.valueOf(element.getId()));
        part.set("type", LuaValue.valueOf(element.getType().name()));
        part.set("visible", LuaValue.valueOf(element.isVisible()));
        part.set("from", vectorTable(element.getFrom()));
        part.set("to", vectorTable(element.getTo()));
        part.set("pivot", vectorTable(element.getPivot()));
        part.set("rotation", vectorTable(element.getRotation()));
        part.set("inflate", LuaValue.valueOf(element.getInflate()));
        attachModelPartApi(part, element.getId(), element.isVisible());
        parent.set(element.getName(), part);
    }

    private static LuaTable vectorTable(float[] values) {
        LuaTable table = new LuaTable();
        for (int i = 0; i < values.length; i++)
            table.set(i + 1, LuaValue.valueOf(values[i]));
        if (values.length > 0) table.set("x", LuaValue.valueOf(values[0]));
        if (values.length > 1) table.set("y", LuaValue.valueOf(values[1]));
        if (values.length > 2) table.set("z", LuaValue.valueOf(values[2]));
        if (values.length > 3) table.set("w", LuaValue.valueOf(values[3]));
        return table;
    }

    private void attachModelPartApi(final LuaTable part, String id, boolean initiallyVisible) {
        final ModelPartState state = new ModelPartState(initiallyVisible);
        if (id != null && !id.isEmpty())
            modelPartStates.put(id, state);

        part.set("pos", vectorTable(state.position));
        part.set("rot", vectorTable(state.rotation));
        part.set("scale", vectorTable(state.scale));

        part.set("setPos", vectorSetter(part, state.position, false, false, "pos"));
        part.set("setPosition", vectorSetter(part, state.position, false, false, "pos"));
        part.set("setRot", vectorSetter(part, state.rotation, false, false, "rot"));
        part.set("setRotation", vectorSetter(part, state.rotation, false, false, "rot"));
        part.set("setScale", vectorSetter(part, state.scale, true, true, "scale"));

        part.set("getPos", vectorGetter(state.position));
        part.set("getPosition", vectorGetter(state.position));
        part.set("getRot", vectorGetter(state.rotation));
        part.set("getRotation", vectorGetter(state.rotation));
        part.set("getScale", vectorGetter(state.scale));

        part.set("setVisible", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                int offset = args.arg1() == part ? 1 : 0;
                state.visible = args.arg(offset + 1).checkboolean();
                part.set("visible", LuaValue.valueOf(state.visible));
                return part;
            }
        });
        part.set("isVisible", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return LuaValue.valueOf(state.visible);
            }
        });
        part.set("reset", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                for (int i = 0; i < 3; i++) {
                    state.position[i] = 0f;
                    state.rotation[i] = 0f;
                    state.scale[i] = 1f;
                }
                state.visible = true;
                part.set("pos", vectorTable(state.position));
                part.set("rot", vectorTable(state.rotation));
                part.set("scale", vectorTable(state.scale));
                part.set("visible", LuaValue.TRUE);
                return part;
            }
        });
    }

    private VarArgFunction vectorSetter(final LuaTable part, final float[] target,
                                        final boolean uniformSingleValue, final boolean scaleValues,
                                        final String storageName) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                int offset = args.arg1() == part ? 1 : 0;
                LuaValue first = args.arg(offset + 1);
                if (first.istable()) {
                    LuaTable vector = first.checktable();
                    for (int i = 0; i < 3; i++) {
                        LuaValue component = vector.get(i + 1);
                        if (!component.isnil())
                            target[i] = component.checknumber().tofloat();
                    }
                } else if (uniformSingleValue && args.narg() - offset == 1) {
                    float value = first.checknumber().tofloat();
                    target[0] = value;
                    target[1] = value;
                    target[2] = value;
                } else {
                    for (int i = 0; i < 3; i++) {
                        LuaValue component = args.arg(offset + i + 1);
                        if (!component.isnil())
                            target[i] = component.checknumber().tofloat();
                    }
                }

                if (scaleValues) {
                    for (int i = 0; i < 3; i++)
                        if (Float.isNaN(target[i]) || Float.isInfinite(target[i]))
                            target[i] = 1f;
                }

                part.set(storageName, vectorTable(target));
                return part;
            }
        };
    }

    private VarArgFunction vectorGetter(final float[] target) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return vectorTable(target);
            }
        };
    }

    public boolean isModelPartVisible(String id) {
        ModelPartState state = modelPartStates.get(id);
        return state == null || state.visible;
    }

    public float[] getModelPartPosition(String id) {
        ModelPartState state = modelPartStates.get(id);
        return state == null ? new float[]{0f, 0f, 0f} : state.position.clone();
    }

    public float[] getModelPartRotation(String id) {
        ModelPartState state = modelPartStates.get(id);
        return state == null ? new float[]{0f, 0f, 0f} : state.rotation.clone();
    }

    public float[] getModelPartScale(String id) {
        ModelPartState state = modelPartStates.get(id);
        return state == null ? new float[]{1f, 1f, 1f} : state.scale.clone();
    }

    private static final class ModelPartState {
        private final float[] position = new float[]{0f, 0f, 0f};
        private final float[] rotation = new float[]{0f, 0f, 0f};
        private final float[] scale = new float[]{1f, 1f, 1f};
        private boolean visible;

        private ModelPartState(boolean visible) {
            this.visible = visible;
        }
    }


    private void installVanillaModelGlobals() {
        LuaTable vanillaModel = new LuaTable();
        for (String part : VANILLA_MODEL_PARTS)
            vanillaModel.set(part, createVanillaModelPart(part));
        vanillaModel.set("PLAYER", createVanillaModelPart("PLAYER"));
        globals.set("vanilla_model", vanillaModel);
    }

    private LuaTable createVanillaModelPart(final String name) {
        final LuaTable part = new LuaTable();
        part.set("name", LuaValue.valueOf(name));
        part.set("visible", LuaValue.TRUE);
        part.set("setVisible", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                if (args.narg() == 0)
                    throw new LuaError("vanilla_model." + name + ":setVisible expects a boolean");
                // Accept both Lua call styles: part:setVisible(false) and part.setVisible(false).
                boolean visible = args.arg(args.narg()).checkboolean();
                String partName = part.get("name").checkjstring();
                setVanillaModelPartVisibility(partName, visible);
                part.set("visible", LuaValue.valueOf(visible));
                return part;
            }
        });
        part.set("getVisible", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                String partName = part.get("name").checkjstring();
                if ("PLAYER".equals(partName)) {
                    for (String vanillaPart : VANILLA_MODEL_PARTS)
                        if (!isVanillaModelPartVisible(vanillaPart))
                            return LuaValue.FALSE;
                    return LuaValue.TRUE;
                }
                return LuaValue.valueOf(isVanillaModelPartVisible(partName));
            }
        });
        part.set("isVisible", part.get("getVisible"));
        return part;
    }

    private void setVanillaModelPartVisibility(String name, boolean visible) {
        if ("PLAYER".equals(name)) {
            for (String vanillaPart : VANILLA_MODEL_PARTS)
                vanillaModelVisibility.put(vanillaPart, visible);
        } else {
            vanillaModelVisibility.put(name, visible);
        }
    }

    public boolean isVanillaModelPartVisible(String name) {
        Boolean visible = vanillaModelVisibility.get(name);
        return visible == null || visible.booleanValue();
    }

    private void installAnimationGlobals() {
        LuaTable animationTable = new LuaTable();
        for (LegacyAvatarModel model : avatar.getModels()) {
            for (LegacyAvatarModel.Animation animation : model.getAnimations()) {
                String key = animation.getName();
                if (animations.containsKey(key))
                    key = model.getName() + "." + key;
                AnimationState state = new AnimationState(animation.getName(), animation.getLoop(), animation.getLength());
                animations.put(key, state);
                animationTable.set(key, createAnimationTable(state));
            }
        }
        globals.set("animations", animationTable);
    }

    private LuaTable createAnimationTable(final AnimationState state) {
        final LuaTable table = new LuaTable();
        table.set("name", LuaValue.valueOf(state.name));
        table.set("length", LuaValue.valueOf(state.length));
        table.set("loop", LuaValue.valueOf(state.loop));
        table.set("playing", LuaValue.FALSE);

        table.set("play", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                state.playing = true;
                state.time = 0f;
                state.direction = 1f;
                table.set("playing", LuaValue.TRUE);
                return table;
            }
        });
        table.set("stop", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                state.playing = false;
                table.set("playing", LuaValue.FALSE);
                return table;
            }
        });
        table.set("isPlaying", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(state.playing);
            }
        });
        table.set("getTime", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(state.time);
            }
        });
        table.set("setTime", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue value) {
                state.time = Math.max(0f, value.checknumber().tofloat());
                return table;
            }
        });
        table.set("setSpeed", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue value) {
                state.speed = value.checknumber().tofloat();
                return table;
            }
        });
        return table;
    }

    private void installEvents() {
        LuaTable eventRoot = new LuaTable();
        registerEvent(eventRoot, "INIT");
        registerEvent(eventRoot, "TICK");
        registerEvent(eventRoot, "WORLD_TICK");
        registerEvent(eventRoot, "RENDER");
        registerEvent(eventRoot, "RENDER_WORLD");
        globals.set("events", eventRoot);
    }

    private void registerEvent(LuaTable root, final String name) {
        final LegacyEvent event = new LegacyEvent(name);
        events.put(name, event);

        final LuaTable eventTable = new LuaTable();
        eventTable.set("name", LuaValue.valueOf(name));
        eventTable.set("register", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue callback = args.arg(args.narg());
                if (!callback.isfunction())
                    throw new LuaError("events." + name + ":register expects a function");
                event.register(callback.checkfunction());
                return eventTable;
            }
        });
        eventTable.set("remove", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue callback = args.arg(args.narg());
                if (callback.isfunction())
                    event.remove(callback.checkfunction());
                return eventTable;
            }
        });
        eventTable.set("clear", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                event.clear();
                return eventTable;
            }
        });
        root.set(name, eventTable);
    }

    private void installScriptFunctions() {
        globals.set("require", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue argument) {
                return requireScript(normalizeScriptName(argument.checkjstring()));
            }
        });

        globals.set("getScript", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue argument) {
                String key = normalizeScriptName(argument.checkjstring());
                String source = scripts.get(key);
                return source == null ? LuaValue.NIL : LuaValue.valueOf(source);
            }
        });

        globals.set("getScripts", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                LuaTable result = new LuaTable();
                for (Map.Entry<String, String> entry : scripts.entrySet())
                    result.set(entry.getKey(), LuaValue.valueOf(entry.getValue()));
                return result;
            }
        });
    }

    public boolean initialize() {
        ensureOpen();
        if (initialized)
            return true;

        try {
            for (String script : scripts.keySet())
                requireScript(script);
            fire("INIT");
            initialized = true;
            return true;
        } catch (Throwable error) {
            reportError("Avatar initialization failed", error);
            return false;
        }
    }

    public void tick() {
        if (closed || !initialized)
            return;

        for (AnimationState state : animations.values()) {
            if (!state.playing)
                continue;

            state.time += 0.05f * state.speed * state.direction;
            if (state.length <= 0f)
                continue;

            if ("loopback".equalsIgnoreCase(state.loop)) {
                if (state.direction > 0f && state.time >= state.length) {
                    state.time = state.length;
                    state.direction = -1f;
                } else if (state.direction < 0f && state.time <= 0f) {
                    state.time = 0f;
                    state.direction = 1f;
                }
            } else if ("loop".equalsIgnoreCase(state.loop)) {
                if (state.time >= state.length)
                    state.time %= state.length;
            } else if ("hold".equalsIgnoreCase(state.loop)) {
                if (state.time >= state.length) {
                    state.time = state.length;
                    state.playing = false;
                }
            } else if (state.time >= state.length) {
                state.time = state.length;
                state.playing = false;
            }
        }

        tickCount++;
        fire("TICK");
        updateKeybinds();
    }

    public void worldTick() {
        if (!closed && initialized)
            fire("WORLD_TICK");
    }

    public void render(float partialTick) {
        if (!closed && initialized)
            fire("RENDER", LuaValue.valueOf(partialTick));
    }

    public void renderWorld(float partialTick) {
        if (!closed && initialized)
            fire("RENDER_WORLD", LuaValue.valueOf(partialTick));
    }

    public LuaValue getGlobal(String name) {
        return globals.get(name);
    }

    public LegacyActionWheel getActionWheel() {
        return actionWheel;
    }

    public long getTickCount() {
        return tickCount;
    }

    public String getLastError() {
        return lastError;
    }

    public String resolveAnimationKey(String modelName, String animationName) {
        String qualified = modelName + "." + animationName;
        return animations.containsKey(qualified) ? qualified : animationName;
    }

    public boolean isAnimationPlaying(String key) {
        AnimationState state = animations.get(key);
        return state != null && state.playing;
    }

    public float getAnimationTime(String key) {
        AnimationState state = animations.get(key);
        return state == null ? 0f : state.time;
    }

    public boolean isInitialized() {
        return initialized;
    }

    private void fire(String name, LuaValue... arguments) {
        LegacyEvent event = events.get(name);
        if (event == null)
            return;
        event.fire(LuaValue.varargsOf(arguments));
    }

    private LuaValue requireScript(String name) {
        LuaValue cached = loadedScripts.get(name);
        if (cached != null)
            return cached;
        if (loadingScripts.contains(name))
            throw new LuaError("Circular require detected for " + name);

        String source = scripts.get(name);
        if (source == null)
            throw new LuaError("Script not found: " + name);

        loadingScripts.push(name);
        try {
            LuaValue chunk = globals.load(source, name);
            String directory = "";
            int dot = name.lastIndexOf('.');
            if (dot >= 0)
                directory = name.substring(0, dot);
            String fileName = dot >= 0 ? name.substring(dot + 1) : name;

            Varargs result = invoke(chunk.checkfunction(), LuaValue.varargsOf(new LuaValue[]{
                    LuaValue.valueOf(directory), LuaValue.valueOf(fileName)
            }));
            LuaValue value = result.narg() == 0 || result.arg1().isnil() ? LuaValue.TRUE : result.arg1();
            loadedScripts.put(name, value);
            return value;
        } finally {
            loadingScripts.pop();
        }
    }

    Varargs invoke(LuaFunction function, Varargs arguments) {
        final int[] remaining = new int[]{MAX_INSTRUCTIONS_PER_CALL};
        LuaFunction hook = new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                remaining[0] -= HOOK_INTERVAL;
                if (remaining[0] <= 0)
                    throw new LuaError("Figura script instruction limit exceeded");
                return LuaValue.NIL;
            }
        };

        setHookFunction.invoke(LuaValue.varargsOf(new LuaValue[]{
                hook, LuaValue.valueOf(""), LuaValue.valueOf(HOOK_INTERVAL)
        }));
        try {
            return function.invoke(arguments);
        } finally {
            setHookFunction.call(LuaValue.NIL);
        }
    }

    void reportError(String context, Throwable error) {
        lastError = context + ": " + (error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        FiguraLegacyMod.LOGGER.error(lastError, error);
    }

    private static String normalizeScriptName(String value) {
        String result = value.replace('\\', '.').replace('/', '.');
        while (result.startsWith("."))
            result = result.substring(1);
        if (result.toLowerCase().endsWith(".lua"))
            result = result.substring(0, result.length() - 4);
        return result;
    }

    private static LuaValue jsonToLua(JsonElement json) {
        if (json == null || json.isJsonNull())
            return LuaValue.NIL;
        if (json.isJsonPrimitive()) {
            JsonPrimitive primitive = json.getAsJsonPrimitive();
            if (primitive.isBoolean())
                return LuaValue.valueOf(primitive.getAsBoolean());
            if (primitive.isNumber())
                return LuaValue.valueOf(primitive.getAsDouble());
            return LuaValue.valueOf(primitive.getAsString());
        }
        if (json.isJsonArray()) {
            LuaTable table = new LuaTable();
            JsonArray array = json.getAsJsonArray();
            for (int i = 0; i < array.size(); i++)
                table.set(i + 1, jsonToLua(array.get(i)));
            return table;
        }
        if (json.isJsonObject()) {
            LuaTable table = new LuaTable();
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet())
                table.set(entry.getKey(), jsonToLua(entry.getValue()));
            return table;
        }
        return LuaValue.NIL;
    }

    private void ensureOpen() {
        if (closed)
            throw new IllegalStateException("Lua runtime is closed");
    }

    @Override
    public void close() {
        closed = true;
        initialized = false;
        for (LegacyEvent event : events.values())
            event.clear();
        events.clear();
        animations.clear();
        modelPartStates.clear();
        vanillaModelVisibility.clear();
        keybindStates.clear();
        loadedScripts.clear();
        loadingScripts.clear();
        globals.set("avatar", LuaValue.NIL);
        globals.set("models", LuaValue.NIL);
        globals.set("events", LuaValue.NIL);
        globals.set("animations", LuaValue.NIL);
        globals.set("vanilla_model", LuaValue.NIL);
        globals.set("player", LuaValue.NIL);
        globals.set("keybinds", LuaValue.NIL);
        globals.set("world", LuaValue.NIL);
        globals.set("action_wheel", LuaValue.NIL);
        globals.set("sounds", LuaValue.NIL);
        soundManager.close();
        actionWheel.close();
    }

    private final class LegacyEvent {
        private final String name;
        private final List<LuaFunction> callbacks = new ArrayList<LuaFunction>();

        private LegacyEvent(String name) {
            this.name = name;
        }

        private synchronized void register(LuaFunction callback) {
            if (!callbacks.contains(callback))
                callbacks.add(callback);
        }

        private synchronized void remove(LuaFunction callback) {
            callbacks.remove(callback);
        }

        private synchronized void clear() {
            callbacks.clear();
        }

        private void fire(Varargs arguments) {
            List<LuaFunction> snapshot;
            synchronized (this) {
                snapshot = new ArrayList<LuaFunction>(callbacks);
            }
            for (LuaFunction callback : snapshot) {
                try {
                    invoke(callback, arguments);
                } catch (Throwable error) {
                    reportError("events." + name + " callback failed", error);
                    remove(callback);
                }
            }
        }
    }

    private static final class AnimationState {
        private final String name;
        private final String loop;
        private final float length;
        private boolean playing;
        private float time;
        private float speed = 1f;
        private float direction = 1f;

        private AnimationState(String name, String loop, float length) {
            this.name = name;
            this.loop = loop;
            this.length = length;
        }
    }
}
