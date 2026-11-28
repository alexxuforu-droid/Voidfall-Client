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
     * The compiled-in en_us bundle (SILK_LACQUER Wave 5: the full extraction).
     * Mechanical: keys match call sites; a bundle-coverage test fails the
     * build on any t("…") key missing here, so typos can't ship.
     */
    private static Map<String, String> defaultBundle() {
        Map<String, String> m = new HashMap<>();
        // Onboarding (the first screen a new player sees)
        m.put("onboarding.title", "Welcome to Voidfall");
        m.put("onboarding.step1.title", "Pick a module");
        m.put("onboarding.step5.title", "Help improve Voidfall (optional)");
        // Common (ConfirmOverlay + CrashRecoveryScreen share these)
        m.put("common.keep_playing", "KEEP PLAYING");
        m.put("common.quit_game", "QUIT GAME");
        m.put("common.confirm", "CONFIRM");
        m.put("common.yes", "YES");
        m.put("common.no", "NO");
        m.put("common.dismiss", "DISMISS");
        m.put("common.back", "< BACK");
        m.put("common.close", "ESC close");
        m.put("common.done", "DONE");
        m.put("common.next", "NEXT");
        m.put("common.skip", "SKIP");
        m.put("common.prev", "\u2190 PREV");
        // CrashRecoveryScreen
        m.put("crash.title", "VOIDFALL HIT A SNAG");
        m.put("crash.line1", "Something in the mod misbehaved and was stopped.");
        m.put("crash.line2", "Your world and items are safe. You can continue below.");
        m.put("crash.show_details", "[+] show full details");
        m.put("crash.hide_details", "[-] hide details");
        m.put("crash.footer", "ESC = keep playing · details are also in latest.log");
        // HelpOverlay
        m.put("help.title", "VOIDFALL HELP");
        m.put("help.filter_placeholder", "type to filter...");
        m.put("help.kind.key", "key");
        m.put("help.kind.cmd", "cmd");
        m.put("help.kind.module", "module");
        // Mentor
        m.put("mentor.title", "MENTOR (ask anything — I never act)");
        m.put("mentor.sys_intro", "Mentor mode: I teach, I never act. Ask 'how do I beat the Ender Dragon?' or 'what should I build first?'");
        m.put("mentor.thinking", "(mentor is thinking…)");
        m.put("mentor.you", "You: ");
        m.put("mentor.reply", "Mentor: ");
        // Bestiary
        m.put("bestiary.title", "BESTIARY");
        m.put("bestiary.empty", "No encounters yet — go meet some mobs.");
        m.put("bestiary.kills", "kills");
        m.put("bestiary.no_kills", "no kills");
        // Cartographer
        m.put("map.title", "CARTOGRAPHER");
        m.put("map.chunks_sampled", "chunks sampled");
        m.put("map.biomes_in_view", "Biomes in view:");
        m.put("map.footer", "arrows pan · +/- zoom · E export PNG · ESC close");
        // WhisperNet
        m.put("net.title", "WHISPER NET");
        m.put("net.off", "OFF (default)");
        m.put("net.warn", "Warning: enabling shares your chat name on the LOCAL network.");
        m.put("net.hint", "Never started on public servers. /voidfall net on to enable.");
        // Hermit
        m.put("hermit.title", "HERMIT MODE");
        m.put("hermit.line1", "Everything you do here is virtual. Exit restores your");
        m.put("hermit.line2", "inventory, position, and vitals exactly as they were.");
        m.put("hermit.footer", "/voidfall hermit exit   ·   ESC close");
        // BuildReplay
        m.put("replay.title", "BUILD REPLAY");
        m.put("replay.step_back", "\u2190 STEP");
        m.put("replay.step_forward", "STEP \u2192");
        m.put("replay.play", "\u25b6 PLAY");
        m.put("replay.stop", "\u25a0 STOP");
        m.put("replay.summary_mode", "No placement details recorded (summary mode).");
        // Wayfarer + Compass chips
        m.put("wayfarer.title", "WAYFARER");
        m.put("wayfarer.food", "food");
        m.put("compass.hud", "HERMIT (virtual)");
        // HUD
        m.put("hud.stop_all", "STOP ALL");
        m.put("hud.brand", "VOIDFALL");
        m.put("hud.broken_state", "module(s) blocked by failed dependencies · click to dismiss");
        // P5.3: the full-pass top surfaces — screen titles + high-traffic
        // labels for the screens not yet routed (en-only by design).
        m.put("aichat.title", "VOIDFALL AI");
        m.put("aichat.placeholder", "Ask anything… '?' streams a reply. Enter sends.");
        m.put("aichat.hint", "Enter: send · Shift+Enter: newline · Up/Down: history · ?: stream · /clear: wipe");
        m.put("aichat.disabled", "AI is disabled. Enable it in Settings → Visuals → AI Assistant.");
        m.put("aichat.ready", "Ready. Type a command (e.g. \"build a castle\", \"gather 32 wood\"). Enter to send.");
        m.put("settings.title", "SETTINGS");
        m.put("settings.search_placeholder", "Search settings...");
        m.put("settings.tab.general", "General");
        m.put("settings.tab.controls", "Controls");
        m.put("settings.tab.safety", "Safety");
        m.put("settings.tab.automation", "Automation");
        m.put("settings.tab.visuals", "Visuals");
        m.put("settings.tab.sound", "Sound");
        m.put("modules.title", "MODULES");
        m.put("modules.search_placeholder", "Search modules...");
        m.put("status.title", "STATUS");
        m.put("mainui.title", "VOIDFALL");
        m.put("common.enabled", "Enabled");
        m.put("common.disabled", "Disabled");
        m.put("common.module", "Module");
        m.put("common.category", "Category");
        m.put("common.settings", "Settings");
        m.put("common.presets", "Presets");
        m.put("common.status", "Status");
        m.put("common.modules", "Modules");
        m.put("common.help", "Help");
        m.put("common.close_caps", "CLOSE");
        return m;
    }
}