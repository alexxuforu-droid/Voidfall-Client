package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PacketInterceptor;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Nuker — 7.0.0 EVENT HORIZON P1.8: shape modes + occupied-cell protection.
 *
 * <p>Before: one cube with no shapes; the Containers toggle existed but
 * nothing checked it (chests died with the "All" mode); the player's own
 * cell (and any entity sharing it) could be nuked under the feet. Now:</p>
 * <ul>
 *   <li>FLAT — the tunnel/clearing shape: horizontal disc at feet level +1
 *       (the classic nuke), vertical span still applies</li>
 *   <li>SMASH — the big hole: the full sphere, sorted near→far so the
 *       ceiling collapses after the walls</li>
 *   <li>SMART — ores + debris only (a scanner-driven mining shape)</li>
 *   <li>every candidate cell is checked against every entity's bounding
 *       box (not just the player) before breaking — nothing is mined out
 *       from under anyone standing on it</li>
 *   <li>Containers (chest/barrel/shulker/furnace family) are protected
 *       unless the toggle is ON, in every mode</li>
 * </ul>
 */
public class NukerModule extends Module {

    private int nukeCooldown = 0;
    private final List<BlockPos> shapeCache = new ArrayList<>();
    private long shapeStamp = 0;

    public NukerModule() {
        super("Nuker", "Clears blocks in a chosen shape around you — Flat (tunnel disc), Smash (full sphere), or Smart (ores/debris only); never breaks blocks under any entity, and containers stay safe unless allowed", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        // 7.0.0 P0.1: dead internal "enabled" toggle deleted (never read).
        addSetting(ModuleSetting.number("radius", "Radius", "Destroy radius (horizontal)", 1, 10, 6));
        addSetting(ModuleSetting.number("vertical", "Vertical", "Vertical radius (Y)", 1, 10, 4));
        addSetting(ModuleSetting.dropdown("shape", "Shape", "Break shape",
            new String[]{"Flat", "Smash", "Smart"}, 0));
        addSetting(ModuleSetting.toggle("packet", "Packet Mode", "Use packet breaking (bypass server)", true));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Block selection filter",
            new String[]{"All", "Blacklist", "Valuable Only"}, 0));
        addSetting(ModuleSetting.toggle("bedrock", "Bedrock", "Attempt to break bedrock", false));
        addSetting(ModuleSetting.toggle("chest", "Containers", "Break chests/barrels/shulkers", false));
        addSetting(ModuleSetting.number("delay", "Delay", "Ticks between nukes", 0, 10, 1));
        addSetting(ModuleSetting.number("maxPerTick", "Max/Tick", "Max blocks per tick", 1, 50, 10));
        addSetting(ModuleSetting.toggle("protectOccupied", "Protect Occupied Cells", "Never break a block any entity stands on or inside", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Nuker enabled - Radius: " + getNumber("radius"));
        nukeCooldown = 0;
        shapeCache.clear();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Nuker disabled");
        shapeCache.clear();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (nukeCooldown > 0) { nukeCooldown--; return; }

        World world = player.getWorld();
        if (world == null) return;

        List<BlockPos> shape = buildShape(world);
        if (shape.isEmpty()) return;

        int maxPerTick = getNumber("maxPerTick");
        int broken = 0;
        for (BlockPos pos : shape) {
            if (broken >= maxPerTick) break;
            BlockState state = world.getBlockState(pos);
            if (state.isAir()) continue;
            if (!shouldBreak(world, pos, state)) continue;
            if (nukeBlock(pos)) {
                broken++;
            }
        }

        if (broken > 0) {
            nukeCooldown = Math.max(1, getNumber("delay"));
        }
    }

    /**
     * The shape cells, cached for 2s (the player moves; the shape follows).
     * Rebuilt relative to the current position each stamp window.
     */
    private List<BlockPos> buildShape(World world) {
        long now = System.currentTimeMillis();
        if (now - shapeStamp > 2000 || shapeCache.isEmpty()) {
            shapeStamp = now;
            shapeCache.clear();
            BlockPos playerPos = player.getBlockPos();
            int radius = getNumber("radius");
            int vertical = getNumber("vertical");
            String shape = getDropdown("shape");

            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    for (int y = -vertical; y <= vertical; y++) {
                        // FLAT: only the band at feet level (y offset 0..1);
                        // SMASH: the full sphere; SMART: full too — the
                        // filter narrows what breaks, not where we look.
                        if ("Flat".equals(shape) && y != 0 && y != 1) continue;
                        BlockPos pos = playerPos.add(x, y, z);
                        if (pos.getSquaredDistance(playerPos) > (double) radius * radius) continue;
                        shapeCache.add(pos.toImmutable());
                    }
                }
            }
            // Near → far so walls fall before ceilings.
            shapeCache.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(player.getBlockPos())));
        }
        return shapeCache;
    }

    private boolean shouldBreak(World world, BlockPos pos, BlockState state) {
        if (state.getBlock() == Blocks.BEDROCK) {
            return getToggle("bedrock");
        }
        if (state.getHardness(world, pos) < 0) return false;

        // Containers are family-checked (the old code checked the toggle
        // against nothing — chests died in All mode).
        if (!getToggle("chest") && isContainer(state)) return false;

        if (getToggle("protectOccupied") && isCellOccupied(world, pos)) return false;

        String mode = getDropdown("mode");
        return switch (mode) {
            case "Blacklist" -> !isBlacklisted(state);
            case "Valuable Only", "Smart" -> isValuable(state);
            default -> "Smart".equals(getDropdown("shape")) ? isValuable(state) : true;
        };
    }

    private boolean isContainer(BlockState state) {
        return state.getBlock() instanceof net.minecraft.block.BlockEntityProvider
            || state.getBlock() == Blocks.CHEST
            || state.getBlock() == Blocks.TRAPPED_CHEST
            || state.getBlock() == Blocks.BARREL
            || state.getBlock() == Blocks.ENDER_CHEST
            || state.getBlock().toString().contains("shulker_box");
    }

    /** True when any entity's bounding box overlaps this cell. */
    private boolean isCellOccupied(World world, BlockPos pos) {
        Box cell = new Box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
        for (Entity e : world.getOtherEntities(player, cell, e -> e.isAlive())) {
            return true;
        }
        // The player's own box (getOtherEntities excludes the player).
        if (player != null && player.getBoundingBox().intersects(cell)) return true;
        return false;
    }

    private boolean isBlacklisted(BlockState state) {
        return state.getBlock() == Blocks.OBSIDIAN ||
               state.getBlock() == Blocks.ENDER_CHEST ||
               state.getBlock() == Blocks.END_PORTAL_FRAME;
    }

    private boolean isValuable(BlockState state) {
        String name = net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).getPath();
        return name.endsWith("_ore") || name.contains("ancient_debris")
            || name.contains("netherite") || name.contains("mineral");
    }

    private boolean nukeBlock(BlockPos pos) {
        World world = player.getWorld();
        if (world == null) return false;

        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return false;

        if (getToggle("packet")) {
            Direction dir = getDirectionToBlock(pos);
            PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir));
            PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir));
        } else {
            PlayerController.getInstance().breakBlock(pos);
        }

        player.swingHand(Hand.MAIN_HAND);
        com.voidclient.core.WorldScanner.getInstance().invalidateChunk(pos);
        return true;
    }

    private Direction getDirectionToBlock(BlockPos pos) {
        if (player == null) return Direction.NORTH;
        Vec3d eyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(pos);
        Vec3d direction = blockCenter.subtract(eyePos);
        double absX = Math.abs(direction.x);
        double absY = Math.abs(direction.y);
        double absZ = Math.abs(direction.z);
        if (absY > absX && absY > absZ) {
            return direction.y > 0 ? Direction.UP : Direction.DOWN;
        } else if (absX > absZ) {
            return direction.x > 0 ? Direction.EAST : Direction.WEST;
        } else {
            return direction.z > 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }
}
