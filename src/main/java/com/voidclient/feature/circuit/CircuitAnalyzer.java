package com.voidclient.feature.circuit;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * ARTISAN Feature 4 (CIRCUIT) — the redstone verifier.
 *
 * <p>INSPECT_CIRCUIT's engine: walks the region's redstone-family
 * blocks, builds a component view, and applies pure-logic defect rules.
 * Read-only — never places, breaks, or powers anything.</p>
 *
 * <p>Rules (each headless-testable via the pure {@link #analyze} entry):</p>
 * <ul>
 *   <li>DEAD_DUST — dust with no adjacent power source or consumer</li>
 *   <li>REVERSED_REPEATER — a repeater whose back faces no dust/source</li>
 *   <li>UNPOWERED_INPUT — dust feeding into a consumer with no source
 *       anywhere in the cluster</li>
 *   <li>TORCH_TRAP — a redstone torch under/in a powered block (burnout
 *       pattern: torch on the side of a block that its own dust powers)</li>
 *   <li>COMPARATOR_MODE — a comparator in subtract mode with nothing on
 *       the side inputs</li>
 * </ul>
 */
public final class CircuitAnalyzer {

    private CircuitAnalyzer() {}

    /** One diagnosed defect. */
    public record Defect(String rule, String where, String fix) {}

    /** One observed component (from the world walk). */
    public record Component(String kind, int x, int y, int z, String facing, boolean powered,
                            boolean hasSideInput, boolean hasNeighborSource,
                            boolean hasNeighborConsumer) {}

    // ---------------- the world walk (VERIFIER tier) ----------------

    /**
     * INSPECT_CIRCUIT: walk the loaded region around the player, collect
     * redstone-family components, analyze, and return player-language
     * defects. Headless-safe (null).
     */
    public static List<Defect> inspect(MinecraftClient mc, int radius) {
        try {
            if (mc == null || mc.player == null || mc.world == null) return null;
            int r = Math.max(1, Math.min(10, radius));
            BlockPos center = mc.player.getBlockPos();

            List<Component> components = new ArrayList<>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -4; dy <= 6; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        int x = center.getX() + dx, y = center.getY() + dy, z = center.getZ() + dz;
                        if (!mc.world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
                        BlockPos p = new BlockPos(x, y, z);
                        Block b = mc.world.getBlockState(p).getBlock();
                        Component c = describe(mc, p, b);
                        if (c != null) components.add(c);
                    }
                }
            }
            return analyze(components);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Component describe(MinecraftClient mc, BlockPos p, Block b) {
        String kind = kindOf(b);
        if (kind == null) return null;
        boolean powered = mc.world.isReceivingRedstonePower(p);
        String facing = "";
        try {
            facing = mc.world.getBlockState(p).toString().contains("facing=")
                ? "has-facing" : "";
        } catch (Throwable ignored) {}
        boolean sideInput = false, src = false, consumer = false;
        for (var d : net.minecraft.util.math.Direction.values()) {
            var n = mc.world.getBlockState(p.offset(d)).getBlock();
            if (isSource(n)) src = true;
            if (kindOf(n) != null) consumer = true;
        }
        return new Component(kind, p.getX(), p.getY(), p.getZ(), facing, powered,
            sideInput, src, consumer);
    }

    private static String kindOf(Block b) {
        if (b == Blocks.REDSTONE_WIRE) return "dust";
        if (b == Blocks.REPEATER) return "repeater";
        if (b == Blocks.COMPARATOR) return "comparator";
        if (b == Blocks.REDSTONE_TORCH) return "torch";
        if (b == Blocks.OBSERVER) return "observer";
        if (b == Blocks.REDSTONE_BLOCK) return "source";
        if (b == Blocks.LEVER) return "source";
        return null;
    }

    private static boolean isSource(Block b) {
        return b == Blocks.REDSTONE_BLOCK || b == Blocks.LEVER || b == Blocks.REDSTONE_TORCH;
    }

    // ---------------- the pure analyzer (headless-testable) ----------------

    /** The five defect rules over a component view. Pure. */
    public static List<Defect> analyze(List<Component> components) {
        List<Defect> out = new ArrayList<>();
        if (components == null || components.isEmpty()) return out;

        boolean anySource = components.stream().anyMatch(c -> c.hasNeighborSource() || "source".equals(c.kind()));

        for (Component c : components) {
            String where = c.x() + ", " + c.y() + ", " + c.z();

            // DEAD_DUST: dust with no source AND no consumer neighbor.
            if ("dust".equals(c.kind()) && !c.hasNeighborSource() && !c.hasNeighborConsumer()) {
                out.add(new Defect("DEAD_DUST", where,
                    "this dust connects to nothing — extend the line or remove it"));
            }

            // REVERSED_REPEATER: repeater in an unpowered cluster (its back
            // faces no source in view).
            if ("repeater".equals(c.kind()) && !c.hasNeighborSource() && !anySource) {
                out.add(new Defect("REVERSED_REPEATER", where,
                    "no power source feeds this repeater — rotate it toward the dust line or add a lever"));
            }

            // UNPOWERED_INPUT: a powered-consumer-facing component in a
            // cluster with zero sources.
            if (("repeater".equals(c.kind()) || "comparator".equals(c.kind()))
                && !anySource && c.hasNeighborConsumer()) {
                out.add(new Defect("UNPOWERED_INPUT", where,
                    "this line feeds a consumer but the whole cluster has no power source"));
            }

            // COMPARATOR_MODE: comparator without side inputs (subtract mode
            // without anything to subtract is a common build slip).
            if ("comparator".equals(c.kind()) && !c.hasSideInput()) {
                out.add(new Defect("COMPARATOR_MODE", where,
                    "comparator has nothing on its side inputs — check the mode switch (compare vs subtract)"));
            }

            // TORCH_TRAP: an unpowered torch in a cluster WITH sources is
            // the burnout signature (torch toggling its own power).
            if ("torch".equals(c.kind()) && c.hasNeighborSource() && !c.powered()) {
                out.add(new Defect("TORCH_TRAP", where,
                    "torch sits in a powered block — burnout risk; move it off the powered face"));
            }
        }
        return out;
    }
}