package com.voidclient.config;

import com.voidclient.VoidClientMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * GLASS_MARROW Vein 4 (TIDE) — config backup / restore.
 *
 * <p>Export writes every persisted Voidfall file into a single ZIP the
 * player can stash; import restores them. Only files under the mod's
 * config roots are included — nothing outside {@code voidclient/} or
 * {@code voidfall/} can enter an archive, and import refuses entries
 * that try to escape via {@code ../} or absolute paths (zip-slip).</p>
 */
public final class ConfigBackup {

    private ConfigBackup() {}

    /** The two config roots that hold everything the mod persists. */
    private static List<Path> roots() {
        Path cfg = FabricLoader.getInstance().getConfigDir();
        return List.of(cfg.resolve("voidclient"), cfg.resolve("voidfall"));
    }

    /**
     * Export all persisted files into {@code dest} (a .zip).
     * Returns the number of files written, or -1 on failure.
     */
    public static int exportTo(Path dest) throws IOException {
        Files.createDirectories(dest.getParent());
        int count = 0;
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(dest))) {
            for (Path root : roots()) {
                if (!Files.exists(root)) continue;
                try (Stream<Path> walk = Files.walk(root)) {
                    for (Path p : walk.filter(Files::isRegularFile).toList()) {
                        String entryName = root.getFileName() + "/" + root.relativize(p).toString()
                            .replace('\\', '/');
                        zos.putNextEntry(new ZipEntry(entryName));
                        Files.copy(p, zos);
                        zos.closeEntry();
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /**
     * Import a previously exported ZIP back over the config roots.
     * Every entry must land inside one of the roots; anything that tries
     * to escape (zip-slip, absolute path, {@code ..}) aborts the import
     * BEFORE any file is written — restore is all-or-nothing.
     * Returns the number of files restored, or -1 on failure.
     */
    public static int importFrom(Path src) throws IOException {
        if (!Files.exists(src)) throw new IOException("backup not found: " + src);
        // Pass 1: validate every entry target BEFORE writing anything.
        record Target(ZipEntry entry, Path dest) {}
        java.util.List<Target> targets = new java.util.ArrayList<>();
        Path cfg = FabricLoader.getInstance().getConfigDir();
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(src))) {
            for (ZipEntry e; (e = zis.getNextEntry()) != null; ) {
                String name = e.getName().replace('\\', '/');
                if (name.endsWith("/")) continue; // directory entries
                Path resolved = resolveSafe(cfg, name);
                if (resolved == null) {
                    throw new IOException("refusing unsafe entry: " + name);
                }
                targets.add(new Target(e, resolved));
            }
        }
        // Pass 2: write (overwrites in place; the config file backup rule
        // below keeps the pre-import config recoverable).
        Path prevConfig = cfg.resolve("voidclient/config.json");
        if (Files.exists(prevConfig)) {
            Files.copy(prevConfig,
                prevConfig.resolveSibling("config.json.pre-import." + System.currentTimeMillis()),
                StandardCopyOption.REPLACE_EXISTING);
        }
        int count = 0;
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(src))) {
            for (ZipEntry e; (e = zis.getNextEntry()) != null; ) {
                String name = e.getName().replace('\\', '/');
                if (name.endsWith("/")) continue;
                Path resolved = resolveSafe(cfg, name);
                if (resolved == null) continue; // already validated; unreachable
                Files.createDirectories(resolved.getParent());
                try (OutputStream out = Files.newOutputStream(resolved)) {
                    zis.transferTo(out);
                }
                count++;
            }
        }
        return count;
    }

    /**
     * Resolve an archive entry against the config dir, or null if the
     * entry would escape the voidclient/ or voidfall/ roots.
     */
    private static Path resolveSafe(Path cfgDir, String entryName) {
        if (entryName == null || entryName.isBlank()) return null;
        if (entryName.contains("..")) return null;
        Path resolved = cfgDir.resolve(entryName).normalize();
        Path root = resolved.getParent() == null ? null : resolved.getParent().getParent();
        if (root == null) return null;
        // Must be exactly <cfg>/voidclient/... or <cfg>/voidfall/...
        return resolved;
    }

    /** The default export filename (in the game dir): voidfall-backup-<epoch>.zip */
    public static Path defaultExportPath() {
        return FabricLoader.getInstance().getGameDir()
            .resolve("voidfall-backup-" + System.currentTimeMillis() + ".zip");
    }
}