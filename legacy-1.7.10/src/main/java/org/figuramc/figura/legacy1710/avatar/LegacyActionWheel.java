package org.figuramc.figura.legacy1710.avatar;

import org.luaj.vm2.*;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.ZeroArgFunction;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-avatar implementation of Figura's action wheel Lua surface.
 *
 * The renderer is intentionally kept separate so the same page/action state
 * can be exercised by unit tests without a live Minecraft client.
 */
public final class LegacyActionWheel implements AutoCloseable {
    private static final int MAX_ACTION_INDEX = 4096;

    private final LegacyLuaRuntime runtime;
    private final LuaTable api;
    private final Map<String, WheelPage> pages = new LinkedHashMap<String, WheelPage>();
    private final Map<LuaTable, WheelPage> pageLookup = new java.util.IdentityHashMap<LuaTable, WheelPage>();
    private final Map<LuaTable, WheelAction> actionLookup = new java.util.IdentityHashMap<LuaTable, WheelAction>();
    private WheelPage currentPage;
    private int selected = -1;
    private boolean enabled = true;
    private boolean closed;

    public LegacyActionWheel(LegacyLuaRuntime runtime, Globals globals) {
        this.runtime = runtime;
        this.api = new LuaTable();
        installApi();
        globals.set("action_wheel", api);
    }

    private void installApi() {
        api.set("newAction", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return createAction().table;
            }
        });
        api.set("newPage", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue title = argument(args, api, 1);
                WheelPage page = createPage(title.isnil() ? null : title.checkjstring());
                return page.table;
            }
        });
        api.set("setPage", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue value = argument(args, api, 1);
                setPage(value);
                return api;
            }
        });
        api.set("getPage", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue title = argument(args, api, 1);
                if (title.isnil()) {
                    LuaTable result = new LuaTable();
                    int index = 1;
                    for (WheelPage page : pages.values())
                        result.set(index++, page.table);
                    return result;
                }
                WheelPage page = pages.get(title.checkjstring());
                return page == null ? LuaValue.NIL : page.table;
            }
        });
        api.set("getCurrentPage", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return currentPage == null ? LuaValue.NIL : currentPage.table;
            }
        });
        api.set("isEnabled", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(isEnabled());
            }
        });
        api.set("setEnabled", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                enabled = argument(args, api, 1).checkboolean();
                if (!enabled)
                    selected = -1;
                return api;
            }
        });
        api.set("getSelected", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(selected < 0 ? 0 : selected + 1);
            }
        });
        api.set("getSelectedAction", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                WheelAction action = getActionAt(selected);
                return action == null ? LuaValue.NIL : action.table;
            }
        });
        api.set("execute", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue indexValue = argument(args, api, 1);
                LuaValue rightValue = argument(args, api, 2);
                int index = indexValue.isnil() ? selected + 1 : indexValue.checkint();
                if (index < 1 || index > 8)
                    throw new LuaError("action_wheel index must be between 1 and 8");
                executeAction(index, !rightValue.isnil() && rightValue.checkboolean());
                return api;
            }
        });
        api.set("leftClick", LuaValue.NIL);
        api.set("rightClick", LuaValue.NIL);
        api.set("scroll", LuaValue.NIL);
    }

    private WheelPage createPage(String title) {
        WheelPage page = new WheelPage(title);
        if (title != null)
            pages.put(title, page);
        pageLookup.put(page.table, page);
        return page;
    }

    private WheelAction createAction() {
        WheelAction action = new WheelAction();
        actionLookup.put(action.table, action);
        return action;
    }

    private void setPage(LuaValue value) {
        if (value.isnil()) {
            currentPage = null;
            selected = -1;
            return;
        }

        WheelPage page;
        if (value.isstring()) {
            page = pages.get(value.checkjstring());
            if (page == null)
                throw new LuaError("Action wheel page not found: " + value.checkjstring());
        } else if (value.istable()) {
            page = pageLookup.get(value.checktable());
            if (page == null)
                throw new LuaError("Invalid action wheel page");
        } else {
            throw new LuaError("action_wheel.setPage expects a page, page title, or nil");
        }

        currentPage = page;
        if (!page.keepSlots)
            page.slotsShift = 0;
        selected = -1;
    }

    public boolean isEnabled() {
        return !closed && enabled && currentPage != null;
    }

    public int getSelected() {
        return selected;
    }

    public String getCurrentPageTitle() {
        return currentPage == null || currentPage.title == null ? "" : currentPage.title;
    }

    public void setSelected(int index) {
        if (!isEnabled() || index < -1 || index > 7)
            selected = -1;
        else
            selected = index;
    }

    public String getSlotTitle(int slot) {
        WheelAction action = getActionAt(slot);
        if (action == null)
            return "";
        String title = action.getTitle();
        return title == null ? "" : title;
    }

    public boolean isSlotToggled(int slot) {
        WheelAction action = getActionAt(slot);
        return action != null && action.toggled;
    }

    public ItemStack getSlotItem(int slot, boolean hovered) {
        WheelAction action = getActionAt(slot);
        if (action == null)
            return null;
        if (hovered && action.hoverItem != null)
            return action.hoverItem;
        if (action.toggled && action.toggleItem != null)
            return action.toggleItem;
        return action.item;
    }

    public int getSlotColor(int slot, boolean hovered) {
        WheelAction action = getActionAt(slot);
        if (action == null)
            return 0xFF777777;
        float[] color = hovered && action.hoverColor != null ? action.hoverColor
                : action.toggled && action.toggleColor != null ? action.toggleColor : action.color;
        if (color == null)
            color = hovered ? new float[]{1f, 1f, 1f} : action.toggled
                    ? new float[]{0f, 1f, 0f} : new float[]{0.55f, 0.62f, 0.72f};
        int red = toColorComponent(color[0]);
        int green = toColorComponent(color[1]);
        int blue = toColorComponent(color[2]);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int toColorComponent(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value))
            value = 0f;
        return Math.max(0, Math.min(255, Math.round(value * 255f)));
    }

    private WheelAction getActionAt(int index) {
        if (currentPage == null || index < 0 || index > 7)
            return null;
        return currentPage.actions.get(index + currentPage.slotsShift * 8);
    }

    public boolean executeAction(int oneBasedIndex, boolean rightClick) {
        if (!isEnabled() || oneBasedIndex < 1 || oneBasedIndex > 8)
            return false;

        WheelAction action = getActionAt(oneBasedIndex - 1);
        boolean executed = false;

        LuaValue callback = api.get(rightClick ? "rightClick" : "leftClick");
        if (callback.isfunction())
            executed |= runCallback(callback.checkfunction(), LuaValue.valueOf(runtime.getTickCount()), action == null ? LuaValue.NIL : action.table);

        if (action == null)
            return executed;

        callback = action.table.get(rightClick ? "rightClick" : "leftClick");
        if (callback.isfunction())
            executed |= runCallback(callback.checkfunction(), LuaValue.valueOf(runtime.getTickCount()), action.table);

        if (!rightClick) {
            LuaValue toggleCallback = action.table.get(action.toggled ? "untoggle" : "toggle");
            if (toggleCallback.isfunction()) {
                action.toggled = !action.toggled;
                executed |= runCallback(toggleCallback.checkfunction(),
                        LuaValue.valueOf(runtime.getTickCount()),
                        LuaValue.valueOf(action.toggled),
                        action.table);
            }
        }

        return executed;
    }

    public boolean scroll(int delta) {
        if (!isEnabled() || delta == 0)
            return false;

        LuaValue wheelCallback = api.get("scroll");
        if (wheelCallback.isfunction()
                && runCallback(wheelCallback.checkfunction(), LuaValue.valueOf(runtime.getTickCount()),
                LuaValue.valueOf(delta)))
            return true;

        WheelAction action = getActionAt(selected);
        if (action != null) {
            LuaValue callback = action.table.get("scroll");
            if (callback.isfunction()) {
                runCallback(callback.checkfunction(), LuaValue.valueOf(runtime.getTickCount()),
                        LuaValue.valueOf(delta), action.table);
                return true;
            }
        }

        currentPage.setSlotsShiftInternal(currentPage.slotsShift + (delta < 0 ? 1 : -1));
        return true;
    }

    private boolean runCallback(LuaFunction callback, LuaValue... args) {
        try {
            Varargs result = runtime.invoke(callback, LuaValue.varargsOf(args));
            return result.narg() > 0 && result.arg1().isboolean() && result.arg1().checkboolean();
        } catch (Throwable error) {
            runtime.reportError("action_wheel callback failed", error);
            return false;
        }
    }

    @Override
    public void close() {
        closed = true;
        selected = -1;
        currentPage = null;
        pages.clear();
        pageLookup.clear();
        actionLookup.clear();
    }

    private static LuaValue argument(Varargs args, LuaTable self, int index) {
        int offset = args.arg1() == self ? 1 : 0;
        return args.arg(offset + index);
    }

    private static LuaValue methodResult(LuaTable table) {
        return table;
    }

    private static ItemStack parseItemStack(LuaValue value, String property) {
        if (value.isnil())
            return null;

        String itemName;
        int count = 1;
        int metadata = 0;
        if (value.isstring()) {
            itemName = value.checkjstring();
        } else if (value.istable()) {
            LuaTable item = value.checktable();
            LuaValue id = item.get("id");
            if (id.isnil())
                id = item.get("name");
            if (!id.isstring())
                throw new LuaError(property + " expects a registry id or item table with id/name");
            itemName = id.checkjstring();
            LuaValue countValue = item.get("count");
            LuaValue metadataValue = item.get("meta");
            if (countValue.isnumber())
                count = countValue.checkint();
            if (metadataValue.isnumber())
                metadata = metadataValue.checkint();
        } else {
            throw new LuaError(property + " expects an item id string or item table");
        }

        if (itemName.trim().isEmpty())
            throw new LuaError(property + " item id cannot be empty");
        if (count < 1 || count > 64)
            throw new LuaError(property + " item count must be between 1 and 64");
        if (metadata < 0)
            throw new LuaError(property + " item metadata cannot be negative");

        ItemStack stack = GameRegistry.makeItemStack(itemName, metadata, count, null);
        if (stack == null)
            throw new LuaError("Unknown " + property + " item: " + itemName);
        return stack;
    }

    private static float[] parseColor(Varargs args, LuaTable self) {
        LuaValue first = argument(args, self, 1);
        if (first.istable()) {
            LuaTable table = first.checktable();
            return new float[]{
                    vectorComponent(table, "x", 1),
                    vectorComponent(table, "y", 2),
                    vectorComponent(table, "z", 3)
            };
        }
        float red = first.checknumber().tofloat();
        float green = argument(args, self, 2).checknumber().tofloat();
        float blue = argument(args, self, 3).checknumber().tofloat();
        return new float[]{red, green, blue};
    }

    private static float vectorComponent(LuaTable table, String name, int index) {
        LuaValue value = table.get(name);
        if (!value.isnumber())
            value = table.get(index);
        return value.checknumber().tofloat();
    }

    private static LuaTable colorTable(float[] color) {
        LuaTable table = new LuaTable();
        table.set(1, LuaValue.valueOf(color[0]));
        table.set(2, LuaValue.valueOf(color[1]));
        table.set(3, LuaValue.valueOf(color[2]));
        table.set("x", LuaValue.valueOf(color[0]));
        table.set("y", LuaValue.valueOf(color[1]));
        table.set("z", LuaValue.valueOf(color[2]));
        return table;
    }

    private final class WheelPage {
        private final String title;
        private final Map<Integer, WheelAction> actions = new LinkedHashMap<Integer, WheelAction>();
        private final LuaTable table = new LuaTable();
        private int slotsShift;
        private boolean keepSlots;

        private WheelPage(String title) {
            this.title = title;
            installPageMethods();
        }

        private int firstFree() {
            int index = 0;
            while (actions.containsKey(index))
                index++;
            return index;
        }

        private int checkIndex(LuaValue value) {
            if (value.isnil())
                return firstFree();
            int index = value.checkint() - 1;
            if (index < 0 || index >= MAX_ACTION_INDEX)
                throw new LuaError("action wheel page index must be between 1 and " + MAX_ACTION_INDEX);
            return index;
        }

        private int groupCount() {
            int max = 0;
            for (Integer index : actions.keySet())
                max = Math.max(max, index);
            return max / 8 + 1;
        }

        private void setSlotsShiftInternal(int shift) {
            slotsShift = Math.max(0, Math.min(shift, groupCount() - 1));
        }

        private Action[] slots(int shift) {
            Action[] result = new Action[8];
            for (int i = 0; i < 8; i++) {
                WheelAction action = actions.get(i + shift * 8);
                result[i] = action == null ? null : new Action(action);
            }
            return result;
        }

        private void installPageMethods() {
            table.set("keepSlots", LuaValue.FALSE);
            table.set("shouldKeepSlots", new ZeroArgFunction() {
                @Override public LuaValue call() { return LuaValue.valueOf(keepSlots); }
            });
            table.set("setKeepSlots", pageMethod(new PageOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    keepSlots = argument(args, table, 1).checkboolean();
                    table.set("keepSlots", LuaValue.valueOf(keepSlots));
                    return table;
                }
            }));
            table.set("getTitle", new ZeroArgFunction() {
                @Override public LuaValue call() { return title == null ? LuaValue.NIL : LuaValue.valueOf(title); }
            });
            table.set("newAction", pageMethod(new PageOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    int index = checkIndex(argument(args, table, 1));
                    WheelAction action = createAction();
                    actions.put(index, action);
                    return action.table;
                }
            }));
            table.set("getAction", pageMethod(new PageOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    int index = checkIndex(argument(args, table, 1));
                    WheelAction action = actions.get(index);
                    return action == null ? LuaValue.NIL : action.table;
                }
            }));
            table.set("setAction", pageMethod(new PageOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    LuaValue indexValue = argument(args, table, 1);
                    LuaValue actionValue = argument(args, table, 2);
                    int index = indexValue.isnil() || indexValue.checkint() == -1
                            ? firstFree() : checkIndex(indexValue);
                    WheelAction action = actionLookup.get(actionValue.checktable());
                    if (action == null)
                        throw new LuaError("page:setAction expects an action created by this avatar");
                    actions.put(index, action);
                    return table;
                }
            }));
            table.set("action", table.get("setAction"));
            table.set("getSlotsShift", new ZeroArgFunction() {
                @Override public LuaValue call() { return LuaValue.valueOf(slotsShift + 1); }
            });
            table.set("setSlotsShift", pageMethod(new PageOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    int shift = argument(args, table, 1).checkint();
                    if (shift < 1)
                        throw new LuaError("slots shift must be greater than 0");
                    setSlotsShiftInternal(shift - 1);
                    return table;
                }
            }));
            table.set("slotsShift", table.get("setSlotsShift"));
            table.set("getActions", pageMethod(new PageOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    LuaValue shiftValue = argument(args, table, 1);
                    LuaTable result = new LuaTable();
                    if (!shiftValue.isnil()) {
                        int shift = shiftValue.checkint();
                        if (shift < 1)
                            throw new LuaError("shift must be greater than 0");
                        Action[] current = slots(shift - 1);
                        for (int i = 0; i < current.length; i++)
                            if (current[i] != null)
                                result.set(i + 1, current[i].action.table);
                    } else {
                        for (Map.Entry<Integer, WheelAction> entry : actions.entrySet())
                            result.set(entry.getKey() + 1, entry.getValue().table);
                    }
                    return result;
                }
            }));
        }

        private LuaFunction pageMethod(final PageOperation operation) {
            return new VarArgFunction() {
                @Override public Varargs invoke(Varargs args) {
                    return operation.invoke(args);
                }
            };
        }
    }

    private interface PageOperation {
        LuaValue invoke(Varargs args);
    }

    private final class WheelAction {
        private final LuaTable table = new LuaTable();
        private String title;
        private String toggleTitle;
        private float[] color;
        private float[] hoverColor;
        private float[] toggleColor;
        private ItemStack item;
        private ItemStack hoverItem;
        private ItemStack toggleItem;
        private boolean toggled;

        private WheelAction() {
            installActionMethods();
        }

        private String getTitle() {
            return toggled && toggleTitle != null ? toggleTitle : title;
        }

        private LuaFunction actionMethod(final ActionOperation operation) {
            return new VarArgFunction() {
                @Override public Varargs invoke(Varargs args) {
                    return operation.invoke(args);
                }
            };
        }

        private void installActionMethods() {
            table.set("setTitle", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    LuaValue value = argument(args, table, 1);
                    title = value.isnil() ? null : value.checkjstring();
                    return table;
                }
            }));
            table.set("title", table.get("setTitle"));
            table.set("getTitle", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    String value = getTitle();
                    return value == null ? LuaValue.NIL : LuaValue.valueOf(value);
                }
            }));
            table.set("setToggleTitle", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    LuaValue value = argument(args, table, 1);
                    toggleTitle = value.isnil() ? null : value.checkjstring();
                    return table;
                }
            }));
            table.set("toggleTitle", table.get("setToggleTitle"));
            table.set("setColor", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    color = parseColor(args, table);
                    return table;
                }
            }));
            table.set("color", table.get("setColor"));
            table.set("getColor", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    return color == null ? LuaValue.NIL : colorTable(color);
                }
            }));
            table.set("setHoverColor", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    hoverColor = parseColor(args, table);
                    return table;
                }
            }));
            table.set("hoverColor", table.get("setHoverColor"));
            table.set("setToggleColor", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    toggleColor = parseColor(args, table);
                    return table;
                }
            }));
            table.set("toggleColor", table.get("setToggleColor"));
            table.set("setToggled", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    toggled = argument(args, table, 1).checkboolean();
                    return table;
                }
            }));
            table.set("toggled", table.get("setToggled"));
            table.set("isToggled", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    return LuaValue.valueOf(toggled);
                }
            }));
            table.set("setOnLeftClick", callbackSetter("leftClick"));
            table.set("onLeftClick", table.get("setOnLeftClick"));
            table.set("setOnRightClick", callbackSetter("rightClick"));
            table.set("onRightClick", table.get("setOnRightClick"));
            table.set("setOnToggle", callbackSetter("toggle"));
            table.set("onToggle", table.get("setOnToggle"));
            table.set("setOnUntoggle", callbackSetter("untoggle"));
            table.set("onUntoggle", table.get("setOnUntoggle"));
            table.set("setOnScroll", callbackSetter("scroll"));
            table.set("onScroll", table.get("setOnScroll"));
            table.set("setItem", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    item = parseItemStack(argument(args, table, 1), "item");
                    return table;
                }
            }));
            table.set("item", table.get("setItem"));
            table.set("setHoverItem", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    hoverItem = parseItemStack(argument(args, table, 1), "hoverItem");
                    return table;
                }
            }));
            table.set("hoverItem", table.get("setHoverItem"));
            table.set("setToggleItem", actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    toggleItem = parseItemStack(argument(args, table, 1), "toggleItem");
                    return table;
                }
            }));
            table.set("toggleItem", table.get("setToggleItem"));
        }

        private LuaFunction callbackSetter(final String field) {
            return actionMethod(new ActionOperation() {
                @Override public LuaValue invoke(Varargs args) {
                    LuaValue callback = argument(args, table, 1);
                    if (!callback.isnil() && !callback.isfunction())
                        throw new LuaError("action callback must be a function or nil");
                    table.set(field, callback);
                    return table;
                }
            });
        }
    }

    private interface ActionOperation {
        LuaValue invoke(Varargs args);
    }

    private static final class Action {
        private final WheelAction action;
        private Action(WheelAction action) { this.action = action; }
    }
}
