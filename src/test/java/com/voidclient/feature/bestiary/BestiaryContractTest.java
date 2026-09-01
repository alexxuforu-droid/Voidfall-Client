package com.voidclient.feature.bestiary;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 2 (BESTIARY) — the encounter-encyclopedia contract.
 *
 * <p>Runtime persistence needs FabricLoader; the headless pins cover the
 * structural rules: the record schema is stable, the mixin is
 * registered + privacy-scoped (never players), the entry cap exists,
 * and everything is defensive.</p>
 */
class BestiaryContractTest {

    @Test
    void mixinIsRegisteredAndPrivacyScoped() throws Exception {
        // Registered in voidclient.mixins.json (client section).
        String json = Files.readString(
            Path.of("src/main/resources/voidclient.mixins.json"));
        assertTrue(json.contains("EntityTrackerMixin"),
            "EntityTrackerMixin must be registered in the mixins json");

        // Never records players — the privacy rule from the plan.
        String mixin = Files.readString(
            Path.of("src/main/java/com/voidclient/mixin/EntityTrackerMixin.java"));
        assertTrue(mixin.contains("instanceof net.minecraft.entity.player.PlayerEntity"),
            "players must be excluded from tracking (PII rule)");
        assertTrue(mixin.contains("mc.player == null"),
            "no tracking before the client joins a world");
        assertTrue(mixin.contains("self == mc.player"),
            "the local player is never tracked");
    }

    @Test
    void oncePerSpawnGateExists() throws Exception {
        // The encounter hook must not increment per tick — the seen-set
        // gate keeps one increment per distinct entity per session.
        String mixin = Files.readString(
            Path.of("src/main/java/com/voidclient/mixin/EntityTrackerMixin.java"));
        assertTrue(mixin.contains("seen.contains(id)"),
            "the per-entity session gate must exist");
        assertTrue(mixin.contains("seen.clear()"),
            "the seen set must have a long-session safety valve");
    }

    @Test
    void everythingIsDefensive() throws Exception {
        // The plan's tolerance rule: the bestiary must NEVER disturb the
        // game. Every hook body is fully try/caught.
        String mixin = Files.readString(
            Path.of("src/main/java/com/voidclient/mixin/EntityTrackerMixin.java"));
        long hooks = java.util.Arrays.stream(mixin.split("@Inject")).count() - 1;
        assertTrue(hooks >= 2, "needs the tick + removed hooks");
        long catches = mixin.split("catch \\(Throwable").length - 1;
        assertEquals(hooks, catches,
            "every hook must catch Throwable — read-only feature, no exceptions may escape");
    }

    @Test
    void entryCapIsPinned() throws Exception {
        // Hostile worlds can't balloon the file.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/feature/bestiary/Bestiary.java"));
        assertTrue(src.contains("MAX_ENTRIES = 512"),
            "the 512-entry soft cap must exist");
        assertTrue(src.contains("all.size() >= MAX_ENTRIES"),
            "recordEncounter must respect the cap");
    }

    @Test
    void recordSchemaIsStable() throws Exception {
        // The persisted shape — a rename silently orphans old saves.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/feature/bestiary/Bestiary.java"));
        for (String field : new String[]{
                "public String name;", "public String entityClass;",
                "public long firstSeen;", "public long lastSeen;",
                "public int encounters;", "public int kills;",
                "public double lastX, lastY, lastZ;", "public String biome"}) {
            assertTrue(src.contains(field), "schema field must stay: " + field);
        }
        // Identity is the PINNED entity class name (the plan's
        // version-drift rule), not the display name.
        assertTrue(src.contains("e.entityClass = entityClass;"),
            "entityClass is the identity key");
    }

    @Test
    void commandSurfaceCoversOpenClearAndQuery() throws Exception {
        String cmd = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("literal(\"bestiary\")"), "/voidfall bestiary exists");
        assertTrue(cmd.contains("literal(\"clear\")"), "bestiary clear exists");
        assertTrue(cmd.contains("BestiaryScreen()"), "bestiary opens the screen");
        assertTrue(cmd.contains("Bestiary.clear()"), "clear routes to the wipe");
    }

    @Test
    void killRecordingRoutesThroughBestiary() throws Exception {
        String mixin = Files.readString(
            Path.of("src/main/java/com/voidclient/mixin/EntityTrackerMixin.java"));
        assertTrue(mixin.contains("recordKill"),
            "the removed/death hook must feed recordKill");
        assertTrue(mixin.contains("isDead()"),
            "kills only count on the dead-entity path");
    }
}