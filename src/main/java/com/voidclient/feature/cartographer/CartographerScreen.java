package com.voidclient.feature.cartographer;

import com.voidclient.ui.VoidScreen;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.Map;

/**
 * BLACK_MILK Feature 7 (CARTOGRAPHER) — the map screen.
 *
 * <p>Renders the sampled chunk grid as a pannable minimap: one soft
 * square per sampled chunk in the Cartographer palette, centered on
 * the player chunk. Arrow keys pan; +/- zoom (chunk pixel size 2-12).
 * The legend lists distinct biomes in view.</p>
 */
public class CartographerScreen extends VoidScreen {

    private static final int PADDING = 18;

    private int panX, panZ;   // chunk-space pan offset from player chunk
    private int cellSize = 6;

    public CartographerScreen() {
        super(Text.of("Cartographer"));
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

        // Header
        ctx.drawTextWithShadow(tr, "§l§bCARTOGRAPHER", PADDING, 12, VoidRender.TEXT);
        String meta = Cartographer.sampledCount() + " chunks sampled";
        int mw = tr.getWidth(meta);
        ctx.drawTextWithShadow(tr, "§7" + meta, this.width - PADDING - mw, 14, VoidRender.TEXT_3);

        var mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return;
        int pcx = mc.player.getBlockX() >> 4;
        int pcz = mc.player.getBlockZ() >> 4;

        Map<String, Cartographer.ChunkSample> all = Cartographer.all();
        int cx0 = pcx + panX, cz0 = pcz + panZ;

        // The chunk grid
        int gridW = (this.width - PADDING * 2) / cellSize;
        int gridH = (this.height - PADDING * 2 - 90) / cellSize;
        int originX = PADDING, originY = 44;
        java.util.Set<String> legendBiomes = new java.util.TreeSet<>();

        for (int gx = 0; gx < gridW; gx++) {
            for (int gz = 0; gz < gridH; gz++) {
                int chunkX = cx0 + gx - gridW / 2;
                int chunkZ = cz0 + gz - gridH / 2;
                var s = all.get(chunkX + "," + chunkZ);
                if (s == null) continue;
                int color = Cartographer.chunkColor(s);
                ctx.fill(originX + gx * cellSize, originY + gz * cellSize,
                    originX + (gx + 1) * cellSize - 1, originY + (gz + 1) * cellSize - 1,
                    color);
                legendBiomes.add(s.biome());
            }
        }

        // Player marker at the center of the view
        int playerPx = originX + (gridW / 2) * cellSize;
        int playerPy = originY + (gridH / 2) * cellSize;
        ctx.fill(playerPx, playerPy, playerPx + cellSize - 1, playerPy + cellSize - 1,
            VoidRender.ACCENT);

        // Legend (bottom strip, up to 8 biomes in view)
        int ly = this.height - 66;
        ctx.drawTextWithShadow(tr, "§7Biomes in view:", PADDING, ly, VoidRender.TEXT_3);
        int lx = PADDING + 96;
        int shown = 0;
        for (String biome : legendBiomes) {
            if (shown++ >= 8) { ctx.drawTextWithShadow(tr, "§7…", lx, ly, VoidRender.TEXT_3); break; }
            int color = Cartographer.biomeColor(biome);
            ctx.fill(lx, ly + 2, lx + 8, ly + 10, color);
            int nameW = tr.getWidth(biome);
            if (lx + 12 + nameW > this.width - PADDING) break;
            ctx.drawTextWithShadow(tr, "§7" + biome, lx + 12, ly + 2, VoidRender.TEXT_2);
            lx += 12 + nameW + 10;
        }

        // Footer help
        ctx.drawCenteredTextWithShadow(tr,
            Text.of("§7arrows pan · +/- zoom · E export PNG · ESC close"),
            this.width / 2, this.height - PADDING, VoidRender.TEXT_3);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int pan = modifiers != 0 ? 8 : 2;
        if (keyCode == 263 /* LEFT */) { panX -= pan; return true; }
        if (keyCode == 262 /* RIGHT */) { panX += pan; return true; }
        if (keyCode == 265 /* UP */) { panZ -= pan; return true; }
        if (keyCode == 264 /* DOWN */) { panZ += pan; return true; }
        if (keyCode == 334 /* KP_PLUS */ || keyCode == 61 /* = */) {
            cellSize = Math.min(12, cellSize + 1); return true;
        }
        if (keyCode == 333 /* KP_MINUS */ || keyCode == 45 /* - */) {
            cellSize = Math.max(2, cellSize - 1); return true;
        }
        if (keyCode == 69 /* E — export */) {
            doExport();
            return true;
        }
        if (keyCode == 256 /* ESC */) { close(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void doExport() {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            java.io.File dest = new java.io.File(
                mc == null ? "." : mc.runDirectory != null ? "." : ".",
                "voidfall-map-" + System.currentTimeMillis() + ".png");
            int px = MapExporter.exportPng(Cartographer.all(), dest);
            if (px > 0) {
                com.voidclient.notification.NotificationManager.getInstance().success(
                    "Map exported: " + dest.getName() + " (" + px + " chunks)");
            } else {
                com.voidclient.notification.NotificationManager.getInstance().error(
                    "Map export failed (nothing sampled?)");
            }
        } catch (Throwable ignored) {}
    }
}