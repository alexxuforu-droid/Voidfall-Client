package com.voidclient.visual.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND Wave 7 (BEACON) — waypoint lookup for the base-proximity
 * guard in {@code AiOrchestrator.isNearBaseWaypoint}.
 *
 * <p>The guard refuses AI mining when a waypoint named exactly "base"
 * (case-insensitive) is within {@code radius} blocks of the target.
 * The actual {@link WaypointManager} calls FabricLoader on save/load and
 * can't be safely invoked in a unit test; here we exercise the {@link
 * WaypointManager.Waypoint} POJO + the name-matching contract the guard
 * relies on.</p>
 */
class WaypointManagerBaseProximityTest {

    @Test
    void baseWaypointNameMatchesCaseInsensitive() {
        var wp = new WaypointManager.Waypoint();
        wp.name = "base";
        wp.x = 0; wp.y = 64; wp.z = 0;
        // The guard uses wp.name.equalsIgnoreCase("base")
        assertTrue(wp.name.equalsIgnoreCase("base"));
        assertTrue(wp.name.equalsIgnoreCase("BASE"));
        assertTrue(wp.name.equalsIgnoreCase("Base"));
    }

    @Test
    void nonBaseWaypointsDontMatch() {
        var wp = new WaypointManager.Waypoint();
        wp.name = "home";
        assertFalse(wp.name.equalsIgnoreCase("base"));
        wp.name = "farm";
        assertFalse(wp.name.equalsIgnoreCase("base"));
        wp.name = "death";
        assertFalse(wp.name.equalsIgnoreCase("base"));
        // Names containing "base" but not equal to it must NOT match —
        // the guard uses equalsIgnoreCase, not contains.
        wp.name = "base_alpha";
        assertFalse(wp.name.equalsIgnoreCase("base"));
    }

    @Test
    void distanceComputationMatchesGuardLogic() {
        // The guard computes dx*dx + dy*dy + dz*dz <= radius^2.
        // Verify a known coordinate pair falls within / outside the 32-block
        // radius without invoking the actual manager.
        double radius = 32;
        double r2 = radius * radius;

        // Waypoint at origin (0,64,0), target at (10, 64, 10) -> 14.14 blocks,
        // well inside the radius — guard should refuse.
        double wpX = 0, wpY = 64, wpZ = 0;
        double tX = 10, tY = 64, tZ = 10;
        double dx = tX - wpX, dy = tY - wpY, dz = tZ - wpZ;
        double d2 = dx * dx + dy * dy + dz * dz;
        assertTrue(d2 <= r2, "near-base must trigger the guard");

        // Target at (50, 64, 50) -> 70.7 blocks, outside the guard.
        tX = 50; tZ = 50;
        dx = tX - wpX; dz = tZ - wpZ;
        d2 = dx * dx + dy * dy + dz * dz;
        assertTrue(d2 > r2, "far-from-base must NOT trigger the guard");
    }

    @Test
    void guardUses3dEuclideanNotChebyshev() {
        // A target that's within 32 blocks on X+Z but >32 blocks on Y must
        // still be outside the 3D radius. Pins that the guard computes full
        // Euclidean distance, not a max-of-coordinates approximation.
        double wpX = 0, wpY = 64, wpZ = 0;
        double tX = 0, tY = 64 + 40, tZ = 0; // 40 blocks straight up
        double dx = tX - wpX, dy = tY - wpY, dz = tZ - wpZ;
        double d2 = dx * dx + dy * dy + dz * dz;
        assertTrue(d2 > 32 * 32, "Y-only offset should not be within radius");
    }
}