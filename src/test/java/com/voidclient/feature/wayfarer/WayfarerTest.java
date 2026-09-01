package com.voidclient.feature.wayfarer;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 5 (WAYFARER) — the stamina-aware ETA contract.
 * The cost model is pure logic: fully exercised. The read-only rule and
 * the sprint-bias cap are pinned structurally.
 */
class WayfarerTest {

    @Test
    void fullFoodSprintsTheCap() {
        // 20 food points fund 800 blocks of sprint, but the plan caps the
        // sprint estimate at 200 blocks (the sprint-bias risk note).
        double eta = PathCostModel.etaSeconds(1000, 20);
        double sprintPart = Math.min(200, 1000) / (PathCostModel.WALK_BPS * PathCostModel.SPRINT_MULT);
        double walkPart = (1000 - 200) / PathCostModel.WALK_BPS;
        assertEquals(sprintPart + walkPart, eta, 0.001,
            "sprint is capped at 200 blocks regardless of food");
    }

    @Test
    void lowFoodWalksMore() {
        double etaFull = PathCostModel.etaSeconds(200, 20);
        double etaStarved = PathCostModel.etaSeconds(200, 1);
        assertTrue(etaStarved > etaFull,
            "less food must produce a longer ETA");
    }

    @Test
    void zeroFoodIsPureWalk() {
        double eta = PathCostModel.etaSeconds(300, 0);
        double pureWalk = 300 / PathCostModel.WALK_BPS;
        assertEquals(pureWalk, eta, 0.001, "no food = no sprint budget");
    }

    @Test
    void biomeMultipliersOrdered() {
        assertEquals(1.0, PathCostModel.biomeMultiplier("plains"));
        assertEquals(1.0, PathCostModel.biomeMultiplier(null));
        assertTrue(PathCostModel.biomeMultiplier("swamp") > PathCostModel.biomeMultiplier("plains"));
        assertTrue(PathCostModel.biomeMultiplier("snowy_slopes") > 1.0);
        assertTrue(PathCostModel.biomeMultiplier("desert") > PathCostModel.biomeMultiplier("plains"));
        assertTrue(PathCostModel.biomeMultiplier("stony_peaks") > PathCostModel.biomeMultiplier("forest"));
    }

    @Test
    void runDryWarningMatchesPlanExample() {
        // The plan's example: 'You'll run out of food 30 seconds before
        // arrival — eat first.' Verify the shape + the eat-first suffix.
        var r = PathCostModel.analyze(600, 3, "plains");
        assertTrue(r.willRunDry(), "600 blocks on 3 food runs dry");
        assertNotNull(r.warning());
        assertTrue(r.warning().contains("eat first"), "keeps the plan's phrasing: " + r.warning());
        assertTrue(r.warning().startsWith("You'll run out of food"));

        // Full food on a short trip: no warning.
        var ok = PathCostModel.analyze(100, 20, "plains");
        assertFalse(ok.willRunDry());
        assertNull(ok.warning());
    }

    @Test
    void analyzeAppliesBiomeMultiplier() {
        var plains = PathCostModel.analyze(400, 20, "plains");
        var swamp = PathCostModel.analyze(400, 20, "swamp");
        assertTrue(swamp.etaSeconds() > plains.etaSeconds(),
            "swamps must slow the ETA");
    }

    @Test
    void zeroBlocksIsZeroEta() {
        assertEquals(0.0, PathCostModel.etaSeconds(0, 20), 0.0001);
    }

    @Test
    void readOnlyRulePinned() throws Exception {
        // The plan's hard rule: READ-ONLY — never moves the player. The
        // HUD + command must not touch PlayerController / startPathing.
        for (String f : new String[]{
                "src/main/java/com/voidclient/feature/wayfarer/WayfarerHud.java",
                "src/main/java/com/voidclient/feature/wayfarer/PathCostModel.java"}) {
            String src = Files.readString(Path.of(f));
            assertFalse(src.contains("startPathing"), f + " must never drive movement");
            assertFalse(src.contains("PlayerController"), f + " must never place/move");
        }
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        int at = cmd.indexOf("literal(\"wayfarer\")");
        String window = cmd.substring(at, Math.min(cmd.length(), at + 2000));
        assertFalse(window.contains("startPathing"), "the command must not drive movement");
    }
}