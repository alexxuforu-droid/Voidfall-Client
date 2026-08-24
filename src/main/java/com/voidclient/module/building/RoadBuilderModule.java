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
 * Road Builder (Phase 2.4): Build roads between waypoints.
 * - Multiple materials, widths, curbs, lighting
 */
public class RoadBuilderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0;
    private int tickCooldown = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;
    private List<BlockPos> waypoints = new ArrayList<>();

    public RoadBuilderModule() {
        super("Road Builder", "Build roads between waypoints", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("material", "Material", "Road surface",
            new String[]{"Cobblestone", "Stone Bricks", "Stone", "Gravel", "Dirt Path", "Nether Brick", "Blackstone"}, 0));
        addSetting(ModuleSetting.dropdown("curbMaterial", "Curb", "Curb material",
            new String[]{"None", "Cobblestone", "Stone Bricks", "Stone", "Blackstone", "Logs"}, 0));
        addSetting(ModuleSetting.number("width", "Width", "Road width", 2, 10, 3));
        addSetting(ModuleSetting.toggle("addLighting", "Lighting", "Place lamps every 16 blocks", true));
        addSetting(ModuleSetting.toggle("flatten", "Flatten Terrain", "Level the ground under road", true));
    }

    @Override
    protected void registerDependencies() {}

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Road Builder enabled");
        buildQueue.clear();
        
        // Use wand selection for waypoints or use current position as start
        var selection = com.voidclient.build.WandSelection.getInstance();
        if (selection.hasSelection()) {
            // Use selection corners as waypoints
            waypoints.add(selection.getMinCorner());
            waypoints.add(selection.getMaxCorner());
        } else {
            // Just use current position as start, need second point
            waypoints.add(player.getBlockPos());
            VoidClientMod.LOGGER.warn("Select second waypoint with wand or use /void road add");
        }
        
        if (waypoints.size() >= 2) {
            generateRoad();
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Road Builder disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }
        if (buildQueue.isEmpty() || buildIndex >= buildQueue.size()) {
            if (buildIndex >= buildQueue.size() && !buildQueue.isEmpty()) {
                VoidClientMod.LOGGER.info("Road complete!");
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

        Item material = getRoadMaterial();
        if (!inventory.hasItem(material)) {
            VoidClientMod.LOGGER.warn("Out of road material");
            disable();
            return;
        }

        inventory.swapToItem(material);
        if (controller.placeBlock(target, Direction.UP)) {
            buildIndex++;
            tickCooldown = 2;
        }
    }

    private void generateRoad() {
        buildQueue.clear();
        
        if (waypoints.size() < 2) return;
        
        for (int i = 0; i < waypoints.size() - 1; i++) {
            BlockPos start = waypoints.get(i);
            BlockPos end = waypoints.get(i + 1);
            generateSegment(start, end);
        }
        
        VoidClientMod.LOGGER.info("Road generated: " + buildQueue.size() + " blocks");
    }

    private void generateSegment(BlockPos start, BlockPos end) {
        int width = getNumber("width");
        int steps = Math.max(Math.abs(end.getX() - start.getX()), Math.abs(end.getZ() - start.getZ()));
        
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / Math.max(1, steps);
            int x = start.getX() + (int) ((end.getX() - start.getX()) * t);
            int z = start.getZ() + (int) ((end.getZ() - start.getZ()) * t);
            int y = start.getY() + (int) ((end.getY() - start.getY()) * t);
            
            // Find ground level if flattening
            int baseY = y;
            if (getToggle("flatten")) {
                baseY = player.getWorld().getTopY() - 1;
                for (int yy = y; yy > y - 5; yy--) {
                    if (!player.getWorld().getBlockState(new BlockPos(x, yy, z)).isAir()) {
                        baseY = yy + 1;
                        break;
                    }
                }
            }
            
            // Road surface
            int halfW = width / 2;
            for (int wx = -halfW; wx <= halfW; wx++) {
                for (int wz = -halfW; wz <= halfW; wz++) {
                    buildQueue.add(new BlockPos(x + wx, baseY, z + wz));
                }
            }
            
            // Curbs
            if (!getDropdown("curbMaterial").equals("None")) {
                for (int wx = -halfW; wx <= halfW; wx++) {
                    buildQueue.add(new BlockPos(x + wx, baseY + 1, z - halfW - 1));
                    buildQueue.add(new BlockPos(x + wx, baseY + 1, z + halfW + 1));
                }
                for (int wz = -halfW; wz <= halfW; wz++) {
                    buildQueue.add(new BlockPos(x - halfW - 1, baseY + 1, z + wz));
                    buildQueue.add(new BlockPos(x + halfW + 1, baseY + 1, z + wz));
                }
            }
            
            // Lighting
            if (getToggle("addLighting") && i % 16 == 0 && i > 0) {
                buildQueue.add(new BlockPos(x, baseY + 2, z)); // Lamp position
            }
        }
    }

    private Item getRoadMaterial() {
        return switch (getDropdown("material")) {
            case "Stone Bricks" -> Items.STONE_BRICKS;
            case "Stone" -> Items.STONE;
            case "Gravel" -> Items.GRAVEL;
            case "Dirt Path" -> Items.DIRT_PATH;
            case "Nether Brick" -> Items.NETHER_BRICKS;
            case "Blackstone" -> Items.BLACKSTONE;
            default -> Items.COBBLESTONE;
        };
    }
}