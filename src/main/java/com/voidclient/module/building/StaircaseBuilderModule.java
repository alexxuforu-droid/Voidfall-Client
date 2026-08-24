package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.*;

/**
 * Staircase Builder (Phase 2.4): Auto-build staircases.
 * Types: Straight, Spiral, Ladder, Slab
 */
public class StaircaseBuilderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0;
    private int tickCooldown = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;
    private BlockPos startPos = null;

    public StaircaseBuilderModule() {
        super("Staircase Builder", "Auto-build staircases (straight, spiral, ladder, slab)", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("type", "Type", "Staircase type",
            new String[]{"Straight", "Spiral", "Ladder", "Slab Stairs"}, 0));
        addSetting(ModuleSetting.dropdown("material", "Material", "Block to use",
            new String[]{"Cobblestone", "Stone Bricks", "Oak Planks", "Spruce Planks", "Deepslate Bricks", "Blackstone", "Quartz"}, 0));
        addSetting(ModuleSetting.number("length", "Length", "Number of steps", 4, 100, 20));
        addSetting(ModuleSetting.number("width", "Width", "Staircase width", 1, 5, 2));
        addSetting(ModuleSetting.toggle("addRailing", "Add Railing", "Add fence railing on sides", true));
        addSetting(ModuleSetting.toggle("addLighting", "Add Lighting", "Place torches every 8 steps", true));
    }

    @Override
    protected void registerDependencies() {
        // Needs building materials
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Staircase Builder enabled");
        buildQueue.clear();
        buildIndex = 0;
        state = 0;
        startPos = player.getBlockPos();
        generateStaircase();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Staircase Builder disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }
        if (buildQueue.isEmpty() || buildIndex >= buildQueue.size()) {
            if (buildIndex >= buildQueue.size() && !buildQueue.isEmpty()) {
                VoidClientMod.LOGGER.info("Staircase complete!");
                disable();
            }
            return;
        }

        if (tickCooldown > 0) { tickCooldown--; return; }

        BlockPos target = buildQueue.get(buildIndex);
        
        // Check if already placed
        if (!player.getWorld().getBlockState(target).isAir()) {
            buildIndex++;
            return;
        }

        // Move to position if needed
        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 25) {
            controller.moveTo(net.minecraft.util.math.Vec3d.ofCenter(target).add(0, 1, 0));
            return;
        }

        Item material = getMaterial();
        if (!inventory.hasItem(material)) {
            VoidClientMod.LOGGER.warn("Out of " + material.getName().getString());
            disable();
            return;
        }

        inventory.swapToItem(material);
        if (controller.placeBlock(target, Direction.UP)) {
            buildIndex++;
            tickCooldown = 2;
        }
    }

    private void generateStaircase() {
        buildQueue.clear();
        String type = getDropdown("type");
        int length = getNumber("length");
        int width = getNumber("width");
        
        switch (type) {
            case "Straight" -> generateStraight(length, width);
            case "Spiral" -> generateSpiral(length, width);
            case "Ladder" -> generateLadder(length, width);
            case "Slab Stairs" -> generateSlabStairs(length, width);
        }
        
        VoidClientMod.LOGGER.info("Staircase generated: " + buildQueue.size() + " blocks");
    }

    private void generateStraight(int length, int width) {
        BlockPos pos = startPos;
        Direction facing = player.getHorizontalFacing();
        
        for (int i = 0; i < length; i++) {
            // Step block
            for (int w = 0; w < width; w++) {
                BlockPos offset = getWidthOffset(facing, w, width);
                buildQueue.add(pos.offset(facing, i).up(i).add(offset));
            }
            
            // Railing
            if (getToggle("addRailing")) {
                for (int w = 0; w < width; w++) {
                    BlockPos offset = getWidthOffset(facing, w, width);
                    BlockPos railingPos = pos.offset(facing, i).up(i + 1).add(offset);
                    if (w == 0 || w == width - 1) buildQueue.add(railingPos);
                }
            }
        }
        
        // Lighting
        if (getToggle("addLighting")) {
            for (int i = 7; i < length; i += 8) {
                for (int w = 0; w < width; w++) {
                    if (w == 0 || w == width - 1) {
                        BlockPos offset = getWidthOffset(facing, w, width);
                        buildQueue.add(pos.offset(facing, i).up(i + 1).add(offset));
                    }
                }
            }
        }
    }

    private void generateSpiral(int length, int width) {
        BlockPos center = startPos;
        int radius = Math.max(3, width);
        
        for (int i = 0; i < length; i++) {
            double angle = (i * 2 * Math.PI) / 8; // 8 steps per full circle
            int x = (int) Math.round(center.getX() + radius * Math.cos(angle));
            int z = (int) Math.round(center.getZ() + radius * Math.sin(angle));
            int y = center.getY() + i;
            
            BlockPos step = new BlockPos(x, y, z);
            buildQueue.add(step);
            
            // Center pillar
            buildQueue.add(center.up(i));
            
            // Railing
            if (getToggle("addRailing")) {
                buildQueue.add(step.up());
            }
        }
    }

    private void generateLadder(int length, int width) {
        BlockPos pos = startPos;
        Direction facing = player.getHorizontalFacing();
        
        for (int i = 0; i < length; i++) {
            BlockPos ladderPos = pos.offset(facing, 1).up(i);
            buildQueue.add(ladderPos);
            
            // Backing block
            BlockPos back = pos.offset(facing.getOpposite()).up(i);
            buildQueue.add(back);
        }
    }

    private void generateSlabStairs(int length, int width) {
        // Similar to straight but with slabs
        generateStraight(length, width);
    }

    private BlockPos getWidthOffset(Direction facing, int w, int width) {
        int offset = w - (width - 1) / 2;
        if (facing.getAxis() == Direction.Axis.X) {
            return new BlockPos(0, 0, offset);
        } else {
            return new BlockPos(offset, 0, 0);
        }
    }

    private Item getMaterial() {
        return switch (getDropdown("material")) {
            case "Stone Bricks" -> Items.STONE_BRICKS;
            case "Oak Planks" -> Items.OAK_PLANKS;
            case "Spruce Planks" -> Items.SPRUCE_PLANKS;
            case "Deepslate Bricks" -> Items.DEEPSLATE_BRICKS;
            case "Blackstone" -> Items.BLACKSTONE;
            case "Quartz" -> Items.QUARTZ_BLOCK;
            default -> Items.COBBLESTONE;
        };
    }
}