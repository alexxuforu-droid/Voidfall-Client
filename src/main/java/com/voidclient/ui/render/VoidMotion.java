package com.voidclient.ui.render;

import net.minecraft.util.Util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * VOIDFALL MOTION PHYSICS — VISUAL_OVERHAUL.md §2, the law every animation obeys.
 *
 * Gravity points into the void; everything falls; the black is bottomless.
 *  - Enter: from above, ease-out-back (fall past, catch, rest).
 *  - Exit:  downward + fade, ease-in-quad (accelerate into the void).
 *  - Stagger: 40ms per item, cap 14 — the rest appear instantly.
 *  - Reduced motion: everything resolves instantly.
 *
 * Time-based (not frame-smoothed like {@link VoidRender#ease}) so falls land in
 * exact durations regardless of framerate. An animation arms itself on first
 * query and runs exactly once. {@link #reset(String)} re-arms a namespace when
 * a screen reopens; {@link #restart(String)} re-fires one-shots like M01.
 */
public final class VoidMotion {

    private VoidMotion() {}

    // ==== §2 duration tokens ====
    /** Standard interaction (§2). */
    public static final long DUR_STANDARD = 200;
    /** Hero moments — title brackets, logo drip, wordmark cascade (§2 350–450ms). */
    public static final long DUR_HERO     = 400;
    /** Micro-interactions (§2 60–120ms band). */
    public static final long DUR_MICRO    = 90;
    /** S06 sink-into-the-void exit. */
    public static final long DUR_SINK     = 180;
    /** §2 stagger band 35–45ms. */
    public static final long STAGGER_MS   = 40;
    /** §2 stagger cap — items beyond this appear instantly. */
    public static final int  STAGGER_CAP  = 14;

    // ==== canonical travel distances (px) ====
    /** S01 cascade fall-in / S06 sink-out. */
    public static final float FALL_DIST  = 14f;
    /** M01 newly-enabled row drop. */
    public static final float ROW_FALL   = 8f;
    /** M02 disable sink before reflow. */
    public static final float ROW_SINK   = 6f;
    /** H06 glyph micro-bounce hop. */
    public static final float GLYPH_HOP  = 1f;

    /**
     * ease-out-back tension. Single-curve overshoot fraction is
     * 4c³/(27(c+1)²) — at c=2 that is ~13%, so a canonical FALL_DIST fall
     * sheds ~1.8px past target (§2: "2px overshoot + settle"). The spec's
     * "peak at 80%" is approximated within the single-curve constraint;
     * this curve peaks ~56% through.
     */
    private static final float BACK_C = 2.0f;

    /** key -> absolute arm-time (now + delay). Render-thread only. LRU-capped (Phase 0.3). */
    private static final Map<String, Long> ARMS = new LinkedHashMap<String, Long>(256, 0.75f, false) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Long> e) {
            return size() > 512;
        }
    };

    // ================= spring engine (VISUAL_ROADMAP §3) =================

    /** Spring presets — L10: motion has mass. */
    public enum Preset {
        SNAP(320f, 26f),      // instant, no overshoot — state colors, alpha
        FALL(140f, 15f),      // the fall, interruptible — panels, rows, toasts
        HEAVY(90f, 13f),      // lands with weight — modals, containers
        FLICK(420f, 30f),     // 1-frame flick — glyph hops, ticks
        WOBBLE(150f, 9f);     // one visible overshoot — toggles, knobs (never data rows, L15)

        public final float k, c;
        Preset(float k, float c) { this.k = k; this.c = c; }
    }

    private static final class Spring {
        float pos, vel, target;
        Preset preset = Preset.FALL;
    }

    /** key -> spring state. LRU-capped (Phase 0.3). */
    private static final Map<String, Spring> SPRINGS = new LinkedHashMap<String, Spring>(256, 0.75f, false) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Spring> e) {
            return size() > 512;
        }
    };

    private static long lastNanos = 0L;

    /** Real frame delta in seconds, clamped for stability — self-contained, no caller changes. */
    public static float dt() {
        long now = System.nanoTime();
        if (lastNanos == 0L) lastNanos = now;
        float dt = (now - lastNanos) / 1.0e9f;
        lastNanos = now;
        return Math.max(1f / 240f, Math.min(1f / 20f, dt));
    }

    /**
     * THE feel primitive (P1): interruptible damped spring toward target.
     * Retargeting keeps velocity — reversing mid-fall carries through.
     */
    public static float spring(String key, float target, Preset preset) {
        Spring s = SPRINGS.get(key);
        if (s == null) {
            s = new Spring();
            s.pos = target;
            s.vel = 0f;
            SPRINGS.put(key, s);
        }
        s.target = target;
        s.preset = preset;
        if (VoidRender.reduced()) {
            s.pos = target;
            s.vel = 0f;
            return s.pos;
        }
        float dt = dt();
        float acc = preset.k * (s.target - s.pos) - preset.c * s.vel;
        s.vel += acc * dt;
        s.pos += s.vel * dt;
        if (Math.abs(s.target - s.pos) < 0.001f && Math.abs(s.vel) < 0.02f) {
            s.pos = s.target;
            s.vel = 0f;
        }
        return s.pos;
    }

    public static float spring(String key, float target) {
        return spring(key, target, Preset.FALL);
    }

    /** Current velocity — for stretch/squash and fling handoffs. */
    public static float springVel(String key) {
        Spring s = SPRINGS.get(key);
        return s == null ? 0f : s.vel;
    }

    /** Drop a spring so the next query re-creates it at rest. */
    public static void springReset(String key) { SPRINGS.remove(key); }

    public static long now() { return Util.getMeasuringTimeMs(); }

    /**
     * THE timing primitive. Raw linear progress 0..1 for a keyed animation,
     * arming itself (start = now + delayMs) on first query.
     * delayMs &lt; 0 means "no animation — already done" (see {@link #staggerDelay}).
     */
    public static float progress(String key, long delayMs, long durMs) {
        if (VoidRender.reduced() || delayMs < 0 || durMs <= 0) return 1f;
        long t = ARMS.computeIfAbsent(key, k -> now() + delayMs);
        float p = (now() - t) / (float) durMs;
        return p <= 0f ? 0f : p >= 1f ? 1f : p;
    }

    /** Re-fire a one-shot (e.g. M01 row re-enable). Next query starts fresh. */
    public static void restart(String key) { ARMS.remove(key); }

    /** Re-arm every animation — screen stack emptied. */
    public static void reset() { ARMS.clear(); }

    /** Re-arm a namespace, e.g. reset("settings:") on screen init/reopen. */
    public static void reset(String keyPrefix) {
        ARMS.keySet().removeIf(k -> k.startsWith(keyPrefix));
    }

    // ==== easings (§2) ====

    /** Enter easing — single-curve ease-out-back: 0 → overshoot past 1 → settle at 1. */
    public static float backOut(float p) {
        float u = p - 1f;
        return 1f + (BACK_C + 1f) * u * u * u + BACK_C * u * u;
    }

    /** Exit easing — ease-in-quad: slow release, accelerate into the void. */
    public static float inQuad(float p) { return p * p; }

    // ==== enter (the fall) ====

    /** Fall progress with overshoot-settle. 1 = landed at rest. */
    public static float fallIn(String key, long delayMs, long durMs) {
        return backOut(progress(key, delayMs, durMs));
    }

    public static float fallIn(String key, long delayMs) { return fallIn(key, delayMs, DUR_STANDARD); }
    public static float fallIn(String key)               { return fallIn(key, 0L, DUR_STANDARD); }

    /**
     * Pixel Y-offset to add to layout Y while an element falls in:
     * starts −fromPx above, overshoots ~2px below target, settles at 0.
     */
    public static int fallOffsetY(String key, long delayMs, long durMs, float fromPx) {
        return Math.round(-fromPx * (1f - fallIn(key, delayMs, durMs)));
    }

    public static int fallOffsetY(String key, long delayMs, float fromPx) {
        return fallOffsetY(key, delayMs, DUR_STANDARD, fromPx);
    }

    // ==== exit (the sink) ====

    /** Sink progress 0→1, ease-in-quad. Caller applies offset + fade. */
    public static float sinkOut(String key, long durMs) {
        return inQuad(progress(key, 0L, durMs));
    }

    public static float sinkOut(String key) { return sinkOut(key, DUR_SINK); }

    /** Pixel Y-offset to add to layout Y while sinking out (accelerating downward). */
    public static int sinkOffsetY(String key, long durMs, float toPx) {
        return Math.round(toPx * sinkOut(key, durMs));
    }

    /** Alpha multiplier for the sink — fades as it accelerates into the black. */
    public static float sinkFade(String key, long durMs) {
        return 1f - sinkOut(key, durMs);
    }

    // ==== stagger (§2) ====

    /**
     * Delay for cascade item {@code index}: index × STAGGER_MS up to the cap.
     * Items at/after the cap get −1 = "appear instantly" (progress() resolves done).
     */
    public static long staggerDelay(int index) {
        return index < STAGGER_CAP ? index * (long) STAGGER_MS : -1L;
    }
}
