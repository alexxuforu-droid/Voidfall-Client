package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class CropFarmModule extends Module {
    
    private PlayerController controller;
    private PathFinder pathFinder;
    private InventoryManager inventory;
    
    private BlockPos farmCenter;
    private int currentPhase = 0; // 0=harvest, 1=plant
    
    private List<BlockPos> cropPositions;
    private List<BlockPos> farmlandPositions;
    private int currentIndex;
    
    private int harvestCount;
    private int plantCount;
    private int breakTicks;
    private boolean breaking;
    
    public CropFarmModule() {
        super("Crop Farming", "Auto-plant, harvest, and replant crops", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
        pathFinder = PathFinder.getInstance();
        inventory = InventoryManager.getInstance();
        cropPositions = new ArrayList<>();
        farmlandPositions = new ArrayList<>();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("farmRadius", "Farm Radius", "Radius to scan for crops", 3, 32, 5));
        addSetting(ModuleSetting.toggle("autoReplant", "Auto Replant", "Replant seeds after harvest", true));
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Crop Farming enabled");
        if (player != null) farmCenter = player.getBlockPos();
        scanFarmArea();
    }
    
    @Override
    public void onDisable() {
        if (harvestCount > 0) {
            com.voidclient.stats.Statistics.getInstance().addCropsHarvested(harvestCount);
        }
        VoidClientMod.LOGGER.info("Crop Farming disabled. Harvested: " + harvestCount + ", Planted: " + plantCount);
        controller.stop();
    }
    
    @Override
    public void onTick() {
        if (player == null || farmCenter == null) return;
        
        // Rescan if done
        if (currentIndex >= cropPositions.size() && currentPhase == 0) {
            scanFarmArea();
        }
        
        switch (currentPhase) {
            case 0 -> performHarvest();
            case 1 -> performPlant();
        }
    }
    
    private void scanFarmArea() {
        World world = player.getWorld();
        if (world == null) return;
        
        cropPositions.clear();
        farmlandPositions.clear();
        
        int radius = getNumber("farmRadius");
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                BlockPos pos = farmCenter.add(x, 0, z);
                BlockState state = world.getBlockState(pos);
                
                if (state.getBlock() instanceof CropBlock crop) {
                    if (crop.isMature(state)) {
                        cropPositions.add(pos);
                    }
                }
                
                if (state.isOf(Blocks.FARMLAND)) {
                    BlockPos above = pos.up();
                    if (world.getBlockState(above).isAir()) {
                        farmlandPositions.add(pos);
                    }
                }
            }
        }
        
        currentIndex = 0;
        VoidClientMod.LOGGER.info("Found " + cropPositions.size() + " crops, " + farmlandPositions.size() + " empty farmland");
    }
    
    private void performHarvest() {
        if (currentIndex >= cropPositions.size()) {
            currentPhase = 1;
            currentIndex = 0;
            return;
        }
        
        BlockPos cropPos = cropPositions.get(currentIndex);
        
        // Move closer if needed
        if (player.squaredDistanceTo(Vec3d.ofCenter(cropPos)) > 4) {
            pathFinder.findPath(player.getBlockPos(), cropPos);
            return;
        }
        
        // Handle break timing
        if (breaking) {
            breakTicks++;
            controller.breakBlock(cropPos);
            if (breakTicks >= 15) { // ~0.75 seconds to break
                breaking = false;
                breakTicks = 0;
                harvestCount++;
                currentIndex++;
            }
            return;
        }
        
        // Start breaking
        controller.lookAtBlock(cropPos);
        breaking = true;
        breakTicks = 0;
    }
    
    private void performPlant() {
        if (currentIndex >= farmlandPositions.size()) {
            currentPhase = 0;
            currentIndex = 0;
            return;
        }
        
        if (!inventory.hasItem(Items.WHEAT_SEEDS)) {
            VoidClientMod.LOGGER.warn("No seeds!");
            return;
        }
        
        BlockPos farmlandPos = farmlandPositions.get(currentIndex);
        BlockPos plantPos = farmlandPos.up();
        
        // Move closer if needed
        if (player.squaredDistanceTo(Vec3d.ofCenter(plantPos)) > 4) {
            pathFinder.findPath(player.getBlockPos(), plantPos);
            return;
        }
        
        // Swap to seeds
        inventory.swapToItem(Items.WHEAT_SEEDS);
        
        // Look at farmland and use seeds on it
        controller.lookAtBlock(farmlandPos);
        
        // Use item on farmland (right-click)
        Vec3d hitPos = Vec3d.ofCenter(farmlandPos);
        BlockHitResult hitResult = new BlockHitResult(hitPos, Direction.UP, farmlandPos, false);
        
        if (player.getMainHandStack().getItem() == Items.WHEAT_SEEDS) {
            var result = net.minecraft.client.MinecraftClient.getInstance().interactionManager
                .interactBlock(player, Hand.MAIN_HAND, hitResult);
            if (result.isAccepted()) {
                player.swingHand(Hand.MAIN_HAND);
                plantCount++;
            }
        }
        
        currentIndex++;
    }
    
    public void setFarmRadius(int radius) {
// farmRadius now via settings
        if (isEnabled()) scanFarmArea();
    }
    
    public int getFarmRadius() { return getNumber("farmRadius"); }
    public int getHarvestCount() { return harvestCount; }
    public int getPlantCount() { return plantCount; }
    public String getPhaseName() { return currentPhase == 0 ? "Harvesting" : "Planting"; }
    public int getProgress() {
        int total = cropPositions.size() + farmlandPositions.size();
        return total == 0 ? 0 : (int) ((currentIndex / (double) total) * 100);
    }
}
