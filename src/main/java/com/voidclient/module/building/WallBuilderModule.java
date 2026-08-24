package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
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
 * Wall Generator (Phase 2.4): Build walls between two points.
 * - Configurable height, thickness, material
 * - Gates, battlements, walkways
 */
public class WallBuilderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0;
    private int tickCooldown = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;
    private BlockPos corner1 = null;
    private BlockPos corner2 = null;

    public WallBuilderModule() {
        super("Wall Builder", "Build walls between two wand points", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("material", "Material", "Wall material",
            new String[]{"Cobblestone", "Stone Bricks", "Deepslate Bricks", "Blackstone", "Oak Logs", "End Stone Bricks"}, 0));
        addSetting(ModuleSetting.number("height", "Height", "Wall height", 3, 50, 5));
        addSetting(ModuleSetting.number("thickness", "Thickness", "Wall thickness", 1, 5, 2));
        addSetting(ModuleSetting.toggle("addBattlements", "Battlements", "Add crenellations on top", true));
        addSetting(ModuleSetting.toggle("addWalkway", "Walkway", "Add walkway behind battlements", false));
        addSetting(ModuleSetting.toggle("addGate", "Gate", "Leave space for gate in middle", true));
        addSetting(ModuleSetting.number("gateWidth", "Gate Width", "Gate opening width", 2, 6, 3));
    }

    @Override
    protected void registerDependencies() {
        // Needs building materials
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Wall Builder enabled");
        buildQueue.clear();
        
        // Get wand selection
        var selection = com.voidclient.build.WandSelection.getInstance();
        if (!selection.hasSelection()) {
            VoidClientMod.LOGGER.warn("No wand selection! Select two corners first.");
            disable();
            return;
        }
        
        corner1 = selection.getMinCorner();
        corner2 = selection.getMaxCorner();
        
        if (corner1 == null || corner2 == null) {
            disable();
            return;
        }
        
        generateWall();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Wall Builder disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }
        if (buildQueue.isEmpty() || buildIndex >= buildQueue.size()) {
            if (buildIndex >= buildQueue.size() && !buildQueue.isEmpty()) {
                VoidClientMod.LOGGER.info("Wall complete!");
                disable();
            }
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

    private void generateWall() {
        buildQueue.clear();
        
        int minX = Math.min(corner1.getX(), corner2.getX());
        int maxX = Math.max(corner1.getX(), corner2.getX());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxZ = Math.max(corner1.getZ(), corner2.getZ());
        int baseY = Math.min(corner1.getY(), corner2.getY());
        int height = getNumber("height");
        int thickness = getNumber("thickness");
        
        // Determine wall direction
        boolean xAxis = (maxX - minX) > (maxZ - minZ);
        
        if (xAxis) {
            // Wall along X axis (constant Z)
            int z = minZ;
            int startX = minX, endX = maxX;
            int midX = (startX + endX) / 2;
            int gateWidth = getNumber("gateWidth");
            int gateStart = midX - gateWidth / 2;
            int gateEnd = gateStart + gateWidth;
            
            for (int x = startX; x <= endX; x++) {
                boolean isGate = getToggle("addGate") && x >= gateStart && x < gateEnd;
                
                for (int y = 0; y < getNumber("height"); y++) {
                    if (isGate && y < 3) continue; // Gate opening
                    
                    for (int t = 0; t < getNumber("thickness"); t++) {
                        buildQueue.add(new BlockPos(x, baseY + y, z + t));
                    }
                }
                
                // Battlements
                if (getToggle("addBattlements")) {
                    int topY = baseY + getNumber("height");
                    if (x % 2 == 0) {
                        for (int t = 0; t < getNumber("thickness"); t++) {
                            buildQueue.add(new BlockPos(x, baseY + getNumber("height"), z + t));
                        }
                    }
                }
            }
        } else {
            // Wall along Z axis (constant X)
            int x = minX;
            int startZ = minZ, endZ = maxZ;
            int midZ = (startZ + endZ) / 2;
            int gateWidth = getNumber("gateWidth");
            int gateStart = midZ - gateWidth / 2;
            int gateEnd = gateStart + gateWidth;
            
            for (int z = startZ; z <= endZ; z++) {
                boolean isGate = getToggle("addGate") && z >= gateStart && z < gateEnd;
                
                for (int y = 0; y < getNumber("height"); y++) {
                    if (isGate && y < 3) continue;
                    
                    for (int t = 0; t < getNumber("thickness"); t++) {
                        buildQueue.add(new BlockPos(x + t, baseY + y, z));
                    }
                }
                
                if (getToggle("addBattlements")) {
                    int topY = baseY + getNumber("height");
                    if (z % 2 == 0) {
                        for (int t = 0; t < getNumber("thickness"); t++) {
                            buildQueue.add(new BlockPos(x + t, baseY + getNumber("height"), z));
                        }
                    }
                }
            }
        }
        
        VoidClientMod.LOGGER.info("Wall generated: " + buildQueue.size() + " blocks");
    }

    private Item getMaterial() {
        return switch (getDropdown("material")) {
            case "Stone Bricks" -> Items.STONE_BRICKS;
            case "Deepslate Bricks" -> Items.DEEPSLATE_BRICKS;
            case "Blackstone" -> Items.BLACKSTONE;
            case "Oak Logs" -> Items.OAK_LOG;
            case "End Stone Bricks" -> Items.END_STONE_BRICKS;
            default -> Items.COBBLESTONE;
        };
    }
}