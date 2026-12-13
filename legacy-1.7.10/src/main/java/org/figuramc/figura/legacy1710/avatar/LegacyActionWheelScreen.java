package org.figuramc.figura.legacy1710.avatar;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Lightweight radial action-wheel screen for the 1.7.10 client.
 * It intentionally does not pause singleplayer and uses only vanilla GUI
 * primitives so the core wheel remains independent from custom textures.
 */
public final class LegacyActionWheelScreen extends GuiScreen {
    private static final double RING_RADIUS = 88d;
    private static final int SLOT_WIDTH = 92;
    private static final int SLOT_HEIGHT = 28;
    private static final RenderItem ITEM_RENDERER = new RenderItem();
    private final LegacyActionWheel wheel;

    public LegacyActionWheelScreen(LegacyActionWheel wheel) {
        this.wheel = wheel;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        int centerX = width / 2;
        int centerY = height / 2;
        int hovered = getHoveredSlot(mouseX, mouseY);
        wheel.setSelected(hovered);

        drawRect(centerX - 56, centerY - 56, centerX + 56, centerY + 56, 0xD9141B24);

        for (int i = 0; i < 8; i++) {
            double angle = -Math.PI / 2d + Math.PI * 2d * i / 8d;
            int x = centerX + (int) Math.round(Math.cos(angle) * RING_RADIUS);
            int y = centerY + (int) Math.round(Math.sin(angle) * RING_RADIUS);
            boolean selected = i == hovered;

            int left = x - SLOT_WIDTH / 2;
            int top = y - SLOT_HEIGHT / 2;
            int right = left + SLOT_WIDTH;
            int bottom = top + SLOT_HEIGHT;

            drawRect(left - 2, top - 2, right + 2, bottom + 2,
                    selected ? 0xFFFFFFFF : 0xAA05080C);
            drawRect(left, top, right, bottom, wheel.getSlotColor(i, selected));

            ItemStack item = wheel.getSlotItem(i, selected);
            int textCenterX = x;
            int textMaxWidth = SLOT_WIDTH - 8;
            if (item != null) {
                RenderHelper.enableGUIStandardItemLighting();
                ITEM_RENDERER.renderItemAndEffectIntoGUI(fontRendererObj,
                        mc.getTextureManager(), item, left + 4, top + 6);
                RenderHelper.disableStandardItemLighting();
                textCenterX += 9;
                textMaxWidth -= 22;
            }

            String title = wheel.getSlotTitle(i);
            if (title == null || title.trim().isEmpty())
                title = "—";
            if (fontRendererObj.getStringWidth(title) > textMaxWidth) {
                while (title.length() > 1
                        && fontRendererObj.getStringWidth(title + "...") > textMaxWidth)
                    title = title.substring(0, title.length() - 1);
                title += "...";
            }
            drawCenteredString(fontRendererObj, title, textCenterX, y - 4, 0xFFFFFFFF);
        }

        String pageTitle = wheel.getCurrentPageTitle();
        drawCenteredString(fontRendererObj, pageTitle.isEmpty()
                        ? I18n.format("gui.figura.action_wheel") : pageTitle,
                centerX, centerY - 4, 0xFFFFFFFF);
        drawCenteredString(fontRendererObj, I18n.format("gui.figura.action_wheel.hint"),
                centerX, centerY + 20, 0xFFB7C0CC);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int getHoveredSlot(int mouseX, int mouseY) {
        double dx = mouseX - width / 2d;
        double dy = mouseY - height / 2d;
        double distance = Math.sqrt(dx * dx + dy * dy);
        if (distance < 32d || distance > RING_RADIUS + SLOT_WIDTH * 0.65d)
            return -1;

        double degrees = Math.toDegrees(Math.atan2(dy, dx)) + 90d;
        while (degrees < 0d)
            degrees += 360d;
        while (degrees >= 360d)
            degrees -= 360d;
        return ((int) Math.floor((degrees + 22.5d) / 45d)) & 7;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        int selected = getHoveredSlot(mouseX, mouseY);
        wheel.setSelected(selected);
        if (selected >= 0) {
            wheel.executeAction(selected + 1, button == 1);
            mc.displayGuiScreen(null);
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (delta != 0)
            wheel.scroll(delta > 0 ? 1 : -1);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1 || keyCode == Keyboard.KEY_B) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void onGuiClosed() {
        wheel.setSelected(-1);
        super.onGuiClosed();
    }
}
