package com.voidclient.i18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * GLASS_MARROW Vein 5 (PALM): localization scaffolding.
 *
 * <p>Ships {@code en_us} only (the plan is explicit: structure now,
 * translator pipeline later). All Voidfall UI strings CAN be routed
 * through {@link #t(String)}; new screens should, existing ones adopt
 * opportunistically. The default bundle is compiled-in via the class
 * path fallback (hardcoded map below) so a missing file never breaks
 * rendering, and {@code lang/<locale>.json} in the config dir can
 * override without a mod update.</p>
 *
 * <p>Escape-hatch rule from the plan: don't build the translator
 * pipeline, don't machine-translate — just the mechanism.</p>
 */
public final class LanguageManager {

    private LanguageManager() {}

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static volatile String locale = "en_us";
    private static volatile Map<String, String> bundle = null;

    /** The active locale tag (e.g. "en_us"). */
    public static String locale() {
        return locale;
    }

    /**
     * Switch the active locale and (re)load its bundle. Unknown or
     * missing locales fall back to en_us — a bad locale must never
     * blank the UI.
     */
    public static void setLocale(String tag) {
        locale = normalize(tag);
        bundle = null; // lazy reload on next t()
    }

    private static String normalize(String tag) {
        if (tag == null || tag.isBlank()) return "en_us";
        String t = tag.trim().toLowerCase(java.util.Locale.ROOT).replace('-', '_');
        return t.matches("[a-z]{2}_[a-z]{2}") ? t : "en_us";
    }

    /**
     * Translate a key. Missing keys return the key itself — visible
     * (so gaps get noticed) but never a crash.
     */
    public static String t(String key) {
        if (key == null || key.isBlank()) return key == null ? "" : key;
        Map<String, String> b = bundle();
        String v = b.get(key);
        return v != null ? v : key;
    }

    private static Map<String, String> bundle() {
        Map<String, String> b = bundle;
        if (b != null) return b;
        synchronized (LanguageManager.class) {
            if (bundle != null) return bundle;
            Map<String, String> merged = new HashMap<>(defaultBundle());
            // Override from config dir: lang/<locale>.json
            try {
                Path p = FabricLoader.getInstance().getConfigDir()
                    .resolve("voidclient/lang/" + locale + ".json");
                if (Files.exists(p)) {
                    Map<String, String> overlay = GSON.fromJson(
                        Files.readString(p),
                        new TypeToken<Map<String, String>>() {}.getType());
                    if (overlay != null) merged.putAll(overlay);
                }
            } catch (Exception ignored) {
                // fall back to the compiled-in default bundle
            }
            bundle = merged;
            return bundle;
        }
    }

    /**
     * The compiled-in en_us bundle. Only the strings new screens route
     * through i18n live here; it grows as adoption proceeds.
     */
    private static Map<String, String> defaultBundle() {
        Map<String, String> m = new HashMap<>();
        // Onboarding (the first screen a new player sees — start there)
        m.put("onboarding.title", "Welcome to Voidfall");
        m.put("onboarding.step1.title", "Pick a module");
        m.put("onboarding.step5.title", "Help improve Voidfall (optional)");
        // Common
        m.put("common.keep_playing", "KEEP PLAYING");
        m.put("common.quit_game", "QUIT GAME");
        m.put("common.confirm", "CONFIRM");
        m.put("common.yes", "YES");
        m.put("common.no", "NO");
        return m;
    }
}