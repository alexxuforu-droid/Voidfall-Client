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
 * Fence Builder (Phase 2.4): Build fences in patterns.
 * - Perimeter, animal pens, custom paths
 * - Gates, fence gates, different fence types
 */
public class FenceBuilderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0;
    private int tickCooldown = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;
    private BlockPos corner1 = null;
    private BlockPos corner2 = null;

    public FenceBuilderModule() {
        super("Fence Builder", "Build fences (perimeter, pens, paths)", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("pattern", "Pattern", "Fence layout",
            new String[]{"Perimeter", "Rectangle Pen", "Circle Pen", "Path", "Custom Points"}, 0));
        addSetting(ModuleSetting.dropdown("fenceType", "Fence Type", "Type of fence",
            new String[]{"Oak", "Spruce", "Birch", "Jungle", "Acacia", "Dark Oak", "Mangrove", "Bamboo", "Nether Brick", "Warped", "Crimson"}, 0));
        addSetting(ModuleSetting.toggle("addGate", "Add Gate", "Add fence gate", true));
        addSetting(ModuleSetting.number("gateEvery", "Gate Every", "Place gate every N segments", 10, 100, 20));
        addSetting(ModuleSetting.number("penWidth", "Pen Width", "Pen width (for pen patterns)", 5, 50, 10));
        addSetting(ModuleSetting.number("penLength", "Pen Length", "Pen length", 5, 50, 10));
    }

    @Override
    protected void registerDependencies() {}

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Fence Builder enabled");
        buildQueue.clear();
        
        var selection = com.voidclient.build.WandSelection.getInstance();
        if (!selection.hasSelection()) {
            corner1 = player.getBlockPos();
            corner2 = player.getBlockPos().add(getNumber("penWidth"), 0, getNumber("penLength"));
        } else {
            corner1 = selection.getMinCorner();
            corner2 = selection.getMaxCorner();
        }
        
        generateFence();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Fence Builder disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }
        if (buildQueue.isEmpty() || buildIndex >= buildQueue.size()) {
            if (buildIndex >= buildQueue.size() && !buildQueue.isEmpty()) {
                VoidClientMod.LOGGER.info("Fence complete!");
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

        Item material = getFenceItem();
        if (!inventory.hasItem(material)) {
            VoidClientMod.LOGGER.warn("Out of fence material");
            disable();
            return;
        }

        inventory.swapToItem(material);
        if (controller.placeBlock(target, Direction.UP)) {
            buildIndex++;
            tickCooldown = 2;
        }
    }

    private void generateFence() {
        buildQueue.clear();
        
        int minX = Math.min(corner1.getX(), corner2.getX());
        int maxX = Math.max(corner1.getX(), corner2.getX());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxZ = Math.max(corner1.getZ(), corner2.getZ());
        int baseY = Math.min(corner1.getY(), corner2.getY());
        
        String pattern = getDropdown("pattern");
        
        switch (pattern) {
            case "Perimeter" -> generatePerimeter(minX, maxX, minZ, maxZ, baseY);
            case "Rectangle Pen" -> generateRectPen(minX, maxX, minZ, maxZ, baseY);
            case "Circle Pen" -> generateCirclePen(baseY);
            case "Path" -> generatePath(minX, maxX, minZ, maxZ, baseY);
            case "Custom Points" -> generateCustom(baseY);
        }
        
        VoidClientMod.LOGGER.info("Fence generated: " + buildQueue.size() + " blocks");
    }

    private void generatePerimeter(int minX, int maxX, int minZ, int maxZ, int y) {
        int gateInterval = getNumber("gateEvery");
        int segment = 0;
        
        // Bottom edge
        for (int x = minX; x <= maxX; x++) {
            if (getToggle("addGate") && segment % gateInterval == 0 && x != minX && x != maxX) {
                buildQueue.add(new BlockPos(x, y, minZ - 1)); // Gate position
            } else {
                buildQueue.add(new BlockPos(x, y, minZ));
            }
            segment++;
        }
        // Right edge
        for (int z = minZ + 1; z <= maxZ; z++) {
            if (getToggle("addGate") && segment % gateInterval == 0) {
                buildQueue.add(new BlockPos(maxX, y, z - 1));
            } else {
                buildQueue.add(new BlockPos(maxX, y, z));
            }
            segment++;
        }
        // Top edge
        for (int x = maxX - 1; x >= minX; x--) {
            if (getToggle("addGate") && segment % gateInterval == 0) {
                buildQueue.add(new BlockPos(x, y, maxZ + 1));
            } else {
                buildQueue.add(new BlockPos(x, y, maxZ));
            }
            segment++;
        }
        // Left edge
        for (int z = maxZ - 1; z > minZ; z--) {
            if (getToggle("addGate") && segment % gateInterval == 0) {
                buildQueue.add(new BlockPos(minX, y, z + 1));
            } else {
                buildQueue.add(new BlockPos(minX, y, z));
            }
            segment++;
        }
    }

    private void generateRectPen(int minX, int maxX, int minZ, int maxZ, int y) {
        generatePerimeter(minX, maxX, minZ, maxZ, y);
    }

    private void generateCirclePen(int y) {
        BlockPos center = player.getBlockPos();
        int radius = Math.max(getNumber("penWidth"), getNumber("penLength")) / 2;
        
        for (int i = 0; i < 64; i++) {
            double angle = i * 2 * Math.PI / 64;
            int x = (int) Math.round(center.getX() + radius * Math.cos(angle));
            int z = (int) Math.round(center.getZ() + radius * Math.sin(angle));
            
            if (getToggle("addGate") && i % getNumber("gateEvery") == 0 && i != 0) {
                // Skip for gate
            } else {
                buildQueue.add(new BlockPos(x, y, z));
            }
        }
    }

    private void generatePath(int minX, int maxX, int minZ, int maxZ, int y) {
        // Path along X axis
        for (int x = minX; x <= maxX; x++) {
            buildQueue.add(new BlockPos(x, y, minZ));
            buildQueue.add(new BlockPos(x, y, maxZ));
        }
    }

    private void generateCustom(int y) {
        // Would use custom waypoints
    }

    private Item getFenceItem() {
        return switch (getDropdown("fenceType")) {
            case "Spruce" -> Items.SPRUCE_FENCE;
            case "Birch" -> Items.BIRCH_FENCE;
            case "Jungle" -> Items.JUNGLE_FENCE;
            case "Acacia" -> Items.ACACIA_FENCE;
            case "Dark Oak" -> Items.DARK_OAK_FENCE;
            case "Mangrove" -> Items.MANGROVE_FENCE;
            case "Bamboo" -> Items.BAMBOO_FENCE;
            case "Nether Brick" -> Items.NETHER_BRICK_FENCE;
            case "Warped" -> Items.WARPED_FENCE;
            case "Crimson" -> Items.CRIMSON_FENCE;
            default -> Items.OAK_FENCE;
        };
    }
}