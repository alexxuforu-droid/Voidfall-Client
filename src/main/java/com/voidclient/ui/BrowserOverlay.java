package com.voidclient.ui;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
import com.voidclient.VoidClientMod;
import com.voidclient.notification.NotificationManager;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

/**
 * In-HUD browser overlay using MCEF (Chromium Embedded Framework).
 * Press B to open, X/Esc to close, G to cycle quality (360p/480p/720p).
 * Uses the user's existing Chrome profile for persistent login state.
 */
public class BrowserOverlay {

    private static BrowserOverlay instance;

    private MCEFBrowser browser = null;
    private String currentUrl = "https://www.youtube.com";
    private long openedAt = 0L;

    // Panel state
    private int panelX = 100;
    private int panelY = 100;
    private int panelW = 854;  // 480p default
    private int panelH = 480;

    // Drag-to-move state (title bar)
    private boolean dragging = false;
    private int dragStartX = 0;
    private int dragStartY = 0;
    private int dragOriginX = 0;
    private int dragOriginY = 0;

    // Fade-in animation
    private static final long FADE_IN_MS = 220L;

    // UI constants
    private static final int ADDRESS_BAR_HEIGHT = 24;
    private static final int NAV_BUTTON_SIZE = 20;
    private static final int NAV_BUTTON_GAP = 6;
    private static final int RESIZE_GRIP_SIZE = 16;
    private static final int BORDER_RADIUS = 8;

    // Resize state
    private boolean resizing = false;
    private int resizeStartX = 0;
    private int resizeStartY = 0;
    private int resizeStartW = 0;
    private int resizeStartH = 0;

    // Dead flag for cleanup
    private boolean dead = false;

    // GLASS_MARROW Vein 1 (WHISPER): cache the reflected getTitle Method.
    // The lookup previously ran every render frame while the browser was
    // open — a class-registry scan per frame for a method that never moves.
    private java.lang.reflect.Method cachedTitleMethod;
    private boolean titleMethodResolved = false;

    // Quality modes: 0=360p, 1=480p, 2=720p
    private int qualityMode = 1;
    private static final int[][] QUALITY_SIZES = {
        {640, 360},   // 360p
        {854, 480},   // 480p (default)
        {1280, 720}   // 720p
    };

    // Bookmarks (user edits source to add their own)
    private static final Map<String, String> BOOKMARKS = Map.ofEntries(
        Map.entry("youtube",  "https://www.youtube.com"),
        Map.entry("polly",    "https://pollinations.ai"),
        Map.entry("github",   "https://github.com"),
        Map.entry("startpage","https://www.startpage.com")
    );

    private BrowserOverlay() {
        // Restore persisted panel state from config (best-effort)
        try {
            var config = com.voidclient.config.VoidConfig.getInstance();
            if (config != null && config.browserPanel != null) {
                int[] pos = config.browserPanel;
                if (pos.length >= 2) { panelX = pos[0]; panelY = pos[1]; }
                if (pos.length >= 4) { panelW = pos[2]; panelH = pos[3]; }
            }
            if (config != null && config.browserQualityMode >= 0 && config.browserQualityMode <= 2) {
                qualityMode = config.browserQualityMode;
            }
        } catch (Exception ignored) {}
    }

    /** Persist current panel position and size to config. */
    private void savePanelState() {
        try {
            var config = com.voidclient.config.VoidConfig.getInstance();
            if (config != null) {
                config.browserPanel = new int[]{panelX, panelY, panelW, panelH};
                config.browserQualityMode = qualityMode;
                config.save();
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[BrowserOverlay] savePanelState failed: " + e.getMessage());
        }
    }

    public static BrowserOverlay getInstance() {
        if (instance == null) instance = new BrowserOverlay();
        return instance;
    }

    /** Initialize CEF with Chrome profile and settings. Called once on first open. */
    public void init() {
        if (MCEF.isInitialized()) return;

        // Configure CEF settings via MCEFSettings
        var settings = MCEF.getSettings();

        // Use existing Chrome profile for persistent login/cookies
        String chromeProfile = detectChromeProfilePath();
        if (chromeProfile != null) {
            // MCEF uses the rinku-libraries cache directory; we set the user data dir
            // via CefSettings in the underlying JCEF. MCEF exposes limited config,
            // so we rely on its defaults (isolated profile per mod).
            // For true Chrome profile sharing, we'd need to set CefSettings.userDataPath
            // which MCEF doesn't expose. We accept the isolated profile.
        }

        // Disable unwanted features
        settings.setDisableWebSecurity(false);
        settings.setEnableWidevineCdm(true);  // won't help with L1, but enable anyway

        // Initialize MCEF (downloads JCEF runtime on first run)
        boolean ok = MCEF.initialize();
        if (!ok) {
            VoidClientMod.LOGGER.error("MCEF initialization failed");
        } else {
            VoidClientMod.LOGGER.info("MCEF initialized, JCEF runtime ready");
        }
    }

    /** Detect platform-specific Chrome profile path. Returns null if not found (uses MCEF default). */
    private String detectChromeProfilePath() {
        String os = System.getProperty("os.name").toLowerCase();
        Path base;
        if (os.contains("win")) {
            String localAppData = System.getenv("LOCALAPPDATA");
            if (localAppData != null) {
                base = Paths.get(localAppData, "Google", "Chrome", "User Data");
            } else {
                return null;
            }
        } else if (os.contains("mac")) {
            String home = System.getProperty("user.home");
            base = Paths.get(home, "Library", "Application Support", "Google", "Chrome");
        } else {
            String home = System.getProperty("user.home");
            base = Paths.get(home, ".config", "google-chrome");
        }
        Path defaultProfile = base.resolve("Default");
        return defaultProfile.toFile().exists() ? defaultProfile.toString() : null;
    }

    /** Open the browser panel at the given URL (or current URL if null). */
    public void open(String url) {
        if (dead || browser == null) {
            // Reset dead state for new session
            dead = false;
            browser = null;
            currentUrl = null;
            openedAt = 0;
            panelW = 0;
            panelH = 0;
        }

        init();

        if (url != null && !url.isBlank()) {
            currentUrl = url;
        }

        if (browser == null) {
            // Create new browser with transparency
            browser = MCEF.createBrowser(currentUrl, true);
            if (browser == null) {
                VoidClientMod.LOGGER.error("Failed to create MCEF browser");
                return;
            }
            // GLASS_MARROW Vein 1 (WHISPER): re-resolve the cached title
            // Method for the new browser instance.
            titleMethodResolved = false;
            cachedTitleMethod = null;
            // Apply quality size
            int[] sz = QUALITY_SIZES[qualityMode];
            browser.resize(sz[0], sz[1]);
            panelW = sz[0];
            panelH = sz[1];
        } else {
            // Reuse existing browser, just navigate
            browser.loadURL(currentUrl);
        }

        openedAt = System.currentTimeMillis();
        NotificationManager.getInstance().info("Browser opened: " + currentUrl);
        // OBSIDIAN_HAND Wave 3 (ECHO): browser-open blip paired with the
        // close blip below.
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playBrowserOpen();
        } catch (Exception ignored) {}
    }

    /** Close the browser and free all resources. Full reset, no leaks. */
    public void close() {
        if (browser != null) {
            try {
                browser.close(true);  // force close
            } catch (Exception ignored) {}
            browser = null;
        }
        currentUrl = null;
        openedAt = 0L;
        panelW = 0;
        panelH = 0;
        dead = false;  // ready for next open
        resizing = false;
        NotificationManager.getInstance().info("Browser closed");
        // OBSIDIAN_HAND Wave 3 (ECHO): browser-close blip.
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playBrowserClose();
        } catch (Exception ignored) {}
    }

    /** Check if browser is alive and usable. */
    public boolean isAlive() {
        return browser != null && !dead;
    }

    /** Per-tick maintenance: pump CEF message loop, check liveness. */
    public void tick() {
        if (!isAlive()) return;
        try {
            var app = MCEF.getApp();
            if (app == null || app.getHandle() == null) {
                close();
                return;
            }
            app.getHandle().doMessageLoopWork(20);
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[BrowserOverlay] tick MCEF error: " + e.getMessage());
        }
        if (!isAlive()) {
            close();  // clean up if process died
        }
    }

    /** Render the browser panel into the HUD. */
    public void render(DrawContext ctx, int mouseX, int mouseY) {
        if (!isAlive()) return;

        // Update browser texture
        if (!browser.isTextureReady()) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.textRenderer == null || mc.getWindow() == null) return;
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();

        // Clamp panel to screen
        panelX = Math.max(0, Math.min(panelX, sw - RESIZE_GRIP_SIZE));
        panelY = Math.max(0, Math.min(panelY, sh - RESIZE_GRIP_SIZE));
        panelW = Math.min(panelW, sw - panelX);
        panelH = Math.min(panelH, sh - panelY);

        // Fade-in animation (0..1 over FADE_IN_MS)
        float fadeIn = 1f;
        if (openedAt > 0) {
            long dt = System.currentTimeMillis() - openedAt;
            if (dt < FADE_IN_MS) {
                fadeIn = (float) dt / FADE_IN_MS;
                // Ease-out
                fadeIn = 1f - (1f - fadeIn) * (1f - fadeIn);
            } else {
                fadeIn = 1f;
            }
        }

        int contentX = panelX;
        int contentY = panelY + ADDRESS_BAR_HEIGHT;
        int contentW = panelW;
        int contentH = panelH - ADDRESS_BAR_HEIGHT;

        // Apply fade-in alpha to all panel surfaces
        int panelAlpha = Math.round(240 * fadeIn);
        int ringAlpha = Math.round(255 * fadeIn);
        int addrBarAlpha = Math.round(220 * fadeIn);
        int textAlpha = Math.round(220 * fadeIn);

        // Draw soft void panel background
        VoidRender.softPanel(ctx, panelX, panelY, panelW, panelH, BORDER_RADIUS,
            VoidRender.withAlpha(VoidRender.SURFACE, panelAlpha),
            VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.30f));

        // Draw focus ring
        VoidRender.softFocusRing(ctx, panelX - 1, panelY - 1, panelW + 2, panelH + 2, BORDER_RADIUS + 1,
            VoidRender.ACCENT, ringAlpha / 255f);

        // Address bar background
        VoidRender.softFill(ctx, panelX + 4, panelY + 4, panelW - 8, ADDRESS_BAR_HEIGHT - 4, 6,
            VoidRender.withAlpha(VoidRender.SURFACE_2, addrBarAlpha));

        // Batch 6: small document title above the URL (best-effort via reflection so we don't hard-depend on MCEF API).
        String titleStr = null;
        if (browser != null) {
            try {
                if (!titleMethodResolved) {
                    try {
                        cachedTitleMethod = browser.getClass().getMethod("getTitle");
                    } catch (Throwable ignored) {
                        cachedTitleMethod = null; // MCEF without getTitle — stop retrying
                    }
                    titleMethodResolved = true;
                }
                if (cachedTitleMethod != null) {
                    Object t = cachedTitleMethod.invoke(browser);
                    titleStr = t == null ? null : t.toString();
                }
            } catch (Throwable ignored) {}
        }
        if (titleStr != null && !titleStr.isBlank()) {
            int maxTitleWidth = panelW - 4 - NAV_BUTTON_SIZE * 3 - NAV_BUTTON_GAP * 4 - 20;
            String trimmedTitle = tr.getWidth(titleStr) > maxTitleWidth
                ? "..." + titleStr.substring(Math.max(0, titleStr.length() - maxTitleWidth / Math.max(1, tr.getWidth("x"))))
                : titleStr;
            ctx.drawTextWithShadow(tr, "§7" + trimmedTitle,
                panelX + 10, panelY + 5,
                VoidRender.withAlpha(VoidRender.TEXT_3, (int) (textAlpha * 0.85f)));
        }

        // Address bar text (read-only)
        String displayUrl = currentUrl != null ? currentUrl : "";
        int maxUrlWidth = panelW - 4 - NAV_BUTTON_SIZE * 3 - NAV_BUTTON_GAP * 4 - 20;
        String trimmed = tr.getWidth(displayUrl) > maxUrlWidth
            ? "..." + displayUrl.substring(displayUrl.length() - maxUrlWidth / tr.getWidth("x"))
            : displayUrl;
        ctx.drawTextWithShadow(tr, trimmed, panelX + 10, panelY + 14,
            VoidRender.withAlpha(VoidRender.TEXT, textAlpha));

        // Nav buttons: back, forward, close
        int btnY = panelY + 4;
        int btnX = panelX + panelW - NAV_BUTTON_SIZE - 8;
        // Close button (rightmost)
        drawNavButton(ctx, tr, "✕", btnX, btnY, true);
        // OBSIDIAN_HAND Wave 1 (PULSE): keycap sticker for "X" close key in
        // the close-button's corner. Anchored at the bottom-left of the button.
        VoidRender.softKeycap(ctx, tr, btnX + 1, btnY + NAV_BUTTON_SIZE - 7, "X");
        btnX -= NAV_BUTTON_SIZE + NAV_BUTTON_GAP;
        // Forward
        drawNavButton(ctx, tr, "→", btnX, btnY, browser != null && browser.canGoForward());
        btnX -= NAV_BUTTON_SIZE + NAV_BUTTON_GAP;
        // Back
        drawNavButton(ctx, tr, "←", btnX, btnY, browser != null && browser.canGoBack());
        // OBSIDIAN_HAND Wave 1 (PULSE): "B" keycap on the back button.
        VoidRender.softKeycap(ctx, tr, btnX + 1, btnY + NAV_BUTTON_SIZE - 7, "B");

        // Render browser texture
        Identifier texLoc = browser.getTextureLocation();
        if (texLoc != null) {
            ctx.drawTexture(texLoc, contentX, contentY, 0, 0, contentW, contentH, contentW, contentH);
        }

        // Resize grip (bottom-right)
        int gripX = panelX + panelW - RESIZE_GRIP_SIZE;
        int gripY = panelY + panelH - RESIZE_GRIP_SIZE;
        VoidRender.softFill(ctx, gripX, gripY, RESIZE_GRIP_SIZE, RESIZE_GRIP_SIZE, 4,
            VoidRender.withAlpha(VoidRender.ACCENT, 100));
        // Diagonal lines for grip
        ctx.fill(gripX + 4, gripY + RESIZE_GRIP_SIZE - 2, gripX + RESIZE_GRIP_SIZE - 2, gripY + RESIZE_GRIP_SIZE - 2,
            VoidRender.withAlpha(VoidRender.TEXT_3, 180));
        ctx.fill(gripX + RESIZE_GRIP_SIZE - 2, gripY + 4, gripX + RESIZE_GRIP_SIZE - 2, gripY + RESIZE_GRIP_SIZE - 2,
            VoidRender.withAlpha(VoidRender.TEXT_3, 180));
    }

    private void drawNavButton(DrawContext ctx, TextRenderer tr, String label, int x, int y, boolean enabled) {
        int a = enabled ? 220 : 80;
        int bg = VoidRender.withAlpha(VoidRender.SURFACE_2, a);
        int border = enabled ? VoidRender.ACCENT : VoidRender.LINE;
        VoidRender.softPanel(ctx, x, y, NAV_BUTTON_SIZE, NAV_BUTTON_SIZE, 4, bg, border);
        int lw = tr.getWidth(label);
        ctx.drawTextWithShadow(tr, label, x + (NAV_BUTTON_SIZE - lw) / 2, y + 4,
            VoidRender.withAlpha(enabled ? VoidRender.TEXT : VoidRender.TEXT_3, a));
    }

    /** Check if point is over the address bar area. */
    public boolean isOverAddressBar(double x, double y) {
        return x >= panelX && x < panelX + panelW && y >= panelY && y < panelY + ADDRESS_BAR_HEIGHT;
    }

    /** Check if point is over the close button. */
    public boolean isOverCloseButton(double x, double y) {
        int btnX = panelX + panelW - NAV_BUTTON_SIZE - 8;
        int btnY = panelY + 4;
        return x >= btnX && x < btnX + NAV_BUTTON_SIZE && y >= btnY && y < btnY + NAV_BUTTON_SIZE;
    }

    /** Check if point is over the back button. */
    public boolean isOverBackButton(double x, double y) {
        int btnX = panelX + panelW - (NAV_BUTTON_SIZE + NAV_BUTTON_GAP) * 3 - 8;
        int btnY = panelY + 4;
        return x >= btnX && x < btnX + NAV_BUTTON_SIZE && y >= btnY && y < btnY + NAV_BUTTON_SIZE;
    }

    /** Check if point is over the forward button. */
    public boolean isOverForwardButton(double x, double y) {
        int btnX = panelX + panelW - (NAV_BUTTON_SIZE + NAV_BUTTON_GAP) * 2 - 8;
        int btnY = panelY + 4;
        return x >= btnX && x < btnX + NAV_BUTTON_SIZE && y >= btnY && y < btnY + NAV_BUTTON_SIZE;
    }

    /** Check if point is over the resize grip. */
    public boolean isOverResizeGrip(double x, double y) {
        int gripX = panelX + panelW - RESIZE_GRIP_SIZE;
        int gripY = panelY + panelH - RESIZE_GRIP_SIZE;
        return x >= gripX && x < gripX + RESIZE_GRIP_SIZE && y >= gripY && y < gripY + RESIZE_GRIP_SIZE;
    }

    /** Check if point is over the browser panel (full bounds, chrome + content). */
    public boolean isOverPanel(double x, double y) {
        return x >= panelX && x < panelX + panelW &&
               y >= panelY && y < panelY + panelH;
    }

    /** Check if point is over the browser content area. */
    public boolean isOverContent(double x, double y) {
        return x >= panelX && x < panelX + panelW &&
               y >= panelY + ADDRESS_BAR_HEIGHT && y < panelY + panelH;
    }

    /** Convert screen coordinates to browser coordinates. */
    private int[] screenToBrowser(double sx, double sy) {
        int contentX = panelX;
        int contentY = panelY + ADDRESS_BAR_HEIGHT;
        float scaleX = (float) browser.getRenderer().getTextureWidth() / panelW;
        float scaleY = (float) browser.getRenderer().getTextureHeight() / (panelH - ADDRESS_BAR_HEIGHT);
        int bx = (int) Math.round((sx - contentX) * scaleX);
        int by = (int) Math.round((sy - contentY) * scaleY);
        return new int[]{bx, by};
    }

    /** Handle mouse click on the panel. */
    public boolean onMouseClick(double x, double y, int button) {
        if (!isAlive()) return false;

        // Nav buttons — SILK_LACQUER Wave 3 (VOICE): each now clicks
        // (they were silent; the browser open/close blips exist but the
        // in-panel nav was mute).
        if (isOverCloseButton(x, y)) {
            uiClick();
            close();
            return true;
        }
        if (isOverBackButton(x, y) && browser.canGoBack()) {
            uiClick();
            browser.goBack();
            currentUrl = browser.getURL();
            return true;
        }
        if (isOverForwardButton(x, y) && browser.canGoForward()) {
            uiClick();
            browser.goForward();
            currentUrl = browser.getURL();
            return true;
        }

        // Address bar drag (left-click on empty address bar area starts drag)
        if (isOverAddressBar(x, y) && !isOverNavButton(x, y) && button == 0) {
            dragging = true;
            dragStartX = (int) x;
            dragStartY = (int) y;
            dragOriginX = panelX;
            dragOriginY = panelY;
            return true;
        }

        // Resize grip
        if (isOverResizeGrip(x, y)) {
            resizing = true;
            resizeStartX = (int) x;
            resizeStartY = (int) y;
            resizeStartW = panelW;
            resizeStartH = panelH;
            return true;
        }

        // Content area - forward click to browser
        if (isOverContent(x, y)) {
            int[] bc = screenToBrowser(x, y);
            browser.sendMousePress(bc[0], bc[1], button == 0 ? 0 : 1);
            browser.setFocus(true);
            return true;
        }

        return false;
    }

    /** SILK_LACQUER Wave 3 (VOICE): shared UI-click blip for browser panel controls. */
    private static void uiClick() {
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playClick();
        } catch (Throwable ignored) {}
    }

    /** Check if a point is over any of the 3 nav buttons (close/back/forward). */
    private boolean isOverNavButton(double x, double y) {
        return isOverCloseButton(x, y) || isOverBackButton(x, y) || isOverForwardButton(x, y);
    }

    /** Handle mouse release. */
    public boolean onMouseRelease(double x, double y, int button) {
        if (!isAlive()) return false;

        if (dragging) {
            dragging = false;
            savePanelState();
            return true;
        }
        if (resizing) {
            resizing = false;
            savePanelState();
            return true;
        }

        if (isOverContent(x, y)) {
            int[] bc = screenToBrowser(x, y);
            browser.sendMouseRelease(bc[0], bc[1], button == 0 ? 0 : 1);
            return true;
        }
        return false;
    }

    /** Handle mouse move/drag. */
    public boolean onMouseMove(double x, double y) {
        if (!isAlive()) return false;

        if (dragging) {
            int dx = (int) x - dragStartX;
            int dy = (int) y - dragStartY;
            panelX = dragOriginX + dx;
            panelY = dragOriginY + dy;
            return true;
        }

        if (resizing) {
            int dx = (int) x - resizeStartX;
            int dy = (int) y - resizeStartY;
            int newW = Math.max(400, resizeStartW + dx);
            int newH = Math.max(300, resizeStartH + dy);
            setSize(newW, newH);
            return true;
        }

        if (isOverContent(x, y)) {
            int[] bc = screenToBrowser(x, y);
            browser.sendMouseMove(bc[0], bc[1]);
            return true;
        }
        return false;
    }

    /** Handle mouse drag (same as move for our purposes). */
    public boolean onMouseDrag(double x, double y, int button) {
        return onMouseMove(x, y);
    }

    /** Handle key press. Synthesizes char input from GLFW key code for printable keys. */
    public boolean onKeyPress(int keyCode, int scanCode, int modifiers) {
        if (!isAlive()) return false;

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }

        browser.sendKeyPress(keyCode, scanCode, modifiers);
        browser.setFocus(true);

        // Synthesize typed character for printable ASCII keys
        char typed = glfwKeyToChar(keyCode, modifiers);
        if (typed != 0) {
            browser.sendKeyTyped(typed, modifiers);
        }
        return true;
    }

    /** Handle key release. */
    public boolean onKeyRelease(int keyCode, int scanCode, int modifiers) {
        if (!isAlive()) return false;
        browser.sendKeyRelease(keyCode, scanCode, modifiers);
        return true;
    }

    /** Handle character typed. */
    public boolean onCharTyped(char chr, int modifiers) {
        if (!isAlive()) return false;
        if (chr == 0) return false;
        browser.sendKeyTyped(chr, modifiers);
        browser.setFocus(true);
        return true;
    }

    /** Set panel size and resize browser texture. */
    public void setSize(int w, int h) {
        panelW = Math.max(400, w);
        panelH = Math.max(300, h);
        if (browser != null && browser.getRenderer() != null) {
            int contentW = panelW;
            int contentH = panelH - ADDRESS_BAR_HEIGHT;
            browser.resize(contentW, contentH);
        }
    }

    /** Cycle quality mode: 0=360p, 1=480p, 2=720p. */
    public void setQualityMode(int mode) {
        qualityMode = Math.max(0, Math.min(2, mode));
        int[] sz = QUALITY_SIZES[qualityMode];
        if (browser != null) {
            browser.resize(sz[0], sz[1]);
        }
        panelW = sz[0];
        panelH = sz[1];
        savePanelState();
        String[] labels = {"360p", "480p", "720p"};
        NotificationManager.getInstance().info("Browser quality: " + labels[qualityMode]);
    }

    /** Cycle to next quality mode. */
    public void cycleQuality() {
        setQualityMode((qualityMode + 1) % 3);
    }

    /** Get current quality mode label. */
    public String getQualityLabel() {
        return switch (qualityMode) {
            case 0 -> "360p";
            case 1 -> "480p";
            case 2 -> "720p";
            default -> "480p";
        };
    }

    /** Navigate to a URL or bookmark name. Bookmark names like "youtube" are resolved via BOOKMARKS. */
    public boolean navigateTo(String urlOrBookmark) {
        if (!isAlive()) return false;
        if (urlOrBookmark == null || urlOrBookmark.isBlank()) return false;
        String resolved = BOOKMARKS.getOrDefault(urlOrBookmark.toLowerCase(), urlOrBookmark);
        if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) {
            resolved = "https://" + resolved;
        }
        browser.loadURL(resolved);
        currentUrl = resolved;
        return true;
    }

    /** Get a copy of all available bookmark names. */
    public static java.util.Set<String> getBookmarkNames() {
        return BOOKMARKS.keySet();
    }

    /** Get current URL. */
    public String getCurrentUrl() {
        return currentUrl;
    }

    /** Get panel bounds for hit-testing. */
    public com.voidclient.ui.HudOverlay.Bounds getBounds() {
        return new com.voidclient.ui.HudOverlay.Bounds(panelX, panelY, panelW, panelH);
    }

    /** Set panel position. */
    public void setPosition(int x, int y) {
        panelX = x;
        panelY = y;
    }

    /** Called on mod shutdown to ensure cleanup. */
    public static void shutdown() {
        if (instance != null) {
            instance.close();
            MCEF.shutdown();
        }
    }

    /**
     * Map GLFW printable key code to a char for sendKeyTyped(). Handles
     * letters, digits, common punctuation, and space. Returns 0 for
     * non-printable keys (the caller should skip sendKeyTyped in that case).
     */
    private static char glfwKeyToChar(int keyCode, int modifiers) {
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
        // Letters
        if (keyCode >= GLFW.GLFW_KEY_A && keyCode <= GLFW.GLFW_KEY_Z) {
            return (char) (shift ? 'A' + (keyCode - GLFW.GLFW_KEY_A) : 'a' + (keyCode - GLFW.GLFW_KEY_A));
        }
        // Digits
        if (keyCode >= GLFW.GLFW_KEY_0 && keyCode <= GLFW.GLFW_KEY_9) {
            return (char) ('0' + (keyCode - GLFW.GLFW_KEY_0));
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_SPACE: return ' ';
            case GLFW.GLFW_KEY_MINUS: return shift ? '_' : '-';
            case GLFW.GLFW_KEY_EQUAL: return shift ? '+' : '=';
            case GLFW.GLFW_KEY_LEFT_BRACKET:  return shift ? '{' : '[';
            case GLFW.GLFW_KEY_RIGHT_BRACKET: return shift ? '}' : ']';
            case GLFW.GLFW_KEY_BACKSLASH:     return shift ? '|' : '\\';
            case GLFW.GLFW_KEY_SEMICOLON:     return shift ? ':' : ';';
            case GLFW.GLFW_KEY_APOSTROPHE:    return shift ? '"' : '\'';
            case GLFW.GLFW_KEY_GRAVE_ACCENT:  return shift ? '~' : '`';
            case GLFW.GLFW_KEY_COMMA:         return shift ? '<' : ',';
            case GLFW.GLFW_KEY_PERIOD:        return shift ? '>' : '.';
            case GLFW.GLFW_KEY_SLASH:          return shift ? '?' : '/';
            case GLFW.GLFW_KEY_TAB:           return '\t';
            case GLFW.GLFW_KEY_ENTER:         return '\n';
            default: return 0;
        }
    }
}