package com.voidclient.ui.render;

import com.voidclient.ui.theme.VoidTheme;
import com.voidclient.config.VoidConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Locale;
import java.util.Random;

/**
 * VOIDFALL RENDER v2 — "Deep Void Terminal"
 *
 * Foundations:
 *  - Chamfered geometry (cut TL/BR corners). No rounded identity.
 *  - Corner brackets = signature focus/open affordance.
 *  - {@link #ease} = universal micro-interaction primitive (frame-smoothed).
 *  - Layered OLED surfaces, hairline structure, minimal glow.
 *
 * Legacy API (drawRounded*, COLOR_* constants) is retained as aliases so
 * unmigrated screens compile — internally everything renders chamfered.
 */
public final class VoidRender {

    private VoidRender() {}
    private static final Identifier DISPLAY_FONT = Identifier.of("minecraft", "title");

    // ================= TOKENS =================

    /** Deepest layer — screen background. Black means black (THE BLACK LOCK v2.1). */
    public static final int VOID        = 0xFF000000;
    /** Brand background — near-black, zero blue hue. */
    public static final int BG          = 0xFF050608;
    public static final int SURFACE     = 0xFF0F1115;
    public static final int SURFACE_2   = 0xFF171A20;
    public static final int SURFACE_3   = 0xFF20242C;

    /** Signal accent: deliberately cooler and quieter than the old full-surface teal. */
    public static final int ACCENT      = 0xFF63D8D2;
    public static final int ACCENT_HI   = 0xFFEFFFFC;
    public static final int ACCENT_DIM  = 0xFF2F8580;
    public static final int ACCENT_GLOW = 0x5563D8D2;

    public static final int OK          = 0xFF00E676;
    public static final int WARN        = 0xFFFFB300;
    public static final int ERROR       = 0xFFFF3B5C;
    public static final int INFO        = 0xFF9BA6C2; // demoted from sky-blue: info is neutral now

    public static final int TEXT        = 0xFFF7F8FA;
    public static final int TEXT_2      = 0xFFADB3BC;
    public static final int TEXT_3      = 0xFF6B717C;

public static final int LINE        = 0xFF2C3038;

    // ==== Legacy aliases (migration shims) ====
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_PRIMARY         = VOID;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_BACKGROUND      = BG;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_SURFACE         = SURFACE;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_BORDER          = LINE;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_HOVER           = SURFACE_2;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_ACCENT          = ACCENT;
    /** Was magenta, then sky-blue — now neutral gray (THE BLACK LOCK: cyan is the only color). */
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_ACCENT2         = INFO;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_SUCCESS         = OK;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_WARNING         = WARN;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_ERROR           = ERROR;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_TEXT            = TEXT;
    @Deprecated(since = "4.2.0", forRemoval = false)
    public static final int COLOR_TEXT_SECONDARY  = TEXT_2;

    /**
     * OBSIDIAN_HAND Wave 2 (DRIFT): the canonical color palette, expressed
     * with the full naming scheme from the typography/color spec. Every
     * value here is identical to the legacy constant it names — this class
     * is the single source of truth going forward; the flat constants and
     * COLOR_* aliases above are shims for one release.
     *
     * <p>New screens should reference {@code VoidRender.ColorTokens.*}
     * exclusively. See {@code ui/render/typography-spec.md} for the
     * documented usage of each token.</p>
     */
    public static final class ColorTokens {
        private ColorTokens() {}

        // ---- Text ----
        /** Primary copy — headings, labels, active values. */
        public static final int TEXT_PRIMARY   = VoidRender.TEXT;
        /** Secondary copy — descriptions, meta rows. */
        public static final int TEXT_SECONDARY = VoidRender.TEXT_2;
        /** Muted copy — hints, placeholders, disabled rows. */
        public static final int TEXT_MUTED     = VoidRender.TEXT_3;
        /** Disabled controls — dimmer than muted; never used for hints. */
        public static final int TEXT_DISABLED  = 0xFF494E57;
        /** Inline links / "go" affordances — brand cyan. */
        public static final int TEXT_LINK      = VoidRender.ACCENT;

        // ---- Surfaces ----
        /** Level-1 surface — panels on the void background. */
        public static final int SURFACE_1      = VoidRender.SURFACE;
        /** Level-2 surface — raised panels, input fields, hover fills. */
        public static final int SURFACE_2      = VoidRender.SURFACE_2;
        /** Level-3 surface — highest elevation (popovers, dropdowns). */
        public static final int SURFACE_3      = VoidRender.SURFACE_3;
        /** Scrim over the world behind modals. Use with alpha. */
        public static final int OVERLAY         = VoidRender.VOID;

        // ---- Lines ----
        /** Default hairline separators + panel borders. */
        public static final int LINE_DEFAULT   = VoidRender.LINE;
        /** Strong line — section dividers, active panel borders. */
        public static final int LINE_STRONG    = 0xFF3A404A;
        /** Focus line — the accent border used while an element is focused. */
        public static final int LINE_FOCUS     = VoidRender.ACCENT_DIM;

        // ---- Accents ----
        /** Success signal. */
        public static final int ACCENT_OK      = VoidRender.OK;
        /** Warning signal. */
        public static final int ACCENT_WARN    = VoidRender.WARN;
        /** Error signal. */
        public static final int ACCENT_ERR     = VoidRender.ERROR;
        /** Neutral info — deliberately not blue (THE BLACK LOCK). */
        public static final int ACCENT_INFO    = VoidRender.INFO;
        /** The brand accent. Cyan is the only color. */
        public static final int ACCENT_BRAND  = VoidRender.ACCENT;
    }

    // ================= STATE =================

    private static float animTime = 0f;
    private static boolean reducedMotion = false;
    // Phase 0.3 — LRU-capped: UI element keys are bounded, but stay safe against key churn
    private static final java.util.LinkedHashMap<String, Float> ANIM = new java.util.LinkedHashMap<>(256, 0.75f, false) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Float> e) {
            return size() > 512;
        }
    };

    private static final int[] STARS = buildStars();
    private static final int STAR_COUNT = 150;

    // OBSIDIAN_HAND Wave 5 (LANTERN): cache projected star coordinates per
    // (width, height) pair so starfield() doesn't redo 150 divisions +
    // multiplies every frame. Invalidated on resize via
    // invalidateStarfieldCache() — call from screen resize hooks.
    private static int starfieldW = -1;
    private static int starfieldH = -1;
    private static int[] projectedX = new int[STAR_COUNT];
    private static int[] projectedY = new int[STAR_COUNT];

    /** Drop the cached starfield projection. Call on window/screen resize. */
    public static void invalidateStarfieldCache() {
        starfieldW = -1;
        starfieldH = -1;
    }

    private static void ensureStarfieldCache(int width, int height) {
        if (width == starfieldW && height == starfieldH && projectedX.length == STAR_COUNT) return;
        starfieldW = width;
        starfieldH = height;
        if (projectedX.length != STAR_COUNT) {
            projectedX = new int[STAR_COUNT];
            projectedY = new int[STAR_COUNT];
        }
        for (int i = 0; i < STAR_COUNT; i++) {
            projectedX[i] = (int) ((STARS[i*4] / 10000f) * (width  - 1));
            projectedY[i] = (int) ((STARS[i*4+1] / 10000f) * (height - 1));
        }
    }

    private static int[] buildStars() {
        Random r = new Random(0x00D4AAAL);
        int[] s = new int[STAR_COUNT * 4]; // x,y (normalized 0..10000), tier, phase
        for (int i = 0; i < STAR_COUNT; i++) {
            s[i*4]   = r.nextInt(10000);
            s[i*4+1] = r.nextInt(10000);
            s[i*4+2] = r.nextInt(3);                 // tier 0 faint / 1 mid / 2 bright
            s[i*4+3] = r.nextInt(360);               // phase deg (unused if static)
        }
        return s;
    }

    // ================= TIME & MOTION =================

    public static void updateAnimTime(float delta) { animTime += delta; }
    public static float getAnimTime() { return animTime; }
    public static void setReducedMotion(boolean b) { reducedMotion = b; }
    public static boolean reduced() { return reducedMotion; }

    /**
     * THE micro-interaction primitive. Frame-smoothed approach to target.
     * Key by element id — call every frame with the raw target (hovered?1:0).
     */
    public static float ease(String key, float target) { return ease(key, target, 0.18f); }

    public static float ease(String key, float target, float speed) {
        Float cur = ANIM.get(key);
        float c = cur == null ? target : cur;
        float next;
        if (reducedMotion || Math.abs(target - c) < 0.0025f) next = target;
        else next = c + (target - c) * speed;
        ANIM.put(key, next);
        return next;
    }

    /** Ambient sine helpers (use sparingly — motion budget!). */
    public static float pulse(float speed) { return 0.5f + 0.5f * (float) Math.sin(animTime * speed); }
    public static float glowPulse() { return 0.65f + 0.35f * pulse(1.1f); }

    public static VoidTheme getCurrent() { return VoidTheme.getCurrent(); }

    // ============================== EMBER: SESSION RAINBOW ==============================
    // OBSIDIAN_HAND Wave 8 (EMBER): /voidfall konami unlocks a session-scoped
    // rainbow accent. Implementation: a hue-cycling theme that overrides the
    // live theme's accent + accent2 each frame while active. Never persisted
    // — a relapse back to black on next launch is the point.
    private static boolean sessionRainbow = false;

    /** Toggle the session rainbow accent. Returns the new state. */
    public static boolean toggleSessionRainbow() {
        sessionRainbow = !sessionRainbow;
        return sessionRainbow;
    }

    public static boolean isSessionRainbow() {
        return sessionRainbow;
    }

    /**
     * When konami mode is on, shift the given accent color's hue by a
     * time-based offset. Callers wrap their accent with this so panels,
     * bars, and chips all cycle together. Non-accent colors pass through
     * untouched — the void stays black; only the signal walks the wheel.
     */
    public static int rainbowShift(int accentColor) {
        if (!sessionRainbow) return accentColor;
        // hue offset: full cycle every 8 seconds
        float t = (animTime * 0.125f) % 1f;
        return rotateHue(accentColor, t * 360f);
    }

    /** Rotate an ARGB color's hue by {@code deg}. S/L preserved. */
    private static int rotateHue(int argb, float deg) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (max == min || max == 0) return argb; // achromatic — nothing to rotate
        float v = max / 255f;
        float s = (max - min) / (float) max;
        float h;
        if (max == r) h = ((g - b) / (float) (max - min)) % 6f;
        else if (max == g) h = (b - r) / (float) (max - min) + 2f;
        else h = (r - g) / (float) (max - min) + 4f;
        h *= 60f;
        h = (h + deg) % 360f;
        if (h < 0) h += 360f;
        // HSV -> RGB
        float c = v * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = v - c;
        float r2, g2, b2;
        if (h < 60)       { r2 = c; g2 = x; b2 = 0; }
        else if (h < 120) { r2 = x; g2 = c; b2 = 0; }
        else if (h < 180) { r2 = 0; g2 = c; b2 = x; }
        else if (h < 240) { r2 = 0; g2 = x; b2 = c; }
        else if (h < 300) { r2 = x; g2 = 0; b2 = c; }
        else              { r2 = c; g2 = 0; b2 = x; }
        int nr = (int) ((r2 + m) * 255f), ng = (int) ((g2 + m) * 255f), nb = (int) ((b2 + m) * 255f);
        return (argb & 0xFF000000) | (nr << 16) | (ng << 8) | nb;
    }

    // ================= COLOR =================

    public static int withAlpha(int color, int alpha) {
        return (clamp255(alpha) << 24) | (color & 0xFFFFFF);
    }

    public static int withAlpha(int color, float alpha01) {
        return withAlpha(color, (int) (alpha01 * 255f));
    }

    /** Blend two ARGB colors by t (0=a). */
    public static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF, aa = (a >> 24) & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF, ba = (b >> 24) & 0xFF;
        int r = (int) (ar + (br - ar) * t), g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t), al = (int) (aa + (ba - aa) * t);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    private static int clamp255(int v) { return Math.max(0, Math.min(255, v)); }

    @SuppressWarnings("unused")
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    // ================= GEOMETRY =================

    /**
     * Solid chamfered rect. Cuts top-left and bottom-right corners by c px.
     */
    public static void chamferFill(DrawContext ctx, int x, int y, int w, int h, int c, int color) {
        c = Math.min(c, Math.min(w, h) / 2);
        ctx.fill(x, y + c, x + w, y + h - c, color);
        for (int i = 0; i < c; i++) {
            int inset = c - 1 - i;
            ctx.fill(x + inset, y + i, x + w, y + i + 1, color);              // top band (TL cut)
            ctx.fill(x, y + h - 1 - i, x + w - inset, y + h - i, color);      // bottom band (BR cut)
        }
    }

    /**
     * Chamfered panel: 1px border + fill, both chamfered.
     */
    public static void chamferPanel(DrawContext ctx, int x, int y, int w, int h, int c,
                                    int fill, int border) {
        chamferFill(ctx, x, y, w, h, c, border);
        chamferFill(ctx, x + 1, y + 1, w - 2, h - 2, Math.max(1, c - 1), fill);
        // inner top highlight — layered surface depth
        ctx.fill(x + c, y + 1, x + w - c, y + 2, withAlpha(TEXT, 10));
    }

    // ================= SOFT (ROUNDED) GEOMETRY =================
    // THE VOID IS NOT A KNIFE. Soft primitives replace chamfered ones throughout
    // the HUD. They are drop-in for the legacy chamfer primitives — same signature,
    // rounded corners instead of diagonal cuts.

    /**
     * Soft-fill rounded rect. All four corners rounded with radius r (px).
     * Uses a band-fill approach: r horizontal bands, each inset by the circle
     * equation for that y-offset from the corner center.
     */
    public static void softFill(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) { ctx.fill(x, y, x + w, y + h, color); return; }
        // straight middle
        ctx.fill(x, y + r, x + w, y + h - r, color);
        // top + bottom bands
        for (int i = 0; i < r; i++) {
            int inset = (int) Math.floor(r - Math.sqrt((float)(r * r - (r - 1 - i) * (r - 1 - i))));
            if (inset < 0) inset = 0;
            // top
            ctx.fill(x + inset, y + i,     x + w - inset, y + i + 1, color);
            // bottom
            ctx.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }

    /**
     * Soft panel: hairline border + fill, both rounded. Border is 1px inside the
     * radius. Optional inner highlight row at y+1 for layered depth.
     */
    public static void softPanel(DrawContext ctx, int x, int y, int w, int h, int r,
                                 int fill, int border) {
        softFill(ctx, x, y, w, h, r, border);
        softFill(ctx, x + 1, y + 1, w - 2, h - 2, Math.max(1, r - 1), fill);
        // inner top highlight
        ctx.fill(x + r, y + 1, x + w - r, y + 2, withAlpha(TEXT, 8));
    }

    /**
     * Soft hairline border. Rounded rect outline, no fill.
     */
    public static void softBorder(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        softFill(ctx, x, y, w, h, r, color);
    }

    /**
     * Signature soft focus ring. Replaces sharp `brackets`. Drawn as a 1-px rounded
     * outline whose alpha pulses with progress p (0..1). Use for hover/focus/open
     * affordance.
     */
    public static void softFocusRing(DrawContext ctx, int x, int y, int w, int h, int r,
                                     int color, float p) {
        p = Math.max(0f, Math.min(1f, p));
        if (p <= 0f) return;
        int a = (int) (255 * (0.45f + 0.55f * p));
        int c = withAlpha(color, a);
        softBorder(ctx, x, y, w, h, r, c);
    }

    /**
     * Soft stat bar: rounded-rect track + rounded fill + brighter tip pixel.
     * Drops the sharp pixel-tip of {@link #statBar}.
     */
    public static void softBar(DrawContext ctx, int x, int y, int w, int h,
                               float ratio, int color) {
        ratio = Math.max(0f, Math.min(1f, ratio));
        int r = Math.max(1, h / 2);
        softFill(ctx, x, y, w, h, r, LINE);
        int fw = Math.round(w * ratio);
        if (fw > 0) {
            softFill(ctx, x, y, fw, h, r, color);
            // brighter tip
            ctx.fill(x + fw - 1, y + 1, x + fw, y + h - 1, withAlpha(TEXT, 80));
        }
    }

    /**
     * Soft-toggle: rounded-rect track + rounded knob with WOBBLE spring.
     * Eased with VoidMotion.spring for interruptible mid-slide.
     */
    public static float softToggle(String id, DrawContext ctx, int x, int y, boolean on) {
        float p = VoidMotion.spring("t:" + id, on ? 1f : 0f, VoidMotion.Preset.WOBBLE);
        int w = 36, hgt = 18, knob = 14;
        int track = mix(LINE, withAlpha(ACCENT, 60), p);
        int edge  = mix(LINE, ACCENT, p);
        softFill(ctx, x, y, w, hgt, 9, track);
        if (p > 0.05f) {
            int ea = (int) (200 * p);
            ctx.fill(x + 2, y, x + w - 2, y + 1, withAlpha(ACCENT, ea));
        }
        int kx = x + 2 + Math.round((w - knob - 4) * p);
        int kc = mix(TEXT_3, ACCENT, p);
        // knob trail (2 ghosts) — only when moving
        float vel = VoidMotion.springVel("t:" + id);
        if (Math.abs(vel) > 0.02f && !reducedMotion) {
            for (int gi = 1; gi <= 2; gi++) {
                float gp = p - vel * 0.06f * gi;
                if (gp < 0f || gp > 1f) continue;
                int gx = x + 2 + Math.round((w - knob - 4) * gp);
                softFill(ctx, gx, y + 2, knob, hgt - 4, 7,
                    withAlpha(mix(TEXT_3, ACCENT, gp), (int) (90 / gi)));
            }
        }
        softFill(ctx, kx, y + 2, knob, hgt - 4, 7, kc);
        // under-glow when on
        if (p > 0.6f) {
            int ga = (int) (80 * (p - 0.6f) / 0.4f);
            ctx.fill(kx - 1, y + hgt, kx + knob + 1, y + hgt + 2, withAlpha(ACCENT, ga));
        }
        return p;
    }

    /**
     * Soft button: rounded fill + border, spring-eased hover, press-shift.
     * Returns eased hover 0..1.
     */
    public static float softButton(String id, DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
                                   String label, boolean hovered, boolean enabled) {
        float hv = VoidMotion.spring("b:" + id, enabled && hovered ? 1f : 0f);
        int r = Math.min(h / 2, 6);
        int fill = enabled ? mix(SURFACE, SURFACE_2, hv) : SURFACE;
        int line = enabled ? mix(LINE, ACCENT, hv) : LINE;
        softPanel(ctx, x, y, w, h, r, fill, line);
        if (hv > 0.02f) softFocusRing(ctx, x - 1, y - 1, w + 2, h + 2, r + 1, ACCENT, hv * 0.7f);
        int tc = enabled ? mix(TEXT_2, TEXT, hv) : TEXT_3;
        ctx.drawCenteredTextWithShadow(tr, label, x + w / 2, y + (h - 8) / 2, tc);
        return hv;
    }

    /**
     * Soft slider: hairline track + rounded fill + soft circular handle.
     */
    public static void softSlider(DrawContext ctx, int x, int y, int w, int h,
                                  float value, int bgColor, int fillColor) {
        value = Math.max(0f, Math.min(1f, value));
        int trackY = y + h / 2;
        hairlineH(ctx, x, trackY, w, LINE);
        int fw = Math.round(w * value);
        if (fw > 0) hairlineH(ctx, x, trackY, fw, fillColor);
        // soft handle (5x10 rounded rect)
        int kx = x + fw - 5;
        softFill(ctx, Math.max(x, kx), trackY - 5, 10, 10, 4, TEXT);
    }

    /**
     * Soft checkbox: rounded-rect track with rounded inner check.
     */
    public static void softCheckbox(DrawContext ctx, int x, int y, boolean checked) {
        int r = 3;
        int fillC = checked ? withAlpha(ACCENT, 40) : SURFACE;
        int borderC = checked ? ACCENT : LINE;
        softPanel(ctx, x, y, 14, 14, r, fillC, borderC);
        if (checked) VoidGlyphs.draw(ctx, VoidGlyphs.G.CHECK, x + 3, y + 3, 1, ACCENT);
    }

    /**
     * Soft chip tag: rounded-rect backdrop + accent top/bottom rule + label.
     * Replaces {@link #chip}.
     */
    public static void softChip(DrawContext ctx, TextRenderer tr, int x, int y, String text, int color) {
        int tw = tr.getWidth(text);
        int r = 6;
        softFill(ctx, x, y, tw + 8, 12, r, withAlpha(color, 32));
        ctx.fill(x + 2, y, x + tw + 6, y + 1, withAlpha(color, 110));
        ctx.fill(x + 2, y + 11, x + tw + 6, y + 12, withAlpha(color, 110));
        ctx.drawTextWithShadow(tr, text, x + 4, y + 2, color);
    }

    // ============================== PULSE: KEYCAP / BADGE / HINT ==============================
    // OBSIDIAN_HAND Wave 1 (PULSE): affordances players can see. The keycap
    // is a tiny rounded-rect with a glyph in it (like a keycap sticker);
    // badges and hints are sibling primitives for tag-like and inline-help
    // usage. All three follow the soft-* family: SURFACE alpha + accent top
    // rule + small label.

    /**
     * Small keycap-shaped tag: rounded-rect border with a 1px top highlight
     * and a centered 1-char glyph. The "sticker" you see on a physical
     * keyboard key. Pass {@code label == null} or {@code "—"} for the
     * "unbound" placeholder.
     */
    public static void softKeycap(DrawContext ctx, TextRenderer tr, int x, int y, String label) {
        boolean unbound = label == null || label.isBlank() || label.equals("-") || label.equals("\u2014");
        String text = unbound ? "\u2014" : label.toUpperCase(Locale.ROOT);
        int tw = tr.getWidth(text);
        int w = Math.max(13, tw + 8);
        int h = 13;
        int r = 4;
        int fill = unbound ? mix(SURFACE, BG, 0.4f) : SURFACE_2;
        int border = unbound ? LINE : ACCENT_DIM;
        softFill(ctx, x, y, w, h, r, fill);
        // 1px outline
        ctx.fill(x, y, x + w, y + 1, withAlpha(border, 180));
        ctx.fill(x, y + h - 1, x + w, y + h, withAlpha(border, 140));
        ctx.fill(x, y + 1, x + 1, y + h - 1, withAlpha(border, 140));
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, withAlpha(border, 140));
        // 1px top highlight
        ctx.fill(x + 2, y + 1, x + w - 2, y + 2, withAlpha(TEXT, 28));
        int textColor = unbound ? TEXT_3 : TEXT_2;
        ctx.drawText(tr, text, x + (w - tw) / 2, y + (h - 9) / 2 + 1, textColor, false);
    }

    /** Convenience overload: anchor the keycap at a fixed vertical center. */
    public static void softKeycap(DrawContext ctx, TextRenderer tr, int x, int yCenter, String label, int heightHint) {
        softKeycap(ctx, tr, x, yCenter - 6, label);
    }

    /**
     * Soft badge: a status pill (e.g., "ON", "OFF", "BUSY") with an accent
     * stripe. The label is drawn in TEXT; the chip body uses {@code color}
     * at 18% alpha so the stripe is the loud part.
     */
    public static void softBadge(DrawContext ctx, TextRenderer tr, int x, int y, String label, int color) {
        int tw = tr.getWidth(label);
        int w = tw + 12;
        int h = 14;
        int r = 7;
        softFill(ctx, x, y, w, h, r, withAlpha(color, 40));
        // accent stripe on the leading edge
        ctx.fill(x + 2, y + 3, x + 3, y + h - 3, color);
        ctx.drawText(tr, label, x + 7, y + (h - 9) / 2 + 1, TEXT, false);
    }

    /**
     * Soft inline hint: a small subdued chip for one-line hints like
     * "Press M to toggle modules" or "drop a schematic file here".
     * Lighter than {@link #softChip}; uses TEXT_3 to avoid competing with
     * primary labels.
     */
    public static void softHint(DrawContext ctx, TextRenderer tr, int x, int y, String text, int color) {
        int tw = tr.getWidth(text);
        int w = tw + 10;
        int h = 11;
        int r = 5;
        softFill(ctx, x, y, w, h, r, withAlpha(BG, 180));
        // top hairline + bottom hairline
        ctx.fill(x + 3, y, x + w - 3, y + 1, withAlpha(color, 70));
        ctx.fill(x + 3, y + h - 1, x + w - 3, y + h, withAlpha(color, 40));
        ctx.drawText(tr, text, x + 5, y + (h - 9) / 2 + 1, TEXT_3, false);
    }

    /**
     * Soft panel — hover-soft. Panel whose border + bg pulse on hover via the
     * micro-interaction engine. Returns eased hover 0..1.
     */
    public static float softPanelHover(String id, DrawContext ctx, int x, int y, int w, int h,
                                       boolean hovered, boolean accentWhenActive) {
        float hv = ease("p:" + id, hovered ? 1f : 0f);
        int fill = mix(SURFACE, SURFACE_2, hv);
        int line = mix(LINE, ACCENT_DIM, hv);
        if (accentWhenActive) line = mix(line, ACCENT, 0.55f);
        softPanel(ctx, x, y, w, h, 6, fill, line);
        if (hv > 0.02f) softFocusRing(ctx, x - 1, y - 1, w + 2, h + 2, 7, ACCENT, hv * 0.6f);
        return hv;
    }

    /**
     * Signature soft corner brackets. Arms scale with progress p (0..1).
     * Replaces sharp `brackets` for migration use; softly rounded ends.
     */
    public static void brackets(DrawContext ctx, int x, int y, int w, int h,
                                int len, int color, float p) {
        p = Math.max(0f, Math.min(1f, p));
        if (p <= 0f) return;
        int L = Math.round(len * p);
        int a = withAlpha(color, (int) (255 * (0.55f + 0.45f * p)));
        int x2 = x + w - 1, y2 = y + h - 1;
        // TL
        ctx.fill(x, y, x + L, y + 1, a); ctx.fill(x, y, x + 1, y + L, a);
        // TR
        ctx.fill(x2 - L + 1, y, x2 + 1, y + 1, a); ctx.fill(x2, y, x2 + 1, y + L, a);
        // BL
        ctx.fill(x, y2 - L + 1, x + 1, y2 + 1, a); ctx.fill(x, y2, x + L, y2 + 1, a);
        // BR
        ctx.fill(x2 - L + 1, y2, x2 + 1, y2 + 1, a); ctx.fill(x2, y2 - L + 1, x2 + 1, y2 + 1, a);
    }

    public static void hairlineH(DrawContext ctx, int x, int y, int w, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
    }

    public static void hairlineV(DrawContext ctx, int x, int y, int h, int color) {
        ctx.fill(x, y, x + 1, y + h, color);
    }

    public static void drawGradient(DrawContext ctx, int x, int y, int w, int h, int colorStart, int colorEnd) {
        ctx.fillGradient(x, y, x + w, y + h, colorStart, colorEnd);
    }

    /** Shared Deep Void screen foundation for every player-facing screen. */
    public static void voidBackdrop(DrawContext ctx, int width, int height) {
        ctx.fill(0, 0, width, height, VOID);
        VoidConfig.VisualConfig visuals = VoidConfig.getInstance().visuals;
        float intensity = visuals == null ? 1f : visuals.backgroundIntensity;
        float starAlpha = 0.72f * (visuals == null ? 1f : visuals.starfieldIntensity);
        starfield(ctx, width, height, starAlpha);
        gridPerspective(ctx, width, height, 0.016f * intensity);
        if (visuals == null || !visuals.reducedParticles) fallingStar(ctx, width, height);
        eventHorizon(ctx, width, height, intensity);
        // Keep the bottom genuinely bottomless and the edges visually quiet.
        drawGradient(ctx, 0, (int) (height * 0.62f), width, (int) (height * 0.38f),
            0x00000000, withAlpha(VOID, 110));
        drawGradient(ctx, 0, 0, width, 18, withAlpha(VOID, 90), 0x00000000);
    }

    // ================= BACKDROP =================

    /** Static seeded starfield. Zero per-frame allocation, zero flicker. */
    public static void starfield(DrawContext ctx, int width, int height, float masterAlpha) {
        if (masterAlpha <= 0.01f) return;
        ensureStarfieldCache(width, height);
        for (int i = 0; i < STAR_COUNT; i++) {
            int tier = STARS[i*4+2];
            int a = switch (tier) {
                case 2 -> 150; case 1 -> 80; default -> 38;
            };
            ctx.fill(projectedX[i], projectedY[i], projectedX[i] + 1, projectedY[i] + 1, withAlpha(TEXT, (int) (a * masterAlpha)));
        }
    }

    /** Slow ambient perspective grid. The ONE allowed backdrop animation. */
    public static void gridPerspective(DrawContext ctx, int width, int height, float alpha01) {
        if (alpha01 <= 0.002f || reducedMotion) return;
        int cx = width / 2;
        float scroll = (animTime * 9f);
        int spacing = 90;
        int off = (int) (scroll % spacing);

        // horizontals accelerating toward viewer
        for (int i = -1; i < height / spacing + 2; i++) {
            int row = i * spacing + off;
            if (row < 0 || row >= height) continue;
            float depth = 1f - (row / (float) height);
            int a = (int) (26 * alpha01 * (0.35f + 0.65f * depth));
            ctx.fill(0, row, width, row + 1, withAlpha(ACCENT, a));
        }
        // verticals fanning slightly
        for (int i = -6; i <= 6; i++) {
            int x = cx + i * (width / 7);
            if (x < 0 || x >= width) continue;
            int a = (int) (20 * alpha01 * (1f - Math.abs(i) / 8f));
            ctx.fill(x, 0, x + 1, height, withAlpha(ACCENT, a));
        }
    }

    // ================= SHARED EFFECTS (VISUAL_OVERHAUL §3) =================

    // ---- A02 falling star: 1px white streak ~30° off vertical, 400ms, every 15–30s ----
    private static final Random FS_RND = new Random(0x00D4AAAL);
    private static long fsNextAt = 0L;
    private static boolean fsActive = false;
    private static float fsX, fsY;
    private static long fsStart;
    private static int fsLastQuad = -1, fsQuad;
    private static int fsDir = 1;

    /** Ambient identity piece. Call every frame from any screen backdrop. */
    public static void fallingStar(DrawContext ctx, int width, int height) {
        if (reducedMotion) return;
        long now = System.currentTimeMillis();
        if (!fsActive) {
            if (fsNextAt == 0L) {
                fsNextAt = now + 5000L + FS_RND.nextInt(10000);   // first sighting soon
            } else if (now >= fsNextAt) {
                do { fsQuad = FS_RND.nextInt(4); } while (fsQuad == fsLastQuad); // never same quadrant twice
                fsLastQuad = fsQuad;
                fsX = (fsQuad % 2) * (width * 0.5f) + 10f + FS_RND.nextFloat() * Math.max(20f, width * 0.5f - 50f);
                fsY = height * 0.05f + FS_RND.nextFloat() * height * 0.25f;
                fsDir = FS_RND.nextBoolean() ? 1 : -1;
                fsStart = now;
                fsActive = true;
            }
            return;
        }
        long age = now - fsStart;
        float t = age / 400f;
        if (t >= 1f) { fsActive = false; fsNextAt = now + 15000L + FS_RND.nextInt(15000); return; }
        float vx = 0.42f * fsDir, vy = 0.73f;                     // ~30° from vertical
        float hx = fsX + vx * age, hy = fsY + vy * age;
        float env = t < 0.12f ? t / 0.12f : t > 0.72f ? (1f - t) / 0.28f : 1f;
        for (int i = 0; i < 10; i++) {                            // tail: 10 decaying pixels upstream
            int a = (int) (210 * env * (1f - i / 10f) * (1f - i / 10f));
            if (a <= 3) continue;
            ctx.fill(Math.round(hx - vx * i * 3f), Math.round(hy - vy * i * 3f),
                     Math.round(hx - vx * i * 3f) + 1, Math.round(hy - vy * i * 3f) + 1,
                     withAlpha(TEXT, a));
        }
        ctx.fill(Math.round(hx), Math.round(hy), Math.round(hx) + 1, Math.round(hy) + 1,
                 withAlpha(0xFFFFFF, (int) (235 * env)));          // white-hot head
    }

    private static final String DECODE_GLYPHS = "!<>-_\\/[]{}=+*^?#____";

    /**
     * X01 decode/scramble-resolve: random glyphs cycle, locking left-to-right
     * over durMs (500ms canonical), once per open (caller resets the namespace).
     */
    public static void decodeText(DrawContext ctx, TextRenderer tr, String ns, String text,
                                  int x, int y, int color, boolean centered, long durMs) {
        float p = VoidMotion.progress("x01:" + ns, 0L, durMs);
        if (p >= 1f || reducedMotion) {
            if (centered) ctx.drawCenteredTextWithShadow(tr, text, x, y, color);
            else ctx.drawTextWithShadow(tr, text, x, y, color);
            return;
        }
        long step = System.currentTimeMillis() / 45L;
        int lock = (int) (p * text.length());
        int hs = ns.hashCode();
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ' || i < lock) { sb.append(c); continue; }
            int h = (hs * 31 + i * 7 + (int) step);
            h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
            sb.append(DECODE_GLYPHS.charAt(Math.abs(h) % DECODE_GLYPHS.length()));
        }
        String scrambled = sb.toString();
        int dx = centered ? x - (tr.getWidth(scrambled) - tr.getWidth(text)) / 2 : x;
        ctx.drawTextWithShadow(tr, scrambled, dx, y, color);
    }

    /**
     * D02/S04 droplet: 2px accent pixel sheds from a point, falls fallPx
     * accelerating, fades. Arm with {@code VoidMotion.restart("drip:" + key)}
     * on the triggering event (value increase, logo line finished).
     */
    public static void drip(DrawContext ctx, String key, int x, int y, int fallPx, long durMs, int color) {
        float p = VoidMotion.progress("drip:" + key, 0L, durMs);
        if (p <= 0f || p >= 1f) return;
        if (p > 0f && p < 0.08f) com.voidclient.ui.sound.SoundManager.getInstance().playDrip();
        int dy = Math.round(fallPx * p * p);
        ctx.fill(x, y + dy, x + 2, y + dy + 2, withAlpha(color, (int) (225 * (1f - p))));
    }

    // ================= COMPONENTS =================

    /**
     * Panel with hover micro-interactions baked in. Soft rounded variant.
     * id must be unique per instance. Returns eased hover 0..1.
     */
    public static float panel(String id, DrawContext ctx, int x, int y, int w, int h,
                              boolean hovered, boolean accentWhenActive) {
        float hv = ease("p:" + id, hovered ? 1f : 0f);
        int fill  = mix(SURFACE, SURFACE_2, hv);
        int line  = mix(LINE, ACCENT_DIM, hv);
        if (accentWhenActive) line = mix(line, ACCENT, 0.55f);
        softPanel(ctx, x, y, w, h, 6, fill, line);
        // focus/hover soft ring
        if (hovered || hv > 0.02f) softFocusRing(ctx, x - 1, y - 1, w + 2, h + 2, 7, ACCENT, hovered ? 1f : hv * 0.6f);
        return hv;
    }

    /**
     * Full button. Handles press-shift, hover brighten, brackets, glyph, label.
     */
    public static void button(String id, DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
                              String label, boolean hovered, boolean enabled) {
        float hv = ease("b:" + id, enabled && hovered ? 1f : 0f);
        int fill = enabled ? mix(SURFACE, SURFACE_2, hv) : SURFACE;
        int line = enabled ? mix(LINE, ACCENT, hv) : LINE;
        softPanel(ctx, x, y, w, h, 8, fill, line);
        if (hv > 0.02f) softFocusRing(ctx, x - 1, y - 1, w + 2, h + 2, 10, ACCENT, hv);
        int tc = enabled ? mix(TEXT_2, TEXT, hv) : TEXT_3;
        ctx.drawCenteredTextWithShadow(tr, label, x + w / 2, y + (h - 8) / 2, tc);
    }

    /** T07 — disabled toggle: gray, desaturated, no spring. */
    public static float toggleDisabled(String id, DrawContext ctx, int x, int y) {
        int w = 36, hgt = 18, knob = 14;
        chamferFill(ctx, x, y, w, hgt, 4, mix(LINE, TEXT_3, 0.35f));
        chamferFill(ctx, x + 2, y + 2, knob, hgt - 4, 3, TEXT_3);
        return 0f;
    }

    /**
     * Self-animating toggle switch. Knob rides a WOBBLE spring (T01: real
     * overshoot past track end, interruptible mid-slide).
     * Returns eased state for callers wanting extra fx.
     */
    public static float toggle(String id, DrawContext ctx, int x, int y, boolean on) {
        float p = VoidMotion.spring("t:" + id, on ? 1f : 0f, VoidMotion.Preset.WOBBLE);
        int w = 36, hgt = 18, knob = 14;
        int track = mix(LINE, withAlpha(ACCENT, 60), p);
        int edge  = mix(LINE, ACCENT, p);
        chamferFill(ctx, x, y, w, hgt, 4, track);
        // accent edge when on-ish
        if (p > 0.05f) {
            int ea = (int) (200 * p);
            ctx.fill(x + 1, y, x + w - 1, y + 1, withAlpha(ACCENT, ea));
        }
        int kx = x + 2 + Math.round((w - knob - 4) * p);
        int kc = mix(TEXT_3, ACCENT, p);
        // T03 knob trail — 2 ghosts at previous positions while the knob moves
        float vel = VoidMotion.springVel("t:" + id);
        if (Math.abs(vel) > 0.02f && !reducedMotion) {
            for (int gi = 1; gi <= 2; gi++) {
                float gp = p - vel * 0.06f * gi;
                if (gp < 0f || gp > 1f) continue;
                int gx = x + 2 + Math.round((w - knob - 4) * gp);
                chamferFill(ctx, gx, y + 2, knob, hgt - 4, 3,
                    withAlpha(mix(TEXT_3, ACCENT, gp), (int) (90 / gi)));
            }
        }
        chamferFill(ctx, kx, y + 2, knob, hgt - 4, 3, kc);
        // T04 under-glow — ON state blooms beneath the knob
        if (p > 0.6f) {
            int ga = (int) (80 * (p - 0.6f) / 0.4f);
            ctx.fill(kx - 1, y + hgt, kx + knob + 1, y + hgt + 2, withAlpha(ACCENT, ga));
        }
        return p;
    }

    /** Stat bar: track + semantic fill + brighter tip pixel. */
    public static void statBar(DrawContext ctx, int x, int y, int w, int h, float ratio, int color) {
        ratio = Math.max(0f, Math.min(1f, ratio));
        chamferFill(ctx, x, y, w, h, Math.max(1, h / 2 - 1), LINE);
        int fw = Math.round(w * ratio);
        if (fw > 0) {
            chamferFill(ctx, x, y, fw, h, Math.max(1, h / 2 - 1), color);
            ctx.fill(x + fw - 1, y, x + fw, y + h, mix(color, TEXT, 0.45f));
        }
    }

    /** Semantic chip tag: [RUNNING]. */
    public static void chip(DrawContext ctx, TextRenderer tr, int x, int y, String text, int color) {
        int tw = tr.getWidth(text);
        chamferFill(ctx, x, y, tw + 8, 12, 3, withAlpha(color, 32));
        ctx.fill(x + 2, y, x + tw + 6, y + 1, withAlpha(color, 110));
        ctx.fill(x + 2, y + 11, x + tw + 6, y + 12, withAlpha(color, 110));
        ctx.drawTextWithShadow(tr, text, x + 4, y + 2, color);
    }

    /** Section header: rule ─ LABEL ─ rule. */
    public static void sectionHeader(DrawContext ctx, TextRenderer tr, int centerX, int y, String label) {
        int tw = tr.getWidth(label);
        int gap = 8;
        int half = (tw + gap * 2) / 2 + 6;
        hairlineH(ctx, centerX - half - 40, y + 4, 40, LINE);
        hairlineH(ctx, centerX + half + 0, y + 4, 40, LINE);
        ctx.drawCenteredTextWithShadow(tr, label, centerX, y, ACCENT);
    }

    /** Tooltip with hover delay handled by caller tracking hover time. */
    public static void tooltip(DrawContext ctx, TextRenderer tr, java.util.List<String> lines, int mx, int my) {
        int w = 0;
        for (String l : lines) w = Math.max(w, tr.getWidth(l));
        w += 12;
        int h = lines.size() * 11 + 8;
        int x = Math.min(mx + 10, MinecraftClient.getInstance().getWindow().getScaledWidth() - w - 4);
        int y = Math.max(4, my - h - 6);
        chamferPanel(ctx, x, y, w, h, 4, withAlpha(BG, 245), withAlpha(ACCENT, 120));
        for (int i = 0; i < lines.size(); i++) {
            ctx.drawTextWithShadow(tr, lines.get(i), x + 6, y + 5 + i * 11, i == 0 ? TEXT : TEXT_2);
        }
    }

    // ================= LEGACY API (aliased internals) =================

    /** Legacy. Now renders CHAMFERED — global visual upgrade for unmigrated screens. */
    public static void drawRoundedRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        softFill(ctx, x, y, w, h, Math.min(radius, 5), color);
    }

    /** Soft rounded border+fill. */
    public static void drawRoundedRectWithBorder(DrawContext ctx, int x, int y, int w, int h,
                                                 int radius, int fill, int border) {
        softPanel(ctx, x, y, w, h, Math.min(radius, 5), fill, border);
    }

    /** Legacy name. Now: soft outer glow ring via layered translucent borders. */
    public static void drawGlowBorder(DrawContext ctx, int x, int y, int w, int h, int color, float intensity) {
        int a = (int) (70 * Math.max(0f, Math.min(1f, intensity)));
        ctx.fill(x - 1, y - 1, x + w + 1, y, withAlpha(color, a / 2));
        ctx.fill(x - 1, y + h, x + w + 1, y + h + 1, withAlpha(color, a / 2));
        ctx.fill(x - 1, y, x, y + h, withAlpha(color, a / 2));
        ctx.fill(x + w, y, x + w + 1, y + h, withAlpha(color, a / 2));
        brackets(ctx, x - 2, y - 2, w + 4, h + 4, 6, color, Math.max(0.35f, intensity));
    }

    /** Legacy toggle signature preserved. */
    public static void drawToggle(DrawContext ctx, int x, int y, boolean enabled, float animProgress) {
        float p = reducedMotion ? (enabled ? 1f : 0f) : animProgress;
        int w = 40, hgt = 20, knob = 16;
        int track = mix(LINE, withAlpha(ACCENT, 60), p);
        chamferFill(ctx, x, y, w, hgt, 4, track);
        if (p > 0.05f) ctx.fill(x + 1, y, x + w - 1, y + 1, withAlpha(ACCENT, (int) (210 * p)));
        int kx = x + 2 + Math.round((w - knob - 4) * p);
        chamferFill(ctx, kx, y + 2, knob, hgt - 4, 3, mix(TEXT_3, ACCENT, p));
    }

    public static void drawProgressBar(DrawContext ctx, int x, int y, int w, int h,
                                       float value, int bgColor, int fillColor) {
        statBar(ctx, x, y, w, Math.max(h, 4), value, fillColor);
    }

    public static void drawSlider(DrawContext ctx, int x, int y, int w, int h,
                                  float value, int bgColor, int fillColor) {
        value = Math.max(0f, Math.min(1f, value));
        hairlineH(ctx, x, y + h / 2, w, LINE);
        int fw = Math.round(w * value);
        if (fw > 0) hairlineH(ctx, x, y + h / 2, fw, fillColor);
        int kx = x + fw - 5;
        chamferFill(ctx, Math.max(x, kx), y + h / 2 - 5, 10, 10, 2, TEXT);
    }

    public static void drawCheckbox(DrawContext ctx, int x, int y, boolean checked) {
        chamferPanel(ctx, x, y, 14, 14, 3, checked ? withAlpha(ACCENT, 40) : SURFACE,
                     checked ? ACCENT : LINE);
        if (checked) VoidGlyphs.draw(ctx, VoidGlyphs.G.CHECK, x + 3, y + 3, 1, ACCENT);
    }

    @SuppressWarnings("unused")
    public static void drawDropdown(DrawContext ctx, int x, int y, int w, int h,
                                    String value, boolean open) {
        chamferPanel(ctx, x, y, w, h, 4, SURFACE, LINE);
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        if (value != null) ctx.drawTextWithShadow(tr, value, x + 6, y + (h - 8) / 2, TEXT);
        VoidGlyphs.draw(ctx, VoidGlyphs.G.PRESETS, x + w - 12, y + (h - 8) / 2, 1, TEXT_2);
    }

    /** Legacy tooltip signature. */
    public static void drawTooltip(DrawContext ctx, java.util.List<String> lines, int x, int y) {
        tooltip(ctx, MinecraftClient.getInstance().textRenderer, lines, x, y);
    }

    // ================= TEXT =================

    /**
     * UI font. Custom TTF wiring lands via the voidfall-theme pack
     * (global minecraft:default override) — Java side stays vanilla-safe.
     */
    public static TextRenderer font() {
        return MinecraftClient.getInstance().textRenderer;
    }

    /** Display font (Russo One) — same delivery path as font(); falls back cleanly. */
    public static TextRenderer fontDisplay() {
        return font();
    }

    /** Bottomless receiver for the starfall. */
    public static void eventHorizon(DrawContext ctx, int width, int height, float intensity) {
        if (intensity <= 0.01f) return;
        int horizonY = Math.round(height * 0.72f);
        drawGradient(ctx, 0, horizonY, width, height - horizonY,
            withAlpha(0x0B0D11, (int) (95 * intensity)), withAlpha(VOID, (int) (235 * intensity)));
        hairlineH(ctx, 0, horizonY, width, withAlpha(TEXT, (int) (22 * intensity)));
        hairlineH(ctx, width / 5, horizonY + 2, width * 3 / 5,
            withAlpha(ACCENT_HI, (int) (12 * intensity)));
    }

    /** Text styled with the resource-pack Russo One title face when available. */
    public static Text displayText(String value) {
        return Text.literal(value).setStyle(net.minecraft.text.Style.EMPTY.withFont(DISPLAY_FONT));
    }

    /** Minimal glow: accent underlay pass at low alpha. Sparingly! */
    public static void drawGlowText(DrawContext ctx, String text, int x, int y, int color, float intensity) {
        TextRenderer tr = font();
        boolean reducedGlow = false;
        try { reducedGlow = VoidConfig.getInstance().visuals != null && VoidConfig.getInstance().visuals.reducedGlow; }
        catch (Exception ignored) {}
        if (intensity > 0.03f && !reducedMotion && !reducedGlow) {
            int ga = (int) (90 * Math.min(1f, intensity));
            ctx.drawTextWithShadow(tr, text, x, y, withAlpha(color, ga));
        }
        ctx.drawTextWithShadow(tr, text, x, y, color);
    }

    public static void drawCenteredGlowText(DrawContext ctx, String text, int centerX, int y,
                                            int color, float intensity) {
        TextRenderer tr = font();
        int x = centerX - tr.getWidth(text) / 2;
        drawGlowText(ctx, text, x, y, color, intensity);
    }

    /** Display-font centered title (Russo One). */
    public static void drawTitle(DrawContext ctx, String text, int centerX, int y, int color) {
        TextRenderer tr = fontDisplay();
        Text styled = displayText(text);
        ctx.drawTextWithShadow(tr, styled, centerX - tr.getWidth(styled) / 2, y, color);
    }

    /** P7 tabular numbers — fixed 6px advance per digit, no dancing (VISUAL_ROADMAP §8). */
    public static void drawTabular(DrawContext ctx, TextRenderer tr, String text, int x, int y, int color) {
        int adv = 6;
        int cx = x;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String s = String.valueOf(c);
            int w = tr.getWidth(s);
            // center each glyph in its 6px cell
            int ox = cx + (adv - w) / 2;
            ctx.drawTextWithShadow(tr, s, ox, y, color);
            cx += adv;
        }
    }
    public static int tabularWidth(String text) { return text.length() * 6; }
}
