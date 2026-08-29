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
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle vein miner", false));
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
        if (!getToggle("enabled")) return;
        if (veinCooldown > 0) { veinCooldown--; return; }

        World world = player.getWorld();
        if (world == null) return;

        if (toMine.isEmpty()) {
            scanForVein(world);
        }

        if (!toMine.isEmpty()) {
            int maxPerTick = getNumber("maxVein");
            int mined = 0;

            while (!toMine.isEmpty() && mined < maxPerTick) {
                BlockPos pos = toMine.pollFirst();
                if (pos == null) continue;

                if (mineBlock(pos)) {
                    mined++;
                    veinCooldown = getNumber("delay");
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
            String name = state.getBlock().toString().toLowerCase();
            return name.contains("ore") || name.contains("deepslate") || 
                   name.contains("ancient_debris") || name.contains("netherite");
        }
        return true;
    }

    private void floodFill(BlockPos start, Block targetBlock) {
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty() && visited.size() < getNumber("maxVein")) {
            BlockPos pos = queue.pollFirst();
            
            if (visited.contains(pos)) continue;
            visited.add(pos);

            BlockState state = player.getWorld().getBlockState(pos);
            if (state.getBlock() != targetBlock) continue;

            toMine.add(pos);

            for (Direction dir : Direction.values()) {
                BlockPos neighbor = pos.offset(dir);
                if (!visited.contains(neighbor)) {
                    BlockState nState = player.getWorld().getBlockState(neighbor);
                    if (nState.getBlock() == targetBlock) {
                        queue.add(neighbor);
                    }
                }
            }
        }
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