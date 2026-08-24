package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vein Miner (Phase 2.2): Instantly mine connected same-type blocks.
 * - Flood-fill algorithm for connected veins
 * - Configurable max vein size
 * - Tool requirement (correct tool for block)
 * - Blacklist/whitelist blocks
 */
public class VeinMinerModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int mineCooldown = 0;
    private int blocksMined = 0;

    public int getBlocksMined() {
        return blocksMined;
    }
    
    private final Set<BlockPos> visited = ConcurrentHashMap.newKeySet();
    private final Queue<BlockPos> toMine = new ArrayDeque<>();

    public VeinMinerModule() {
        super("Vein Miner", "Mine entire connected veins of same block type", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle vein miner", false));
        addSetting(ModuleSetting.number("maxVeinSize", "Max Vein Size", "Maximum blocks to mine per vein", 16, 512, 64));
        addSetting(ModuleSetting.toggle("requireTool", "Require Correct Tool", "Only mine if holding correct tool", true));
        addSetting(ModuleSetting.toggle("sneakToActivate", "Sneak to Activate", "Only mine veins while sneaking", true));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Which blocks to vein mine",
            new String[]{"Ores Only", "All Same Type", "Whitelist Only"}, 0));
        addSetting(ModuleSetting.number("range", "Range", "Max distance from initial block", 4, 16, 8));
    }

    @Override
    protected void registerDependencies() {
        // Needs a pickaxe for ores
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Vein Miner enabled");
        blocksMined = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Vein Miner disabled. Mined: " + blocksMined);
        visited.clear();
        toMine.clear();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (getToggle("sneakToActivate") && !player.isSneaking()) return;
        if (mineCooldown > 0) { mineCooldown--; return; }

        // Check if player is mining a block
        var client = MinecraftClient.getInstance();
        if (client.interactionManager == null) return;
        
        // Get the block being looked at
        var hitResult = client.crosshairTarget;
        if (hitResult == null || hitResult.getType() != HitResult.Type.BLOCK) return;
        
        BlockHitResult blockHit = (BlockHitResult) hitResult;
        BlockPos targetPos = blockHit.getBlockPos();
        BlockState targetState = player.getWorld().getBlockState(targetPos);
        Block targetBlock = targetState.getBlock();
        
        if (targetBlock == Blocks.AIR) return;
        
        // Check if we should vein mine this block
        if (!shouldVeinMine(targetBlock, targetState)) return;
        
        // Check tool requirement
        if (getToggle("requireTool") && !hasCorrectTool(targetState)) return;
        
        // Start vein mining
        startVeinMine(targetPos, targetBlock);
    }

    private boolean shouldVeinMine(Block block, BlockState state) {
        String mode = getDropdown("mode");
        
        if (mode.equals("Ores Only")) {
            String name = block.toString().toLowerCase();
            return name.contains("ore") || name.contains("deepslate") || 
                   block == Blocks.RAW_IRON_BLOCK || block == Blocks.RAW_GOLD_BLOCK || 
                   block == Blocks.RAW_COPPER_BLOCK;
        } else if (mode.equals("Whitelist Only")) {
            // Would check a configurable whitelist
            return isWhitelisted(block);
        }
        return true; // All same type
    }

    private boolean isWhitelisted(Block block) {
        String name = block.toString().toLowerCase();
        return name.contains("ore") || name.contains("diamond") || name.contains("emerald") ||
               name.contains("ancient_debris") || name.contains("netherite") || name.contains("gold");
    }

    private boolean hasCorrectTool(BlockState state) {
        ItemStack stack = player.getMainHandStack();
        return stack.isSuitableFor(state);
    }

    private void startVeinMine(BlockPos startPos, Block targetBlock) {
        visited.clear();
        toMine.clear();
        
        // Flood fill to find connected blocks
        floodFill(startPos, targetBlock);
        
        if (toMine.isEmpty()) return;
        
        // Limit vein size
        int maxSize = getNumber("maxVeinSize");
        if (toMine.size() > maxSize) {
            // Trim to max size
            List<BlockPos> limited = new ArrayList<>(toMine);
            limited.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(player.getBlockPos())));
            toMine.clear();
            for (int i = 0; i < maxSize; i++) {
                toMine.add(limited.get(i));
            }
        }
        
        VoidClientMod.LOGGER.info("Vein Miner: Found vein of " + toMine.size() + " blocks");
    }

    private void floodFill(BlockPos start, Block targetBlock) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);
        
        int range = getNumber("range");
        int maxDistSq = range * range;
        
        while (!queue.isEmpty() && visited.size() < getNumber("maxVeinSize")) {
            BlockPos current = queue.poll();
            
            // Check distance from start
            if (current.getSquaredDistance(start) > maxDistSq) continue;
            
            toMine.add(current);
            
            // Check 6 neighbors
            for (Direction dir : Direction.values()) {
                BlockPos neighbor = current.offset(dir);
                
                if (visited.contains(neighbor)) continue;
                if (neighbor.getSquaredDistance(start) > maxDistSq) continue;
                
                BlockState state = player.getWorld().getBlockState(neighbor);
                if (state.getBlock() == targetBlock) {
                    visited.add(neighbor);
                    queue.add(neighbor);
                }
            }
        }
    }

    // Override the mining behavior to process the queue
    // This would integrate with the player controller's breakBlock
}