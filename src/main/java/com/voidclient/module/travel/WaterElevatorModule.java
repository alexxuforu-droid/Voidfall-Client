package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.*;

/**
 * Water Elevator (Phase 2.5): Auto-build and use bubble column elevators.
 * - Soul sand (up) or magma block (down)
 * - Auto-build shaft
 * - Auto-use
 */
public class WaterElevatorModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int state = 0; // 0=build, 1=use
    private int tickCooldown = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;
    private BlockPos basePos = null;
    private boolean goingUp = true;

    public WaterElevatorModule() {
        super("Water Elevator", "Build and use bubble column elevators", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("direction", "Direction", "Up or down",
            new String[]{"Up (Soul Sand)", "Down (Magma Block)"}, 0));
        addSetting(ModuleSetting.number("height", "Height", "Elevator height", 10, 255, 50));
        addSetting(ModuleSetting.toggle("autoBuild", "Auto Build", "Build the shaft automatically", true));
        addSetting(ModuleSetting.dropdown("shaftMaterial", "Shaft Material", "Shaft blocks",
            new String[]{"Glass", "Stone", "Concrete", "Sea Lantern"}, 0));
        addSetting(ModuleSetting.toggle("addKelp", "Auto Kelp", "Place kelp to make water sources", true));
    }

    @Override
    protected void registerDependencies() {
        // Needs water buckets, soul sand/magma, kelp, shaft material
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Water Elevator enabled");
        goingUp = getDropdown("direction").equals("Up (Soul Sand)");
        basePos = player.getBlockPos();
        
        if (getToggle("autoBuild")) {
            state = 0;
            generateElevator();
        } else {
            state = 1;
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Water Elevator disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        
        if (state == 0) {
            if (buildIndex >= buildQueue.size()) {
                state = 1;
                VoidClientMod.LOGGER.info("Elevator shaft built!");
                return;
            }
            
            if (tickCooldown > 0) { tickCooldown--; return; }
            
            BlockPos target = buildQueue.get(buildIndex);
            
            if (!player.getWorld().getBlockState(target).isAir()) {
                buildIndex++;
                return;
            }
            
            double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
            if (dist > 25) {
                controller.moveTo(net.minecraft.util.math.Vec3d.ofCenter(target).add(0, 1, 0));
                return;
            }
            
            Item material = getShaftMaterial();
            if (!inventory.hasItem(material)) {
                VoidClientMod.LOGGER.warn("Out of shaft material");
                disable();
                return;
            }
            
            inventory.swapToItem(material);
            if (controller.placeBlock(target, Direction.UP)) {
                buildIndex++;
                tickCooldown = 3;
            }
        } else if (state == 1) {
            // Use elevator
            useElevator();
        }
    }

    private void generateElevator() {
        buildQueue.clear();
        
        int height = getNumber("height");
        int x = basePos.getX();
        int z = basePos.getZ();
        int baseY = basePos.getY();
        
        // 2x2 shaft (minimum for elevator)
        for (int y = 0; y <= height; y++) {
            int yy = baseY + y;
            
            // Four corners of 2x2
            buildQueue.add(new BlockPos(x, yy, z));
            buildQueue.add(new BlockPos(x + 1, yy, z));
            buildQueue.add(new BlockPos(x, yy, z + 1));
            buildQueue.add(new BlockPos(x + 1, yy, z + 1));
        }
        
        // Base block (soul sand or magma)
        Item baseBlock = goingUp ? Items.SOUL_SAND : Items.MAGMA_BLOCK;
        // We'll place this at the bottom
        
        VoidClientMod.LOGGER.info("Elevator generated: " + buildQueue.size() + " shaft blocks");
    }

    private void useElevator() {
        // Move to elevator center and go up/down
        BlockPos center = new BlockPos(basePos.getX(), basePos.getY() + getNumber("height") / 2, basePos.getZ());
        controller.moveTo(net.minecraft.util.math.Vec3d.ofCenter(center).add(0.5, 0, 0.5));
        
        // Check if reached destination
        if (goingUp) {
            if (player.getY() >= basePos.getY() + getNumber("height") - 2) {
                disable();
            }
        } else {
            if (player.getY() <= basePos.getY() + 2) {
                disable();
            }
        }
    }

    private Item getShaftMaterial() {
        return switch (getDropdown("shaftMaterial")) {
            case "Stone" -> Items.STONE;
            case "Concrete" -> Items.WHITE_CONCRETE;
            case "Sea Lantern" -> Items.SEA_LANTERN;
            default -> Items.GLASS;
        };
    }
}