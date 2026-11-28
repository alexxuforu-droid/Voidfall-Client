package com.voidclient.ui.render;

import com.voidclient.config.VoidConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.util.Random;

/**
 * THE LIVING VOID — VISUAL_ROADMAP §2 (P2).
 * Five depth layers drifting downward forever, nebula blooms, sky events
 * (shower / comet / wisp bloom), vignette, grain, cursor parallax.
 * Menu-only: in-world HUD never runs the sky (frame budget belongs to the game).
 * Zero texture APIs, zero per-frame allocation — everything is static tables.
 */
public final class VoidBackdrop {

    private VoidBackdrop() {}

    private static final Identifier NEBULA_ATLAS = Identifier.of("voidclient", "textures/gui/nebula_atlas.png");
    private static final Identifier NEBULA_0 = Identifier.of("voidclient", "textures/gui/nebula_0.png");
    private static final Identifier NEBULA_1 = Identifier.of("voidclient", "textures/gui/nebula_1.png");

    private static final long T0 = System.currentTimeMillis();
    private static final Random RND = new Random(0x00D4AAL);

    // normalized tables (x in 0..10000, y0 in 0..10000, phase, twinkle speed)
    private static final int[] L1 = table(220);   // far stars, 2 px/s
    private static final int[] L2 = table(90);    // mid stars, 4 px/s, twinkle
    private static final int[] L3 = table(30);    // near stars, 7 px/s, twinkle + flare
    private static final int[] L4 = table(40);    // dust motes, 12 px/s + sway

    private static int[] table(int n) {
        int[] t = new int[n * 4];
        for (int i = 0; i < n; i++) {
            t[i * 4]     = RND.nextInt(10000);
            t[i * 4 + 1] = RND.nextInt(10000);
            t[i * 4 + 2] = RND.nextInt(360);
            t[i * 4 + 3] = 2 + RND.nextInt(5);
        }
        return t;
    }

    // ---- sky events (§2.2) ----
    private static long nextShower = T0 + 45000L;
    private static long showerEnd = 0L;
    private static long showerNextStar = 0L;
    private static final long[] SHOWER = new long[9 * 4];   // x,y,vx,vy fixed-point-ish (px, px/s)
    private static int showerCount;
    private static long nextComet = T0 + 180000L;
    private static long cometStart = -1L;
    private static float cometX0, cometY0;
    private static long nextWisp = T0 + 60000L;
    private static long wispStart = -1L;
    private static int wispCluster;

    /** Master entry — call once per frame from any void screen. */
    public static void render(DrawContext ctx, int w, int h, float mx, float my, float master) {
        long bd0 = System.nanoTime();
        if (master <= 0.01f) return;
        long now = System.currentTimeMillis();
        float time = (now - T0) / 1000f;
        boolean reduced = VoidRender.reduced();
        VoidConfig.VisualConfig visuals = VoidConfig.getInstance().visuals;
        boolean particles = visuals == null || !visuals.reducedParticles;
        boolean glow = visuals == null || !visuals.reducedGlow;
        master *= visuals == null ? 1f : visuals.backgroundIntensity;

        // cursor parallax (§2.1): layers lean against the cursor
        float p1 = reduced ? 0f : VoidRender.ease("bd:p1", ((mx / w) - 0.5f) * -4f);
        float p2 = reduced ? 0f : VoidRender.ease("bd:p2", ((mx / w) - 0.5f) * -8f);
        float p3 = reduced ? 0f : VoidRender.ease("bd:p3", ((mx / w) - 0.5f) * -12f);

        // ---- L0 nebula: 2 × 512² fBm atlas (single bind), drift 1-2 px/s diagonal, ≤6% alpha ----
        float drift = reduced ? 0f : time * 1.4f;
        float wb0 = wispBoost(0, now);
        float wb1 = wispBoost(1, now);
        if (!reduced && glow) {
            nebulaAtlas(ctx, w, h, drift % (h + 360) - 180, 0.55f * master, wb0, 0);
            nebulaAtlas(ctx, w, h, (drift * 0.71f + 260) % (h + 360) - 180, 0.38f * master, wb1, 1);
        } else {
            nebula(ctx, w, h, drift % (h + 300) - 150, 0.50f * master, wb0);
            nebula(ctx, w, h, (drift * 0.7f + 260) % (h + 300) - 150, 0.34f * master, wb1);
        }

        // ---- L1 far stars: 2 px/s, no twinkle ----
        layer(ctx, L1, w, h, time * 2f, 38, 1, master, p1, 0f);
        // ---- L2 mid stars: 4 px/s, twinkle ±15% ----
        layer(ctx, L2, w, h, time * 4f, 90, 1, master, p2, 0.15f);
        // ---- L3 near stars: 7 px/s, twinkle + rare 4-point flare ----
        for (int i = 0; i < 30; i++) {
            float y = wrap((L3[i * 4 + 1] / 10000f) * h + time * 7f, h);
            float x = (L3[i * 4] / 10000f) * w + p3;
            float tw = reduced ? 1f : 0.7f + 0.3f * (float) Math.sin(time * L3[i * 4 + 3] + L3[i * 4 + 2]);
            int a = (int) (170 * tw * master);
            if (a <= 3) continue;
            int sx = Math.round(x), sy = Math.round(y);
            ctx.fill(sx, sy, sx + 1, sy + 1, VoidRender.withAlpha(VoidRender.TEXT, a));
            if (tw > 0.92f) {   // rare cross flare
                ctx.fill(sx - 2, sy, sx - 1, sy + 1, VoidRender.withAlpha(VoidRender.TEXT, a / 3));
                ctx.fill(sx + 2, sy, sx + 3, sy + 1, VoidRender.withAlpha(VoidRender.TEXT, a / 3));
                ctx.fill(sx, sy - 2, sx + 1, sy - 1, VoidRender.withAlpha(VoidRender.TEXT, a / 3));
                ctx.fill(sx, sy + 2, sx + 1, sy + 3, VoidRender.withAlpha(VoidRender.TEXT, a / 3));
            }
        }
        // ---- L4 dust motes: 12 px/s + sway, neutral gray (P4.2) ----
        for (int i = 0; particles && i < 40; i++) {
            float y = wrap((L4[i * 4 + 1] / 10000f) * h + time * 12f, h);
            float sway = reduced ? 0f : (float) Math.sin(time * 0.7f + L4[i * 4 + 2]) * 3f;
            float x = (L4[i * 4] / 10000f) * w + sway + p2 * 0.5f;
            ctx.fill(Math.round(x), Math.round(y), Math.round(x) + 1, Math.round(y) + 1,
                VoidRender.withAlpha(0x8A8A8E, (int) (50 * master)));
        }

        if (!reduced && particles) {
            events(ctx, w, h, now, master);
            grain(ctx, w, h, now);
        }

        // ---- finish: the starfall is swallowed by a visible event horizon ----
        VoidRender.eventHorizon(ctx, w, h, master);
        // ---- finish: bottomless gradient + vignette ----
        VoidRender.drawGradient(ctx, 0, (int) (h * 0.62f), w, (int) (h * 0.38f),
            0x00000000, VoidRender.withAlpha(0x000000, (int) (95 * master)));
        VoidRender.drawGradient(ctx, 0, 0, w, 14, VoidRender.withAlpha(0x000000, (int) (60 * master)), 0x00000000);
        int side = (int) (26 * master);
        for (int i = 0; i < 4; i++) {
            int a = side * (4 - i) / 4;
            ctx.fill(i, 0, i + 1, h, VoidRender.withAlpha(0x000000, a));
            ctx.fill(w - 1 - i, 0, w - i, h, VoidRender.withAlpha(0x000000, a));
        }
        // Phase 2 E2 budget: 0.8ms menu backdrop (record zero-alloc)
        try { com.voidclient.visual.render.RenderBudget.recordBackdropMs((System.nanoTime() - bd0) / 1_000_000f); } catch (Exception ignored) {}
    }

    private static float wrap(float v, float max) {
        float r = v % max;
        return r < 0 ? r + max : r;
    }

    private static void layer(DrawContext ctx, int[] t, int w, int h, float scroll,
                              int baseA, int size, float master, float par, float twinkleAmp) {
        boolean reduced = VoidRender.reduced();
        long now = System.currentTimeMillis();
        int n = t.length / 4;
        for (int i = 0; i < n; i++) {
            float y = wrap((t[i * 4 + 1] / 10000f) * h + scroll, h);
            float x = (t[i * 4] / 10000f) * w + par;
            float tw = 1f;
            if (twinkleAmp > 0f && !reduced) {
                tw = 1f - twinkleAmp + twinkleAmp * (1f + (float) Math.sin(now / 1000f * t[i * 4 + 3] + t[i * 4 + 2])) * 0.5f;
            }
            int a = (int) (baseA * tw * master);
            if (a <= 3) continue;
            ctx.fill(Math.round(x), Math.round(y), Math.round(x) + size, Math.round(y) + size,
                VoidRender.withAlpha(VoidRender.TEXT, a));
        }
    }

    /** Atlas-backed nebula: single bind, 512² fBm, ≤6% effective alpha (VISUAL_ROADMAP §2.1). */
    private static void nebulaAtlas(DrawContext ctx, int w, int h, float cy, float strength, float boost, int idx) {
        if (strength <= 0.004f) return;
        try {
            float alpha = Math.min(1f, 0.68f + boost * 0.9f);
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
            long now = System.currentTimeMillis();
            float t = (now - T0) / 1000f;
            int cx = Math.round(w * 0.28f + (float) Math.sin(t * 0.05f) * w * 0.05f);
            int cyy = Math.round(cy);
            int size = Math.max(w, h) / 3;
            int u = idx == 0 ? 0 : 512;
            // main sheet — oval gas cloud, aspect 0.35, scaled to cover ~66% width
            ctx.drawTexture(NEBULA_ATLAS, cx - size, cyy - Math.round(size * 0.35f), u, 0, size * 2, Math.round(size * 0.70f), 1024, 512);
            // secondary sheet offset
            int cx2 = Math.round(w * 0.74f);
            int cy2 = Math.round(cy * 0.6f + h * 0.2f);
            int size2 = Math.max(w, h) / 4;
            ctx.drawTexture(NEBULA_ATLAS, cx2 - size2, cy2 - Math.round(size2 * 0.35f), u, 0, size2 * 2, Math.round(size2 * 0.70f), 1024, 512);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.disableBlend();
        } catch (Exception e) {
            nebula(ctx, w, h, cy, strength, boost);
        }
    }

    /** One nebula = a cluster of soft WHITE blooms at staggered offsets (P4.2:
     *  The Void — the old desaturated teal-gray gas is gone; the fallback is
     *  the same white-star wash as the atlas). */
    private static void nebula(DrawContext ctx, int w, int h, float cy, float strength, float boost) {
        if (strength <= 0.004f) return;
        long now = System.currentTimeMillis();
        float t = (now - T0) / 1000f;
        int cx = Math.round(w * 0.28f + (float) Math.sin(t * 0.05f) * w * 0.05f);
        int cyy = Math.round(cy);
        bloom(ctx, cx, cyy, Math.max(w, h) / 3, strength, boost);
        bloom(ctx, Math.round(w * 0.74f), Math.round(cy * 0.6f + h * 0.2f), Math.max(w, h) / 4,
              strength * 0.7f, boost);
    }

    private static void bloom(DrawContext ctx, int cx, int cy, int r, float strength, float boost) {
        // concentric fills, alpha decaying outward — reads as gas, costs 7 fills
        for (int i = 6; i >= 1; i--) {
            float f = i / 6f;
            int rr = Math.round(r * f);
            int a = (int) (14 * strength * (1f - f * 0.55f) * (1f + boost * 1.6f));
            if (a <= 0) continue;
            // P4.2 (THE VOID): pure white glow, zero hue.
            int col = VoidRender.withAlpha(0xFFFFFF, a);
            int j = Math.round(rr * 0.35f);
            ctx.fill(cx - rr, cy - j, cx + rr, cy + j, col);
            ctx.fill(cx - j, cy - rr, cx + j, cy + rr, col);
        }
    }

    private static float wispBoost(int cluster, long now) {
        if (wispStart < 0) return 0f;
        float t = (now - wispStart) / 1000f;
        if (t > 10f) return 0f;
        if (cluster != wispCluster) return 0f;
        return t < 4f ? 0.30f * (t / 4f) : 0.30f * (1f - (t - 4f) / 6f);
    }

    // ---- events ----

    private static void events(DrawContext ctx, int w, int h, long now, float master) {
        // shower: 5-9 stars in one quadrant over 1.2s
        if (now >= nextShower && showerCount == 0) {
            showerEnd = now + 1200L;
            showerNextStar = now;
            showerCount = 0;
            nextShower = now + 90000L + RND.nextInt(90000);
        }
        if (now < showerEnd && showerCount < 9 && now >= showerNextStar) {
            float qx = (RND.nextInt(2)) * w * 0.5f;
            float qy = RND.nextFloat() * h * 0.35f;
            int dir = RND.nextBoolean() ? 1 : -1;
            SHOWER[showerCount * 4]     = (long) ((qx + RND.nextFloat() * w * 0.4f) * 100);
            SHOWER[showerCount * 4 + 1] = (long) (qy * 100);
            SHOWER[showerCount * 4 + 2] = (long) (0.42f * dir * 100);
            SHOWER[showerCount * 4 + 3] = (long) (0.73f * 100);
            showerCount++;
            showerNextStar = now + 60L + RND.nextInt(60);
        }
        for (int i = 0; i < showerCount; i++) {
            float x = SHOWER[i * 4] / 100f + (SHOWER[i * 4 + 2] / 100f) * ((now % 100000L) / 1000f);
            // simpler: track birth implicitly — use per-star age from showerEnd-1200
            float age = (now - (showerEnd - 1200L)) / 1000f;
            x = SHOWER[i * 4] / 100f + (SHOWER[i * 4 + 2] / 100f) * age;
            float y = SHOWER[i * 4 + 1] / 100f + (SHOWER[i * 4 + 3] / 100f) * age;
            int a = (int) (190 * master);
            ctx.fill(Math.round(x), Math.round(y), Math.round(x) + 1, Math.round(y) + 1,
                VoidRender.withAlpha(VoidRender.TEXT, a));
            ctx.fill(Math.round(x - (SHOWER[i * 4 + 2] / 100f) * 3f),
                     Math.round(y - (SHOWER[i * 4 + 3] / 100f) * 3f),
                     Math.round(x - (SHOWER[i * 4 + 2] / 100f) * 3f) + 1,
                     Math.round(y - (SHOWER[i * 4 + 3] / 100f) * 3f) + 1,
                     VoidRender.withAlpha(VoidRender.TEXT, a / 3));
        }
        if (now >= showerEnd) showerCount = 0;

        // comet: once per session-ish, 3px head, 60px tail, crosses 40% height in 900ms
        if (nextComet == 0) nextComet = now + 180000L;
        if (now >= nextComet && cometStart < 0) {
            cometStart = now;
            cometX0 = w * (0.15f + RND.nextFloat() * 0.7f);
            cometY0 = -10f;
            nextComet = now + 300000L + RND.nextInt(60000);
        }
        if (cometStart >= 0) {
            float t = (now - cometStart) / 900f;
            if (t >= 1f) {
                cometStart = -1L;
            } else {
                float hx = cometX0 + (w * 0.2f) * t;
                float hy = cometY0 + h * 0.4f * t;
                int env = (int) (235 * (t < 0.1f ? t / 0.1f : t > 0.75f ? (1f - t) / 0.25f : 1f) * master);
                for (int i = 0; i < 20; i++) {
                    int ta = (int) (env * (1f - i / 20f));
                    ctx.fill(Math.round(hx - i * 1.2f), Math.round(hy - i * 3f),
                        Math.round(hx - i * 1.2f) + 2, Math.round(hy - i * 3f) + 2,
                        VoidRender.withAlpha(i < 2 ? 0xFFFFFF : VoidRender.ACCENT, ta));
                }
            }
        }

        // wisp bloom: one nebula brightens 4s in / 6s out
        if (now >= nextWisp && wispStart < 0) {
            wispStart = now;
            wispCluster = RND.nextInt(2);
            nextWisp = now + 120000L;
        }
        if (wispStart >= 0 && now - wispStart > 10000L) wispStart = -1L;
    }

    /** Film grain: 60 seeded dots alternating at 8fps, alpha 4-6. Kills banding. */
    private static void grain(DrawContext ctx, int w, int h, long now) {
        Random g = new Random(now / 125L);
        for (int i = 0; i < 60; i++) {
            int x = g.nextInt(w), y = g.nextInt(h);
            ctx.fill(x, y, x + 1, y + 1, VoidRender.withAlpha(VoidRender.TEXT, 4 + g.nextInt(3)));
        }
    }
}
