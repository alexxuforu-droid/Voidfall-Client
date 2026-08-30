package com.voidclient.ui;

import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Batch 6: F1 keybind help overlay. Lists every default Voidfall hotkey
 * in a compact modal that closes with ESC.
 */
public class KeybindHelpScreen extends VoidScreen {

    private static final int PANEL_W = 380;
    private static final int PANEL_H = 280;
    private static final int PADDING = 12;

    private final List<String[]> rows = new ArrayList<>();

    public KeybindHelpScreen() {
        super(Text.of("Keybind Help"));
        rows.add(new String[]{"RSHIFT",   "Open main UI"});
        rows.add(new String[]{";",         "Open AI chat overlay"});
        rows.add(new String[]{"B",         "Toggle browser"});
        rows.add(new String[]{"X",         "Close browser"});
        rows.add(new String[]{"G",         "Cycle browser quality"});
        rows.add(new String[]{"H",         "Toggle HUD"});
        rows.add(new String[]{"O",         "Toggle palette / NPC"});
        rows.add(new String[]{"J",         "Quick start / stop first module"});
        rows.add(new String[]{"K",         "Emergency stop all modules"});
        rows.add(new String[]{"P",         "Pause / resume all modules"});
        rows.add(new String[]{"F1",        "This help overlay"});
        rows.add(new String[]{"/voidfall hud", "Open draggable HUD editor"});
        rows.add(new String[]{"/voidfall ai doctor", "Run AI diagnostic"});
        rows.add(new String[]{"/voidfall ai models", "List installed Ollama models"});
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;
        VoidRender.softPanel(context, x, y, PANEL_W, PANEL_H, 10,
            VoidRender.withAlpha(VoidRender.SURFACE, 235),
            VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.30f));
        VoidRender.softFocusRing(context, x - 1, y - 1, PANEL_W + 2, PANEL_H + 2, 11,
            VoidRender.ACCENT, 1.0f);

        context.drawTextWithShadow(textRenderer, "§l§bVOIDFALL KEYBINDS",
            x + PADDING, y + 10, VoidRender.TEXT);
        context.drawTextWithShadow(textRenderer, "§7Press ESC to close",
            x + PANEL_W - PADDING - textRenderer.getWidth("Press ESC to close"),
            y + 10, VoidRender.TEXT_3);

        int rowY = y + 30;
        int rowH = 14;
        for (int i = 0; i < rows.size(); i++) {
            String[] row = rows.get(i);
            // alternating soft row tint
            if (i % 2 == 0) {
                context.fill(x + PADDING, rowY, x + PANEL_W - PADDING, rowY + rowH - 1,
                    VoidRender.withAlpha(VoidRender.BG, 90));
            }
            context.drawTextWithShadow(textRenderer, "§b" + row[0], x + PADDING + 2, rowY + 2, VoidRender.TEXT);
            context.drawTextWithShadow(textRenderer, "§f" + row[1], x + PADDING + 90, rowY + 2, VoidRender.TEXT);
            rowY += rowH;
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) { // ESC
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}