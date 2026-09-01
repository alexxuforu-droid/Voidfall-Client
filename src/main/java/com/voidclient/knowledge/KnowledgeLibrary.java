package com.voidclient.knowledge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.voidclient.VoidClientMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * ARTISAN Feature 2 (LIBRARY) — installable knowledge databases for other
 * Minecraft mods.
 *
 * <p>»Installable knowledge databases of other Minecraft mods.« Packs are
 * local JSON files in {@code voidclient/knowledge/}; enabled packs fold
 * into the system prompt under a per-mod section with a strict budget
 * cap (the ORACLE lesson: prompts must not silently bloat).</p>
 *
 * <p>Security: every pack byte passes the Mentor sanitizer before it
 * reaches a prompt — a hostile pack cannot smuggle an action JSON in
 * its facts. Packs never execute, never network, never touch the world;
 * they are strings.</p>
 */
public final class KnowledgeLibrary {

    private KnowledgeLibrary() {}

    private static final Gson GSON_PRIVATE = new GsonBuilder().setPrettyPrinting().create();
    /** Shared for the codec + generator (same serialization settings). */
    public static final Gson GSON = GSON_PRIVATE;
    private static final Type PACK_TYPE = new TypeToken<KnowledgePack>() {}.getType();

    /** Per-pack prompt budget (chars after packing). Beyond 4 enabled packs
     *  a pointer note takes over. */
    static final int PACK_PROMPT_BUDGET = 1500;
    static final int MAX_ENABLED_PACKS = 4;

    // ---------------- the pack ----------------

    /** One entry: an item/block id + its facts. */
    public static class Entry {
        public String facts;          // "Right-click with a wrench to configure"
        public String usage;          // short usage hint (optional)
    }

    /** The pack file ({@code voidclient/knowledge/<id>.json}). */
    public static class KnowledgePack {
        public String id;
        public String name;
        public String version;
        public boolean enabled;                    // draft packs load disabled
        public boolean builtin;                     // ships-with-mod marker
        public Map<String, Entry> entries = new LinkedHashMap<>();
    }

    // ---------------- loading ----------------

    private static Map<String, KnowledgePack> cache;
    private static long cacheAt;

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/knowledge");
    }

    /**
     * ARTISAN F4 (CIRCUIT): builtin packs ship as resources and are copied
     * to the config dir on first boot so the user can edit/extend them like
     * any other pack. Idempotent — never overwrites a user-modified file.
     */
    static void installBuiltins() {
        try {
            Files.createDirectories(dir());
            String[] builtins = {"builtin_redstone"};
            for (String id : builtins) {
                Path target = dir().resolve(id + ".json");
                if (Files.exists(target)) continue; // user's copy wins
                var in = KnowledgeLibrary.class.getResourceAsStream(
                    "/assets/voidclient/knowledge/" + id + ".json");
                if (in == null) continue;
                Files.copy(in, target);
            }
        } catch (Throwable ignored) {
            // Builtin install is best-effort; a fresh boot must never fail.
        }
    }

    /** All packs on disk (id -> pack), newest cache wins for 10s. */
    public static synchronized Map<String, KnowledgePack> all() {
        try {
            long now = System.currentTimeMillis();
            if (cache != null && now - cacheAt < 10_000) return cache;
            installBuiltins(); // F4: ship the redstone pack on first load
            Map<String, KnowledgePack> out = new TreeMap<>();
            Files.createDirectories(dir());
            try (var s = Files.list(dir())) {
                for (Path p : s.filter(x -> x.toString().endsWith(".json")).toList()) {
                    try {
                        KnowledgePack pack = GSON.fromJson(Files.readString(p), PACK_TYPE);
                        if (pack != null && pack.id != null && !pack.id.isBlank()) {
                            out.put(pack.id, pack);
                        }
                    } catch (Exception e) {
                        VoidClientMod.LOGGER.warn("[Knowledge] bad pack file " + p.getFileName() + ": " + e.getMessage());
                    }
                }
            }
            cache = out;
            cacheAt = now;
            return out;
        } catch (Exception e) {
            return new TreeMap<>();
        }
    }

    public static void invalidate() {
        cache = null;
        cacheAt = 0;
    }

    // ---------------- the prompt section ----------------

    /**
     * The packs' contribution to the system prompt. Enabled packs only,
     * budget-capped, sanitized; beyond {@link #MAX_ENABLED_PACKS} a pointer
     * note replaces the overflow. Never throws.
     */
    public static String buildPromptSection() {
        try {
            Map<String, KnowledgePack> packs = all();
            List<KnowledgePack> enabled = new ArrayList<>();
            for (KnowledgePack p : packs.values()) {
                if (p.enabled && !p.entries.isEmpty()) enabled.add(p);
            }
            if (enabled.isEmpty()) return "";

            StringBuilder sb = new StringBuilder();
            sb.append("# Mod knowledge (installable packs)\n");
            int included = 0;
            for (KnowledgePack p : enabled) {
                if (included >= MAX_ENABLED_PACKS) {
                    sb.append("- …")
                      .append(enabled.size() - included)
                      .append(" more pack(s) disabled in the prompt — /voidfall knowledge info <pack> to read them\n");
                    break;
                }
                included++;
                String packed = packFacts(p);
                sb.append("## ").append(p.name == null ? p.id : p.name).append('\n');
                sb.append(packed).append('\n');
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** One pack's facts, packed to the budget. Sanitized line-by-line. */
    static String packFacts(KnowledgePack p) {
        StringBuilder sb = new StringBuilder();
        int used = 0;
        int included = 0;
        for (var e : p.entries.entrySet()) {
            String fact = sanitize(e.getKey() + ": " + packFactLine(e.getValue()));
            if (fact.isBlank()) continue;
            int cost = fact.length() + 2;
            if (used + cost > PACK_PROMPT_BUDGET || included >= 25) {
                sb.append("- (…more entries in /voidfall knowledge info ").append(p.id).append(")\n");
                break;
            }
            sb.append("- ").append(fact).append('\n');
            used += cost;
            included++;
        }
        return sb.toString();
    }

    private static String packFactLine(Entry e) {
        if (e == null) return "";
        String f = e.facts == null ? "" : e.facts;
        String u = e.usage == null ? "" : e.usage;
        String s = f;
        if (!u.isBlank()) s = s.isBlank() ? u : s + " — " + u;
        return s;
    }

    /**
     * The Mentor sanitizer (mitigation 3): strip any embedded JSON action
     * objects + control chars + § codes so pack bytes are inert text.
     */
    static String sanitize(String s) {
        if (s == null) return "";
        String out = s;
        out = out.replaceAll("\\{\\s*\"action\"\\s*:[^}]*}", "[action-stripped]");
        out = out.replaceAll("(?s)```json.*?```", "[action-stripped]");
        out = out.replaceAll("\\p{Cntrl}", "");
        out = out.replaceAll("\u00a7.", "");
        return out.trim();
    }

    // ---------------- management ----------------

    /** Enable/disable by id; null on unknown. */
    public static String setEnabled(String id, boolean enabled) {
        return mutate(id, p -> p.enabled = enabled);
    }

    public static String delete(String id) {
        try {
            Path p = dir().resolve(safeId(id) + ".json");
            if (Files.exists(p)) {
                Files.delete(p);
                invalidate();
                return null;
            }
            return "no such pack: " + id;
        } catch (Exception e) {
            return "delete failed: " + e.getMessage();
        }
    }

    private static String mutate(String id, java.util.function.Consumer<KnowledgePack> change) {
        try {
            Map<String, KnowledgePack> all = all();
            KnowledgePack p = all.get(id);
            if (p == null) return "no such pack: " + id;
            change.accept(p);
            Files.createDirectories(dir());
            Files.writeString(dir().resolve(safeId(id) + ".json"), GSON.toJson(p));
            invalidate();
            return null;
        } catch (Exception e) {
            return "update failed: " + e.getMessage();
        }
    }

    /** Id hygiene: ids become filenames — [a-z0-9_] only, capped. */
    public static String safeId(String raw) {
        if (raw == null) return "pack";
        String s = raw.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        return s.length() > 32 ? s.substring(0, 32) : (s.isBlank() ? "pack" : s);
    }
}