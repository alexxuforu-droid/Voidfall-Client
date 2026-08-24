package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.*;

/**
 * Scaffold Walk (Phase 2.5): Auto-bridge while walking continuously.
 * - Places blocks under you as you move
 * - Configurable length, width, material
 * - Auto-cleanup behind you
 */
public class ScaffoldWalkModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int lastBlockX = 0, lastBlockZ = 0;
    private int blocksPlaced = 0;

    public ScaffoldWalkModule() {
        super("Scaffold Walk", "Auto-bridge while walking (continuous)", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("material", "Material", "Bridge material",
            new String[]{"Cobblestone", "Dirt", "End Stone", "Netherrack", "Obsidian", "Wool", "Concrete"}, 0));
        addSetting(ModuleSetting.number("width", "Width", "Bridge width", 1, 4, 1));
        addSetting(ModuleSetting.number("maxLength", "Max Length", "Max blocks ahead", 10, 100, 30));
        addSetting(ModuleSetting.toggle("cleanup", "Cleanup Behind", "Remove blocks behind you", false));
        addSetting(ModuleSetting.number("cleanupDist", "Cleanup Distance", "Blocks behind to remove", 5, 50, 10));
        addSetting(ModuleSetting.toggle("sneakOnly", "Sneak Only", "Only place while sneaking", true));
    }

    @Override
    protected void registerDependencies() {
        // Needs building materials
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Scaffold Walk enabled");
        blocksPlaced = 0;
        lastBlockX = 0;
        lastBlockZ = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Scaffold Walk disabled. Placed: " + blocksPlaced);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (getToggle("sneakOnly") && !player.isSneaking()) return;
        
        // Get block under player
        BlockPos under = player.getBlockPos().down();
        
        // Check if we moved to a new block
        int currentX = player.getBlockX();
        int currentZ = player.getBlockZ();
        
        if (currentX == lastBlockX && currentZ == lastBlockZ) return;
        
        lastBlockX = currentX;
        lastBlockZ = currentZ;
        
        // Check if there's air under us
        BlockPos underPos = player.getBlockPos().down();
        if (!player.getWorld().getBlockState(underPos).isAir()) return;
        
        // Place bridge blocks ahead in movement direction
        Direction facing = player.getHorizontalFacing();
        int width = getNumber("width");
        int maxLen = getNumber("maxLength");
        
        // Place a line of blocks ahead
        for (int i = 1; i <= maxLen; i++) {
            BlockPos placePos = player.getBlockPos().offset(facing, i).down();
            
            if (player.getWorld().getBlockState(placePos).isAir()) {
                // Place with width
                for (int w = -width/2; w <= width/2; w++) {
                    BlockPos offset = getWidthOffset(facing, w);
                    BlockPos finalPos = placePos.add(offset);
                    
                    if (blocksPlaced >= getNumber("maxLength") * width) break;
                    
                    if (player.getWorld().getBlockState(finalPos).isAir()) {
                        placeBlock(finalPos);
                        blocksPlaced++;
                    }
                }
            }
        }
        
        // Cleanup behind
        if (getToggle("cleanup") && blocksPlaced > getNumber("cleanupDist") * width) {
            cleanupBehind();
        }
    }

    private void placeBlock(BlockPos pos) {
        if (!inventory.hasItem(getMaterial())) return;
        
        inventory.swapToItem(getMaterial());
        controller.lookAtBlock(pos);
        if (this.client.interactionManager != null) {
            var hitResult = new net.minecraft.util.hit.BlockHitResult(
                net.minecraft.util.math.Vec3d.ofCenter(pos),
                Direction.UP, pos, false
            );
            this.client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND, hitResult);
        }
    }

    private void cleanupBehind() {
        // Remove blocks behind player
        Direction facing = player.getHorizontalFacing().getOpposite();
        int cleanupDist = getNumber("cleanupDist");
        int width = getNumber("width");
        
        for (int i = 1; i <= cleanupDist; i++) {
            BlockPos checkPos = player.getBlockPos().offset(facing, i).down();
            
            for (int w = -width/2; w <= width/2; w++) {
                BlockPos offset = getWidthOffset(facing, w);
                BlockPos finalPos = checkPos.add(offset);
                
                if (!player.getWorld().getBlockState(finalPos).isAir()) {
                    // Break block
                    controller.breakBlock(finalPos);
                }
            }
        }
    }

    private BlockPos getWidthOffset(Direction facing, int w) {
        if (facing.getAxis() == Direction.Axis.X) {
            return new BlockPos(0, 0, w);
        } else {
            return new BlockPos(w, 0, 0);
        }
    }

    private Item getMaterial() {
        return switch (getDropdown("material")) {
            case "Dirt" -> Items.DIRT;
            case "End Stone" -> Items.END_STONE;
            case "Netherrack" -> Items.NETHERRACK;
            case "Obsidian" -> Items.OBSIDIAN;
            case "Wool" -> Items.WHITE_WOOL;
            case "Concrete" -> Items.WHITE_CONCRETE;
            default -> Items.COBBLESTONE;
        };
    }
}