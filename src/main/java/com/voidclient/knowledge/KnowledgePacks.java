package com.voidclient.knowledge;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/**
 * ARTISAN Feature 2 (LIBRARY) — the auto-generator + VK- sharing.
 *
 * <p>»An auto-generator sounds good.« `/voidfall knowledge generate <mod>`
 * walks the item + block registries for that namespace and dumps a
 * DRAFT pack (disabled; the user hand-tunes facts, then enables).</p>
 *
 * <p>Sharing reuses the ARCHITECT codec exactly: base36 + raw-DEFLATE +
 * a `VK-` prefix so codes can't be confused with `VF-` schematics.</p>
 */
public final class KnowledgePacks {

    private KnowledgePacks() {}

    // ---------------- auto-generation ----------------

    /**
     * Generate a draft pack for a mod namespace from the live registries.
     * Returns null on success, an error string on failure.
     */
    public static String generate(String namespace) {
        try {
            String ns = KnowledgeLibrary.safeId(namespace);
            if (namespace == null || namespace.isBlank() || !namespace.matches("[a-z0-9_]+")) {
                return "Namespace must be [a-z0-9_]+ (e.g. 'create', ' Farmer's Delight' -> farmersdelight).";
            }

            Map<String, KnowledgeLibrary.Entry> entries = new TreeMap<>();
            for (var item : Registries.ITEM) {
                Identifier id = item.getRegistryEntry().getIdAsString().contains(":")
                    ? net.minecraft.registry.Registries.ITEM.getId(item)
                    : null;
                if (id == null) continue;
                if (!id.getNamespace().equals(namespace)) continue;
                var e = new KnowledgeLibrary.Entry();
                e.facts = "[auto-generated — needs review]";
                e.usage = "Item from " + namespace + ".";
                entries.put(id.toString(), e);
            }
            for (var block : Registries.BLOCK) {
                Identifier id = net.minecraft.registry.Registries.BLOCK.getId(block);
                if (!id.getNamespace().equals(namespace)) continue;
                if (entries.containsKey(id.toString())) continue; // item form won
                var e = new KnowledgeLibrary.Entry();
                e.facts = "[auto-generated — needs review]";
                e.usage = "Block from " + namespace + ".";
                entries.put(id.toString(), e);
            }

            if (entries.isEmpty()) {
                return "No items or blocks registered under '" + namespace
                    + "' — is that mod loaded?";
            }

            KnowledgeLibrary.KnowledgePack p = new KnowledgeLibrary.KnowledgePack();
            p.id = ns;
            p.name = namespace;
            p.version = "auto-" + System.currentTimeMillis();
            p.enabled = false; // drafts stay disabled until reviewed
            p.entries = entries;
            var g = KnowledgeLibrary.GSON;
            Path target = KnowledgeLibrary.dir().resolve(ns + ".json");
            Files.createDirectories(target.getParent());
            Files.writeString(target, g.toJson(p));
            KnowledgeLibrary.invalidate();
            return null;
        } catch (Throwable t) {
            return "generate failed: " + t.getMessage();
        }
    }

    // ---------------- VK- share codes (the ARCHITECT codec reused) ----------------

    public static final String PREFIX = "VK-";

    /** Encode a pack to a VK- share code. */
    public static String exportCode(KnowledgeLibrary.KnowledgePack p) {
        String json = KnowledgeLibrary.GSON.toJson(p);
        byte[] z = deflate(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return PREFIX + group(com.voidclient.feature.architect.SchematicCode.toBase36(z));
    }

    /** Decode a VK- code. Returns the pack, or null on malformed input. */
    public static KnowledgeLibrary.KnowledgePack importCode(String code) {
        try {
            if (code == null) return null;
            String trimmed = code.trim();
            if (!trimmed.startsWith(PREFIX)) return null;
            String b36 = trimmed.substring(PREFIX.length()).replace("-", "");
            if (b36.isEmpty() || !b36.matches("[0-9a-zA-Z]+")) return null;
            byte[] z = com.voidclient.feature.architect.SchematicCode.fromBase36(b36);
            if (z == null || z.length == 0) return null;
            byte[] raw = inflate(z);
            if (raw == null) return null;
            KnowledgeLibrary.KnowledgePack p = KnowledgeLibrary.GSON.fromJson(
                new String(raw, java.nio.charset.StandardCharsets.UTF_8),
                KnowledgeLibrary.KnowledgePack.class);
            if (p == null || p.id == null || p.id.isBlank()) return null;
            return p;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Write an imported pack to disk (draft unless already reviewed). */
    public static String save(KnowledgeLibrary.KnowledgePack p, boolean asEnabled) {
        try {
            p.id = KnowledgeLibrary.safeId(p.id);
            p.enabled = asEnabled;
            Path target = KnowledgeLibrary.dir().resolve(p.id + ".json");
            Files.createDirectories(target.getParent());
            Files.writeString(target, KnowledgeLibrary.GSON.toJson(p));
            KnowledgeLibrary.invalidate();
            return null;
        } catch (Exception e) {
            return "save failed: " + e.getMessage();
        }
    }

    // ---------------- codec internals (deflate, same recipe as ARCHITECT) ----------------

    private static byte[] deflate(byte[] raw) {
        try {
            java.util.zip.Deflater d = new java.util.zip.Deflater(
                java.util.zip.Deflater.BEST_COMPRESSION, true);
            d.setInput(raw);
            d.finish();
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            while (!d.finished()) {
                int n = d.deflate(chunk);
                buf.write(chunk, 0, n);
            }
            d.end();
            return buf.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static byte[] inflate(byte[] z) {
        try {
            java.util.zip.Inflater in = new java.util.zip.Inflater(true);
            in.setInput(z);
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            while (!in.finished() && in.getTotalOut() < 4L * 1024 * 1024) {
                int n = in.inflate(chunk);
                if (n == 0 && in.needsInput()) break;
                buf.write(chunk, 0, n);
            }
            in.end();
            if (!in.finished() && in.getRemaining() > 0) return null;
            return buf.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static String group(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && i % 3 == 0) out.append('-');
            out.append(s.charAt(i));
        }
        return out.toString();
    }
}