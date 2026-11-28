package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PacketInterceptor;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayDeque;
import java.util.Deque;

public class VeinMinerModule extends Module {

    private int veinCooldown = 0;
    private final Set<BlockPos> visited = ConcurrentHashMap.newKeySet();
    private final Deque<BlockPos> toMine = new ArrayDeque<>();

    public VeinMinerModule() {
        super("Vein Miner", "Break entire connected ore veins instantly - flood fill algorithm", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        // 7.0.0 P0.1: dead internal "enabled" toggle deleted (never read).
        addSetting(ModuleSetting.number("range", "Range", "Max distance to start vein", 4, 16, 8));
        addSetting(ModuleSetting.toggle("packet", "Packet Mode", "Use packet breaking for instant vein", true));
        addSetting(ModuleSetting.toggle("sameBlock", "Same Block Only", "Only mine same block type", true));
        addSetting(ModuleSetting.toggle("oreOnly", "Ores Only", "Only trigger on ore blocks", true));
        addSetting(ModuleSetting.number("maxVein", "Max Vein Size", "Maximum blocks per vein", 10, 500, 64));
        addSetting(ModuleSetting.number("delay", "Delay", "Ticks between breaks", 0, 5, 0));
        addSetting(ModuleSetting.toggle("autoSwitch", "Auto Switch", "Switch to correct tool", true));
        addSetting(ModuleSetting.toggle("noGhost", "No Ghost Blocks", "Prevent ghost blocks", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Vein Miner enabled");
        veinCooldown = 0;
        visited.clear();
        toMine.clear();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Vein Miner disabled");
        visited.clear();
        toMine.clear();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (veinCooldown > 0) { veinCooldown--; return; }

        World world = player.getWorld();
        if (world == null) return;

        if (toMine.isEmpty()) {
            scanForVein(world);
        }

        if (!toMine.isEmpty()) {
            // 7.0.0 FIX: the per-tick burst was `maxVein` (up to 64 break
            // packets in ONE tick — instant anticheat flag). maxVein now
            // means the VEIN SIZE CAP; the per-tick pace is 1-2 (power-
            // scaled), the honest speed.
            int pace = Math.max(1, Math.min(2, getEffectivePowerLevel() / 2));
            int mined = 0;

            while (!toMine.isEmpty() && mined < pace) {
                BlockPos pos = toMine.pollFirst();
                if (pos == null) continue;

                if (mineBlock(pos)) {
                    mined++;
                    veinCooldown = Math.max(1, getNumber("delay"));
                }
            }
        }
    }

    private void scanForVein(World world) {
        visited.clear();
        int range = getNumber("range");
        BlockPos playerPos = player.getBlockPos();

        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (state.getBlock() == Blocks.AIR) continue;
                    if (!isTriggerBlock(state)) continue;

                    floodFill(pos, state.getBlock());
                    return;
                }
            }
        }
    }

    private boolean isTriggerBlock(BlockState state) {
        if (getToggle("oreOnly")) {
            // 7.0.0 FIX: "deepslate" alone counted the cave FLOOR as a
            // trigger — at deepslate Y-levels the module flood-filled
            // 64-block chunks of plain stone. Trigger on real ore-family
            // names only (ore blocks + ancient debris + netherite family).
            String name = net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).getPath();
            return name.endsWith("_ore") || name.contains("ancient_debris")
                || name.startsWith("netherite_");
        }
        return true;
    }

    private void floodFill(BlockPos start, Block targetBlock) {
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        // 7.0.0 FIX: the seed block was added to visited BEFORE the loop,
        // and the loop's first action was `if (visited.contains(pos))
        // continue;` — the trigger block was NEVER mined. Seed is now
        // enqueued and MINED FIRST.
        visited.add(start);
        toMine.add(start);

        while (!queue.isEmpty() && visited.size() < getNumber("maxVein")) {
            BlockPos pos = queue.pollFirst();

            BlockState state = player.getWorld().getBlockState(pos);
            if (!sameVeinBlock(state, targetBlock)) continue;

            // Neighbors: same-vein matching (ore <-> deepslate_ore cross-
            // variant so a vein crossing the deepslate boundary still
            // chains — 7.0.0 sameBlock setting wired as the strictness).
            for (Direction dir : Direction.values()) {
                BlockPos neighbor = pos.offset(dir);
                if (visited.contains(neighbor)) continue;
                BlockState nState = player.getWorld().getBlockState(neighbor);
                if (sameVeinBlock(nState, targetBlock)) {
                    visited.add(neighbor);
                    toMine.add(neighbor);
                    queue.add(neighbor);
                }
            }
        }
    }

    /**
     * 7.0.0: same-vein matching. The old flood fill required the EXACT
     * same block, so a diamond_ore vein crossing into deepslate_diamond_ore
     * broke at the boundary. sameBlock=strict keeps exact matching;
     * loose (default) matches the ore family (base name minus stone/
     * deepslate prefix/suffix).
     */
    private boolean sameVeinBlock(BlockState state, Block target) {
        if (state == null || state.getBlock() == Blocks.AIR) return false;
        if (getToggle("sameBlock")) {
            return state.getBlock() == target;
        }
        if (state.getBlock() == target) return true;
        // Cross-variant family match: strip deepslate from both names.
        return veinFamily(state.getBlock()).equals(veinFamily(target));
    }

    /** The ore family name: diamond_ore/deepslate_diamond_ore -> "diamond_ore". */
    private static String veinFamily(Block b) {
        String n = net.minecraft.registry.Registries.BLOCK.getId(b).getPath();
        if (n.startsWith("deepslate_")) n = n.substring("deepslate_".length());
        return n;
    }

    private boolean mineBlock(BlockPos pos) {
        World world = player.getWorld();
        if (world == null) return false;

        BlockState state = world.getBlockState(pos);
        if (state.getBlock() == Blocks.AIR) return false;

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
        
        var eyePos = player.getEyePos();
        var blockCenter = net.minecraft.util.math.Vec3d.ofCenter(pos);
        var direction = blockCenter.subtract(eyePos);
        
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