package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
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
    private static final int GRID = 8;
    private String guideAxis = null;

    public HudEditScreen() {
        super(Text.of("HUD EDITOR"));
    }

    protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, 0x99000000, 0x99000000);
        int ga = 6;
        for (int gx = 0; gx < this.width; gx += GRID) context.fill(gx, 0, gx + 1, this.height, VoidRender.withAlpha(VoidRender.ACCENT, ga));
        for (int gy = 0; gy < this.height; gy += GRID) context.fill(0, gy, this.width, gy + 1, VoidRender.withAlpha(VoidRender.ACCENT, ga));
        HudOverlay.getInstance().render(context);
        var textRenderer = this.client.textRenderer;
        for (String id : PANELS) {
            HudOverlay.Bounds b = HudOverlay.getInstance().getPanelBounds(id);
            if (b == null) continue;
            boolean hovered = mouseX >= b.x && mouseX <= b.x + b.width && mouseY >= b.y && mouseY <= b.y + b.height;
            boolean active = id.equals(dragging);
            int color = active ? VoidRender.ACCENT : hovered ? VoidRender.ACCENT_DIM : VoidRender.LINE;
            VoidRender.softFocusRing(context, b.x - 2, b.y - 2, b.width + 4, b.height + 4, 6,
                color, active ? 1f : hovered ? 0.7f : 0.35f);
            // OBSIDIAN_HAND Wave 1 (PULSE): 4-corner "drag handles" on the
            // bottom-right of hovered panels — small bracket glyphs that
            // signal "grab here to move". The active panel shows them on
            // all four corners.
            int handleColor = active ? VoidRender.ACCENT : VoidRender.ACCENT_DIM;
            int hx = b.x + b.width - 8, hy = b.y + b.height - 8;
            int hs = 5; // handle size in px
            // bottom-right bracket: ]]
            context.fill(hx, hy + hs, hx + hs, hy + hs + 1, handleColor);
            context.fill(hx + hs, hy, hx + hs + 1, hy + hs + 1, handleColor);
            if (active) {
                // active: also show TL brackets as anchor
                int tx = b.x + 3, ty = b.y + 3;
                context.fill(tx, ty + hs, tx + hs, ty + hs + 1, handleColor);
                context.fill(tx, ty, tx + 1, ty + hs + 1, handleColor);
            }
            int cx = b.x + b.width / 2, cy = b.y + b.height / 2;
            boolean guideV = Math.abs(cx - this.width / 2) <= GRID / 2;
            boolean guideH = Math.abs(cy - this.height / 2) <= GRID / 2;
            if (guideV) context.fill(this.width / 2, 0, this.width / 2 + 1, this.height, VoidRender.withAlpha(VoidRender.ACCENT, 90));
            if (guideH) context.fill(0, this.height / 2, this.width, this.height / 2 + 1, VoidRender.withAlpha(VoidRender.ACCENT, 90));
            if (guideV || guideH) guideAxis = (guideV ? "CENTER-X " : "") + (guideH ? "CENTER-Y" : "");
            else if (active) guideAxis = null;
        }
        if (dragging != null) {
            String hint = dragging + " - arrows 1px Ctrl+8px" + (guideAxis == null ? "" : " " + guideAxis);
            context.drawCenteredTextWithShadow(textRenderer, Text.of(hint), this.width / 2, this.height - 32, 0xFFF2F2F2);
        }
        float chip = VoidMotion.progress("hudedit:saved", 0L, 700L);
        if (chip > 0f && chip < 1f) {
            int dy = VoidMotion.fallOffsetY("hudedit:savedc", 0L, 250L, 8);
            String msg = "SAVED";
            int w = textRenderer.getWidth(msg) + 10;
            VoidRender.softFill(context, this.width / 2 - w / 2, this.height - 56 + dy, w, 14, 7, VoidRender.withAlpha(VoidRender.SURFACE, (int) (255 * (1f - chip))));
            context.drawCenteredTextWithShadow(textRenderer, msg, this.width / 2, this.height - 53 + dy, VoidRender.withAlpha(VoidRender.ACCENT, (int) (255 * (1f - chip))));
        }
        context.drawCenteredTextWithShadow(textRenderer, Text.of("drag panels - 8px snap - ESC to save & exit"), this.width / 2, this.height - 16, VoidRender.TEXT_3);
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
            int newX = ((int) mouseX - dragOffsetX + GRID / 2) / GRID * GRID;
            int newY = ((int) mouseY - dragOffsetY + GRID / 2) / GRID * GRID;
            HudOverlay.getInstance().setPanelPosition(dragging, newX, newY, this.width, this.height);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (dragging != null) {
            int step = (modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0 ? GRID : 1;
            HudOverlay.Bounds b = HudOverlay.getInstance().getPanelBounds(dragging);
            if (b != null) {
                int nx = b.x, ny = b.y;
                if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT) nx -= step;
                else if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) nx += step;
                else if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_UP) ny -= step;
                else if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN) ny += step;
                else return super.keyPressed(keyCode, scanCode, modifiers);
                HudOverlay.getInstance().setPanelPosition(dragging, nx, ny, this.width, this.height);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && dragging != null) {
            VoidMotion.restart("hudedit:saved");
            VoidMotion.restart("hudedit:savedc");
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
