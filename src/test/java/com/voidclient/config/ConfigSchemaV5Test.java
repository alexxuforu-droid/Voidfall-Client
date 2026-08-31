package com.voidclient.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 4 (TIDE) — config schema v5 + backup contracts.
 *
 * <p>Runtime migration paths need FabricLoader (unavailable in unit
 * tests), so the load/save behavior is pinned via source-inspection:
 * the v5 branch must exist, the merge must be legacy-wins, the legacy
 * file must be deleted only after a successful merge, and the backup
 * must be zip-slip safe.</p>
 */
class ConfigSchemaV5Test {

    @Test
    void schemaVersionStampIsFive() throws Exception {
        // The constructor is private (singleton); pin the stamp via the
        // source so a future "bump to 6" is a conscious act that also
        // updates the migration chain.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/config/VoidConfig.java"));
        assertTrue(src.contains("public int configVersion = 5;"),
            "configVersion default must be 5 after the TIDE migration");
        // And the fresh-install log line must agree.
        assertTrue(src.contains("Created default config v5"),
            "the fresh-install log must say v5");
    }

    @Test
    void loadHasV5MigrationBranch() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/config/VoidConfig.java"));
        assertTrue(src.contains("version < 5"),
            "load() must contain the v4->v5 migration branch");
        assertTrue(src.contains("instance.moduleSettings = new HashMap<>()"),
            "the v5 branch must initialize moduleSettings");
    }

    @Test
    void moduleSettingsIsSerializedIntoConfigJson() throws Exception {
        // The field must NOT be transient anymore — that's the whole point
        // of the merge (it lands inside config.json on save()).
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/config/VoidConfig.java"));
        assertFalse(src.contains("private transient Map<String, JsonObject> moduleSettings"),
            "moduleSettings must not be transient (TIDE: it serializes into config.json)");
        assertTrue(src.contains("private Map<String, JsonObject> moduleSettings"),
            "moduleSettings field must exist in the serialized form");
    }

    @Test
    void legacyMergeIsLegacyWinsAndDeletesAfterSuccess() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/config/VoidConfig.java"));
        // legacy-wins: put() overwrites whatever deserialized from config.json
        assertTrue(src.contains("moduleSettings.put(key, root.getAsJsonObject(key))"),
            "the merge must be legacy-wins (put overwrites)");
        // delete happens AFTER the merge block, and only on success:
        // the catch returns before reaching the delete.
        int putIdx = src.indexOf("moduleSettings.put(key, root.getAsJsonObject(key))");
        int delIdx = src.indexOf("Files.deleteIfExists(legacy)");
        assertTrue(putIdx >= 0 && delIdx > putIdx,
            "legacy delete must come after the merge");
    }

    @Test
    void saveNoLongerWritesTheLegacyFile() throws Exception {
        // saveModuleSettings must not write module_settings.json anymore —
        // otherwise the file would resurrect on every save.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/config/VoidConfig.java"));
        int saveStart = src.indexOf("private void saveModuleSettings()");
        String saveBody = src.substring(saveStart, src.indexOf("}", src.indexOf("applyModuleSettings", saveStart)));
        assertFalse(saveBody.contains("getModuleSettingsPath()"),
            "saveModuleSettings must not touch the legacy path");
        assertFalse(saveBody.contains("writeString"),
            "saveModuleSettings must not write any file (config save serializes it)");
    }

    @Test
    void backupIsZipSlipSafe() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/config/ConfigBackup.java"));
        // Pass 1 validates every entry before writing anything.
        assertTrue(src.contains("Pass 1: validate every entry target BEFORE writing anything"),
            "import must validate before writing (all-or-nothing restore)");
        assertTrue(src.contains("if (entryName.contains(\"..\")) return null;"),
            "resolveSafe must refuse .. traversal");
        assertTrue(src.contains("refusing unsafe entry"),
            "unsafe entries must abort the import loudly");
        // Pre-import snapshot keeps the previous config recoverable.
        assertTrue(src.contains("config.json.pre-import."),
            "import must snapshot the previous config first");
    }

    @Test
    void importCommandIsBeaconGated() throws Exception {
        // /voidfall config import overwrites the live config — it must go
        // through the irreversible confirmation gate.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        int importIdx = src.indexOf("literal(\"import\")");
        assertTrue(importIdx >= 0, "the import command must exist");
        String window = src.substring(importIdx, Math.min(src.length(), importIdx + 900));
        assertTrue(window.contains("requestIrreversibleConfirmation"),
            "config import must be BEACON-gated as irreversible");
    }

    @Test
    void exportCommandExists() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(src.contains("literal(\"export\")"),
            "/voidfall config export must exist");
        assertTrue(src.contains("ConfigBackup.exportTo"),
            "export must route through ConfigBackup");
    }
}