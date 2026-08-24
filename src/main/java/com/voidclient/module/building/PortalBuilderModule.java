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

import java.util.*;

/**
 * Portal Builder (Phase 2.4): Auto-build Nether/End portals.
 * - Correct frame dimensions
 * - Auto-light with flint & steel
 * - Corner blocks optional
 */
public class PortalBuilderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0;
    private int tickCooldown = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;

    public PortalBuilderModule() {
        super("Portal Builder", "Build Nether/End portals", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("type", "Portal Type", "Type of portal",
            new String[]{"Nether Portal", "End Portal"}, 0));
        addSetting(ModuleSetting.toggle("autoLight", "Auto Light", "Light portal with flint & steel", true));
        addSetting(ModuleSetting.toggle("includeCorners", "Corners", "Include corner blocks (not required)", false));
        addSetting(ModuleSetting.dropdown("orientation", "Orientation", "Portal facing direction",
            new String[]{"Auto (Face Player)", "North-South", "East-West"}, 0));
    }

    @Override
    protected void registerDependencies() {
        // Needs obsidian for nether portal, end portal frames + eyes for end portal
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Portal Builder enabled");
        buildQueue.clear();
        buildIndex = 0;
        
        String type = getDropdown("type");
        if (type.equals("Nether Portal")) {
            generateNetherPortal();
        } else {
            generateEndPortal();
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Portal Builder disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }
        if (buildQueue.isEmpty() || buildIndex >= buildQueue.size()) {
            if (buildIndex >= buildQueue.size() && !buildQueue.isEmpty()) {
                VoidClientMod.LOGGER.info("Portal frame complete!");
                if (getToggle("autoLight")) {
                    lightPortal();
                }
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
            tickCooldown = 3;
        }
    }

    private void generateNetherPortal() {
        buildQueue.clear();
        
        BlockPos pos = player.getBlockPos();
        String orientation = getDropdown("orientation");
        
        // Nether portal: 4x5 frame (2x3 interior)
        // Minimum: 4 wide x 5 tall (without corners)
        // With corners: 4x5 full frame
        
        boolean ns = orientation.equals("North-South") || (orientation.equals("Auto (Face Player)") && 
            (player.getHorizontalFacing() == Direction.NORTH || player.getHorizontalFacing() == Direction.SOUTH));
        
        int width = ns ? 2 : 3; // interior width
        int depth = ns ? 3 : 2; // interior depth (for frame)
        
        // Frame is 4x5 (including corners if enabled)
        int frameW = getToggle("includeCorners") ? 4 : 2; // horizontal
        int frameH = 5; // vertical
        
        // Base position - build in front of player
        Direction facing = ns ? Direction.NORTH : Direction.EAST;
        BlockPos base = pos.offset(facing, 2).down();
        
        // Build frame
        for (int y = 0; y < frameH; y++) {
            for (int x = 0; x <= frameW + 1; x++) {
                boolean isCorner = (x == 0 || x == frameW + 1) && (y == 0 || y == frameH - 1);
                boolean isSide = (x == 0 || x == frameW + 1);
                boolean isTopBottom = (y == 0 || y == frameH - 1);
                
                if (getToggle("includeCorners") || !isCorner) {
                    if (isSide || isTopBottom) {
                        BlockPos offset = ns 
                            ? new BlockPos(base.getX() + x, base.getY() + y, base.getZ())
                            : new BlockPos(base.getX(), base.getY() + y, base.getZ() + x);
                        buildQueue.add(offset);
                    }
                }
            }
        }
        
        // Vertical sides
        for (int y = 1; y < frameH - 1; y++) {
            // Left side
            BlockPos left = ns 
                ? new BlockPos(base.getX(), base.getY() + y, base.getZ())
                : new BlockPos(base.getX(), base.getY() + y, base.getZ() + frameW + 1);
            buildQueue.add(left);
            
            // Right side
            BlockPos right = ns
                ? new BlockPos(base.getX() + frameW + 1, base.getY() + y, base.getZ())
                : new BlockPos(base.getX(), base.getY() + y, base.getZ() + frameW + 1);
            buildQueue.add(right);
        }
        
        VoidClientMod.LOGGER.info("Nether portal frame: " + buildQueue.size() + " obsidian blocks");
    }

    private void generateEndPortal() {
        buildQueue.clear();
        
        // End portal: 5x5 ring of end portal frames with eyes of ender
        // Must be built in a stronghold or creative, but we can place frames
        
        BlockPos pos = player.getBlockPos().up();
        
        // 5x5 frame with empty center (3x3)
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (x == 0 && z == 0) continue; // Center empty
                if (Math.abs(x) == 2 && Math.abs(z) == 2) continue; // Corners not needed
                
                buildQueue.add(pos.add(x, 0, z));
            }
        }
        
        VoidClientMod.LOGGER.info("End portal frame: " + buildQueue.size() + " frames needed");
    }

    private void lightPortal() {
        // Find a block inside the portal to light
        if (buildQueue.isEmpty()) return;
        
        BlockPos inside = buildQueue.get(0).up(); // Rough approximation
        
        if (inventory.hasItem(Items.FLINT_AND_STEEL)) {
            inventory.swapToItem(Items.FLINT_AND_STEEL);
            controller.interactBlock(inside);
            VoidClientMod.LOGGER.info("Portal lit!");
        }
    }

    private Item getMaterial() {
        String type = getDropdown("type");
        if (type.equals("Nether Portal")) {
            return Items.OBSIDIAN;
        } else {
            return Items.END_PORTAL_FRAME;
        }
    }
}