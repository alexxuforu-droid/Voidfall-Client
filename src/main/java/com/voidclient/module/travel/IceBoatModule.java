package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PathFinder;
import com.voidclient.core.PlayerController;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

/**
 * Ice Boat Pathing (Phase 2.5): High-speed travel on ice roads.
 * - Auto-build ice roads (blue/packed ice)
 * - Navigate with boat at max speed
 * - Auto-detect ice type and adjust
 * - Waypoint system for routes
 */
public class IceBoatModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int state = 0; // 0=idle, 1=building_road, 2=navigating, 3=in_boat
    private int tickCounter = 0;
    private BlockPos targetPos = null;
    private List<BlockPos> roadPath = new ArrayList<>();
    private int roadIndex = 0;
    private BoatEntity currentBoat = null;
    private int boatCooldown = 0;

    public IceBoatModule() {
        super("Ice Boat", "High-speed travel on ice roads (build + navigate)", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Operation mode",
            new String[]{"Build Road", "Navigate", "Auto (Build+Navigate)"}, 2));
        addSetting(ModuleSetting.dropdown("iceType", "Ice Type", "Ice to use for roads",
            new String[]{"Blue Ice", "Packed Ice", "Regular Ice"}, 0));
        addSetting(ModuleSetting.number("roadWidth", "Road Width", "Width of ice road", 1, 5, 2));
        addSetting(ModuleSetting.number("maxRoadLength", "Max Road Length", "Max blocks to build", 100, 5000, 500));
        addSetting(ModuleSetting.toggle("autoBoat", "Auto Boat", "Place and enter boat automatically", true));
        addSetting(ModuleSetting.toggle("breakBoat", "Break Boat", "Break boat at destination", true));
        addSetting(ModuleSetting.toggle("placeTorches", "Place Torches", "Light the road", false));
        addSetting(ModuleSetting.number("searchRadius", "Waypoint Radius", "Find existing ice roads", 50, 200, 100));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.BLUE_ICE, "Needs ice for roads"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Ice Boat enabled");
        state = 0;
        tickCounter = 0;
        roadPath.clear();
        roadIndex = 0;
        currentBoat = null;
        boatCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Ice Boat disabled");
        controller.stop();
        pathFinder.stopPathing();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        
        tickCounter++;
        
        // Check if we're in a boat
        updateBoatState();
        
        String mode = getDropdown("mode");
        
        switch (state) {
            case 0 -> stateIdle(mode);
            case 1 -> stateBuildRoad();
            case 2 -> stateNavigate();
            case 3 -> stateInBoat();
        }
        
        if (boatCooldown > 0) boatCooldown--;
    }

    private void updateBoatState() {
        if (player.getVehicle() instanceof BoatEntity boat) {
            currentBoat = boat;
            if (state != 3) state = 3;
        } else {
            currentBoat = null;
            if (state == 3) {
                state = 0;
            }
        }
    }

    private void stateIdle(String mode) {
        if (targetPos == null) {
            findExistingIceRoad();
            return;
        }
        
        if (mode.equals("Build Road") || mode.equals("Auto (Build+Navigate)")) {
            state = 1;
            calculateRoadPath();
        } else if (mode.equals("Navigate")) {
            state = 2;
        }
    }

    private void findExistingIceRoad() {
        int radius = getNumber("searchRadius");
        List<BlockPos> iceBlocks = scanner.findBlocksCached(player.getBlockPos(), radius,
            Blocks.BLUE_ICE, Blocks.PACKED_ICE, Blocks.ICE);
        
        if (!iceBlocks.isEmpty()) {
            targetPos = iceBlocks.get(iceBlocks.size() - 1);
            VoidClientMod.LOGGER.info("Found ice road, navigating to " + targetPos);
        }
    }

    private void calculateRoadPath() {
        if (targetPos == null) return;
        
        BlockPos start = player.getBlockPos();
        roadPath = pathFinder.findPath(start, targetPos);
        
        if (roadPath == null || roadPath.isEmpty()) {
            roadPath = new ArrayList<>();
            int steps = Math.max(Math.abs(targetPos.getX() - start.getX()), Math.abs(targetPos.getZ() - start.getZ()));
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps;
                int x = start.getX() + (int) ((targetPos.getX() - start.getX()) * t);
                int z = start.getZ() + (int) ((targetPos.getZ() - start.getZ()) * t);
                int y = player.getWorld().getTopY() - 1;
                roadPath.add(new BlockPos(x, y, z));
            }
        }
        
        int maxLen = getNumber("maxRoadLength");
        if (roadPath.size() > maxLen) {
            roadPath = roadPath.subList(0, maxLen);
        }
        
        roadIndex = 0;
        VoidClientMod.LOGGER.info("Road path calculated: " + roadPath.size() + " blocks");
    }

    private void stateBuildRoad() {
        if (roadIndex >= roadPath.size()) {
            VoidClientMod.LOGGER.info("Road building complete!");
            state = getDropdown("mode").equals("Auto (Build+Navigate)") ? 2 : 0;
            return;
        }
        
        if (tickCounter % 4 != 0) return;
        
        BlockPos pos = roadPath.get(roadIndex);
        World world = player.getWorld();
        
        BlockState blockState = world.getBlockState(pos);
        if (blockState.isOf(Blocks.BLUE_ICE) || blockState.isOf(Blocks.PACKED_ICE) || blockState.isOf(Blocks.ICE)) {
            roadIndex++;
            return;
        }
        
        Item iceItem = getIceItem();
        if (!inventory.hasItem(iceItem)) {
            VoidClientMod.LOGGER.warn("Out of " + iceItem.getName().getString() + "!");
            this.state = 0;
            return;
        }
        
        BlockPos below = pos.down();
        if (!world.getBlockState(below).isSolidBlock(world, below)) {
            if (inventory.hasItem(Items.COBBLESTONE)) {
                inventory.swapToItem(Items.COBBLESTONE);
                controller.placeBlock(below, Direction.UP);
                tickCounter += 2;
            }
            return;
        }
        
        inventory.swapToItem(iceItem);
        if (controller.placeBlock(pos, Direction.UP)) {
            if (getToggle("placeTorches") && roadIndex % 20 == 0) {
                placeTorchNearby(pos);
            }
            roadIndex++;
        }
    }

    private void placeTorchNearby(BlockPos pos) {
        if (!inventory.hasItem(Items.TORCH)) return;
        
        for (Direction dir : Direction.Type.HORIZONTAL) {
            BlockPos side = pos.offset(dir);
            if (player.getWorld().getBlockState(side).isAir()) {
                inventory.swapToItem(Items.TORCH);
                controller.placeBlock(side, dir.getOpposite());
                break;
            }
        }
    }

    private void stateNavigate() {
        if (targetPos == null) { state = 0; return; }
        
        if (currentBoat != null) {
            state = 3;
            return;
        }
        
        if (!pathFinder.isPathing()) {
            List<BlockPos> path = pathFinder.findPath(player.getBlockPos(), targetPos);
            if (path != null) {
                pathFinder.startPathing(path);
            }
        }
        
        double dist = player.squaredDistanceTo(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
        if (dist < 25 && getToggle("autoBoat") && boatCooldown <= 0) {
            placeAndEnterBoat();
        }
    }

    private void placeAndEnterBoat() {
        if (!inventory.hasItem(Items.OAK_BOAT) && !inventory.hasItem(Items.SPRUCE_BOAT)) return;
        
        BlockPos placePos = player.getBlockPos().add(0, -1, 0);
        if (player.getWorld().getBlockState(placePos).getFluidState().isEmpty()) return;
        
        inventory.swapToItem(Items.OAK_BOAT);
        
        controller.lookAtBlock(placePos);
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            var hitResult = new net.minecraft.util.hit.BlockHitResult(
                net.minecraft.util.math.Vec3d.ofCenter(placePos),
                Direction.UP, placePos, false
            );
            client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND, hitResult);
        }
        boatCooldown = 40;
    }

    private void stateInBoat() {
        if (currentBoat == null) { state = 0; return; }
        
        if (targetPos == null) return;
        
        // Steer boat towards target
        double dx = targetPos.getX() + 0.5 - currentBoat.getX();
        double dz = targetPos.getZ() + 0.5 - currentBoat.getZ();
        double angle = Math.atan2(-dx, dz);
        
        currentBoat.setYaw((float) Math.toDegrees(angle));
        
        // Boat moves based on player input when riding
        // yaw is set above, forward movement comes from player input
        
        double dist = currentBoat.squaredDistanceTo(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
        if (dist < 4) {
            VoidClientMod.LOGGER.info("Arrived at destination!");
            player.stopRiding();
            state = 0;
        }
    }

    private Item getIceItem() {
        return switch (getDropdown("iceType")) {
            case "Packed Ice" -> Items.PACKED_ICE;
            case "Regular Ice" -> Items.ICE;
            default -> Items.BLUE_ICE;
        };
    }

    public void setTarget(BlockPos pos) {
        this.targetPos = pos;
    }
}