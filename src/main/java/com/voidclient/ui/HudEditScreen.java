package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * HUD edit screen (Phase 1.4 - draggable HUD).
 * Renders the live HUD and lets the user drag each panel anywhere
 * on screen. Positions are saved on close.
 */
public class HudEditScreen extends VoidScreen {

    private String dragging = null;
    private int dragOffsetX;
    private int dragOffsetY;

    private static final String[] PANELS = {"modules", "stats", "session"};

    public HudEditScreen() {
        super(Text.of("\u00a75\u00a7l[VOID] \u00a7fHUD Editor"));
    }

        protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        // Render background dim so panels stand out
        context.fillGradient(0, 0, this.width, this.height, 0x66000000, 0x66000000);

        // Render live HUD underneath cursor
        HudOverlay.getInstance().render(context);

        // Draw outlines around panels
        var textRenderer = this.client.textRenderer;

        for (String id : PANELS) {
            HudOverlay.Bounds b = HudOverlay.getInstance().getPanelBounds(id);
            if (b == null) continue;

            boolean hovered = mouseX >= b.x && mouseX <= b.x + b.width
                && mouseY >= b.y && mouseY <= b.y + b.height;
            boolean active = id.equals(dragging);

            int color = active ? 0xFF00FF00 : (hovered ? 0xFFFFFF00 : 0xFFAA00AA);
            context.drawBorder(b.x - 2, b.y - 2, b.width + 4, b.height + 4, color);
        }

        // Hint text
        context.drawCenteredTextWithShadow(textRenderer,
            Text.of("Drag panels to move them \u00a78| \u00a77ESC to save & exit"),
            this.width / 2, this.height - 20, 0xFFFFFF);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = PANELS.length - 1; i >= 0; i--) {
                String id = PANELS[i];
                HudOverlay.Bounds b = HudOverlay.getInstance().getPanelBounds(id);
                if (b == null) continue;

                if (mouseX >= b.x && mouseX <= b.x + b.width
                    && mouseY >= b.y && mouseY <= b.y + b.height) {
                    dragging = id;
                    dragOffsetX = (int) mouseX - b.x;
                    dragOffsetY = (int) mouseY - b.y;
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging != null && button == 0) {
            int newX = (int) mouseX - dragOffsetX;
            int newY = (int) mouseY - dragOffsetY;
            HudOverlay.getInstance().setPanelPosition(dragging, newX, newY,
                this.width, this.height);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && dragging != null) {
            dragging = null;
            HudOverlay.getInstance().savePositions();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void close() {
        HudOverlay.getInstance().savePositions();
        VoidClientMod.getInstance().getConfig().save();
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
