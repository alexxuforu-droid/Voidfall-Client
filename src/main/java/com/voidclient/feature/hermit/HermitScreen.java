package com.voidclient.feature.hermit;

import com.voidclient.ui.VoidScreen;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * BLACK_MILK Feature 10 (HERMIT) — the session HUD chip + status screen.
 *
 * <p>A small persistent chip while a hermit session runs: elapsed
 * time, virtual placements, and a pulsing HERMIT tag so the player
 * always knows they're in the sandbox. ESC-visible detail card.</p>
 */
public class HermitScreen extends VoidScreen {

    public HermitScreen() {
        super(Text.of("Hermit"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xB8000000);
        VoidRender.voidBackdrop(ctx, this.width, this.height);
        var tr = this.textRenderer;

        int cx = this.width / 2;
        int y = 60;

        ctx.drawCenteredTextWithShadow(tr, Text.of("§l§bHERMIT MODE"), cx, y, VoidRender.TEXT);
        y += 24;
        String status = HermitManager.status();
        // Word-wrap simple: split on 46-char lines.
        for (String line : wrap(status, 46)) {
            ctx.drawCenteredTextWithShadow(tr, Text.of("§7" + line), cx, y, VoidRender.TEXT_2);
            y += 16;
        }

        y += 20;
        ctx.drawCenteredTextWithShadow(tr,
            Text.of("§fEverything you do here is virtual. Exit restores your"), cx, y, VoidRender.TEXT);
        y += 14;
        ctx.drawCenteredTextWithShadow(tr,
            Text.of("§finventory, position, and vitals exactly as they were."), cx, y, VoidRender.TEXT);
        y += 28;
        ctx.drawCenteredTextWithShadow(tr,
            Text.of("§7/voidfall hermit exit   ·   ESC close"), cx, y, VoidRender.TEXT_3);
    }

    private static java.util.List<String> wrap(String s, int width) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            if (cur.length() + word.length() + 1 > width && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder();
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
}