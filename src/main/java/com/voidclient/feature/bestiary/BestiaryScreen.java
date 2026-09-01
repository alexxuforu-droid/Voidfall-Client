package com.voidclient.feature.bestiary;

import com.voidclient.core.VoidFormat;
import com.voidclient.ui.VoidScreen;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.List;

/**
 * BLACK_MILK Feature 2 (BESTIARY) — the encyclopedia screen.
 *
 * <p>Grid of every mob the player has ever encountered; click an entry
 * for the detail view (first-seen date, encounters, kills, last-seen
 * position + biome). ESC backs out of the detail view first, then
 * closes the screen.</p>
 */
public class BestiaryScreen extends VoidScreen {

    private static final int GRID_COLS = 6;
    private static final int CELL_W = 62, CELL_H = 52, CELL_GAP = 6;
    private static final int PADDING = 20;

    private final List<Bestiary.MobEntry> entries;
    private int selected = -1; // index into entries; -1 = grid view
    private int scroll;

    public BestiaryScreen() {
        super(Text.of("Bestiary"));
        this.entries = Bestiary.sorted();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Dim + backdrop
        ctx.fill(0, 0, this.width, this.height, 0xB8000000);
        VoidRender.voidBackdrop(ctx, this.width, this.height);

        var tr = this.textRenderer;

        // Header
        String title = selected < 0 ? "BESTIARY" : "< BACK";
        ctx.drawTextWithShadow(tr, "§l§b" + title, PADDING, 12, VoidRender.TEXT);
        String meta = Bestiary.distinctCount() + " species · "
            + Bestiary.totalEncounters() + " encounters · "
            + Bestiary.totalKills() + " kills";
        int metaW = tr.getWidth(meta);
        ctx.drawTextWithShadow(tr, "§7" + meta, this.width - PADDING - metaW, 14, VoidRender.TEXT_3);

        if (entries.isEmpty()) {
            ctx.drawCenteredTextWithShadow(tr, Text.of("§7No encounters yet — go meet some mobs."),
                this.width / 2, this.height / 2, VoidRender.TEXT_3);
            return;
        }

        if (selected < 0) {
            renderGrid(ctx, tr, mouseX, mouseY);
        } else {
            renderDetail(ctx, tr);
        }
    }

    private void renderGrid(DrawContext ctx, net.minecraft.client.font.TextRenderer tr, int mouseX, int mouseY) {
        int rows = (this.height - 60) / (CELL_H + CELL_GAP);
        int visible = rows * GRID_COLS;
        int maxScroll = Math.max(0, entries.size() - visible);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        int startX = (this.width - (GRID_COLS * (CELL_W + CELL_GAP) - CELL_GAP)) / 2;
        int startY = 40;

        for (int i = 0; i < visible; i++) {
            int idx = scroll * GRID_COLS + i; // row-major
            if (idx >= entries.size()) break;
            Bestiary.MobEntry e = entries.get(idx);
            int cx = startX + (i % GRID_COLS) * (CELL_W + CELL_GAP);
            int cy = startY + (i / GRID_COLS) * (CELL_H + CELL_GAP);
            boolean hover = mouseX >= cx && mouseX <= cx + CELL_W && mouseY >= cy && mouseY <= cy + CELL_H;

            VoidRender.softPanel(ctx, cx, cy, CELL_W, CELL_H, 6,
                hover ? VoidRender.SURFACE_2 : VoidRender.SURFACE,
                hover ? VoidRender.ACCENT_DIM : VoidRender.LINE);
            // Mob name (wrap-clip to 2 lines)
            String n = e.name;
            if (tr.getWidth(n) > CELL_W - 8) {
                while (n.length() > 3 && tr.getWidth(n + "…") > CELL_W - 8) n = n.substring(0, n.length() - 1);
                n += "…";
            }
            ctx.drawCenteredTextWithShadow(tr, Text.of("§f" + n),
                cx + CELL_W / 2, cy + 8, VoidRender.TEXT);
            // Stat lines
            String enc = "§7" + e.encounters + "x";
            String kills = e.kills > 0 ? "§c" + e.kills + " kill" + (e.kills == 1 ? "" : "s") : "§8no kills";
            ctx.drawCenteredTextWithShadow(tr, Text.of(enc),
                cx + CELL_W / 2 - 12, cy + 26, VoidRender.TEXT_2);
            ctx.drawCenteredTextWithShadow(tr, Text.of(kills),
                cx + CELL_W / 2 + 14, cy + 26, VoidRender.TEXT_2);
            ctx.drawTextWithShadow(tr, "§8" + e.biome,
                cx + 4, cy + CELL_H - 11, VoidRender.TEXT_3);
        }

        if (entries.size() > visible) {
            String hint = "scroll: " + (scroll + 1) + "/" + (maxScroll + 1) + " pages";
            ctx.drawCenteredTextWithShadow(tr, Text.of("§7" + hint),
                this.width / 2, this.height - PADDING, VoidRender.TEXT_3);
        }
    }

    private void renderDetail(DrawContext ctx, net.minecraft.client.font.TextRenderer tr) {
        Bestiary.MobEntry e = entries.get(selected);
        int x = PADDING + 10;
        int y = 44;

        ctx.drawTextWithShadow(tr, "§l§f" + e.name, x, y, VoidRender.TEXT);
        y += 16;
        ctx.drawTextWithShadow(tr, "§8" + e.entityClass, x, y, VoidRender.TEXT_3);
        y += 28;

        ctx.drawTextWithShadow(tr, "First encountered", x, y, VoidRender.TEXT_2);
        String first = java.time.Instant.ofEpochMilli(e.firstSeen).toString().substring(0, 10);
        ctx.drawTextWithShadow(tr, "§f" + first, x + 160, y, VoidRender.TEXT);
        y += 20;
        ctx.drawTextWithShadow(tr, "Encounters", x, y, VoidRender.TEXT_2);
        ctx.drawTextWithShadow(tr, "§f" + e.encounters, x + 160, y, VoidRender.TEXT);
        y += 20;
        ctx.drawTextWithShadow(tr, "Kills", x, y, VoidRender.TEXT_2);
        ctx.drawTextWithShadow(tr, "§c" + e.kills, x + 160, y, VoidRender.TEXT);
        y += 20;
        ctx.drawTextWithShadow(tr, "Biome", x, y, VoidRender.TEXT_2);
        ctx.drawTextWithShadow(tr, "§f" + e.biome, x + 160, y, VoidRender.TEXT);
        y += 20;
        ctx.drawTextWithShadow(tr, "Last seen", x, y, VoidRender.TEXT_2);
        String pos = (int) e.lastX + ", " + (int) e.lastY + ", " + (int) e.lastZ;
        ctx.drawTextWithShadow(tr, "§f" + pos, x + 160, y, VoidRender.TEXT);
        y += 24;
        // Longevity: time since first encounter
        String ago = VoidFormat.durationCompact(System.currentTimeMillis() - e.firstSeen);
        ctx.drawTextWithShadow(tr, "§7Tracking this species for " + ago + ".", x, y, VoidRender.TEXT_3);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
        if (selected >= 0) {
            if (mouseX >= 0 && mouseX <= 120 && mouseY <= 26) {
                selected = -1; // the "< BACK" header hit area
                return true;
            }
            return true;
        }
        // Grid cell click
        int rows = (this.height - 60) / (CELL_H + CELL_GAP);
        int visible = rows * GRID_COLS;
        int startX = (this.width - (GRID_COLS * (CELL_W + CELL_GAP) - CELL_GAP)) / 2;
        int startY = 40;
        for (int i = 0; i < visible; i++) {
            int idx = scroll * GRID_COLS + i;
            if (idx >= entries.size()) break;
            int cx = startX + (i % GRID_COLS) * (CELL_W + CELL_GAP);
            int cy = startY + (i / GRID_COLS) * (CELL_H + CELL_GAP);
            if (mouseX >= cx && mouseX <= cx + CELL_W && mouseY >= cy && mouseY <= cy + CELL_H) {
                selected = idx;
                try {
                    com.voidclient.ui.sound.SoundManager.getInstance().playClick();
                } catch (Exception ignored) {}
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (selected < 0) {
            scroll -= (int) Math.signum(verticalAmount);
            int rows = (this.height - 60) / (CELL_H + CELL_GAP);
            int visible = rows * GRID_COLS;
            int maxScroll = Math.max(0, entries.size() - visible);
            scroll = Math.max(0, Math.min(scroll, maxScroll));
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 /* ESC */) {
            if (selected >= 0) {
                selected = -1;
                return true;
            }
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}