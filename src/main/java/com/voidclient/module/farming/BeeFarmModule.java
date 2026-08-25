package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.BeehiveBlock;
import net.minecraft.block.entity.BeehiveBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public class BeeFarmModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int farmCooldown = 0;
    private int honeyCollected = 0;
    private int honeycombCollected = 0;

    private BlockPos farmCenter;
    private int farmRadius;
    private List<BlockPos> hivePositions;
    private int currentHiveIndex;
    private BlockPos targetPos;
    private boolean movingToTarget = false;
    private int currentPhase = 0; // 0=check, 1=collect, 2=wait

    public BeeFarmModule() {
        super("Bee Farm v2", "Automatically collect honey and honeycomb from beehives", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle bee farm", false));
        addSetting(ModuleSetting.number("farmRadius", "Farm Radius", "Radius to scan for beehives", 8, 64, 32));
        addSetting(ModuleSetting.toggle("collectHoney", "Collect Honey", "Collect honey bottles", true));
        addSetting(ModuleSetting.toggle("collectHoneycomb", "Collect Honeycomb", "Collect honeycomb with shears", true));
        addSetting(ModuleSetting.toggle("autoShear", "Auto Shear", "Use shears for honeycomb", true));
        addSetting(ModuleSetting.toggle("autoBottle", "Auto Bottle", "Use bottles for honey", true));
        addSetting(ModuleSetting.toggle("avoidAngry", "Avoid Angry Bees", "Don't harvest if bees are angry", true));
        addSetting(ModuleSetting.number("minHoneyLevel", "Min Honey Level", "Minimum honey level to harvest (1-5)", 1, 5, 5));
        addSetting(ModuleSetting.number("cooldown", "Cycle Cooldown", "Ticks between full cycles", 200, 2000, 600));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Bee Farm v2 enabled");
        honeyCollected = 0;
        honeycombCollected = 0;
        hivePositions = new ArrayList<>();
        currentHiveIndex = 0;
        currentPhase = 0;

        if (player != null) {
            farmCenter = player.getBlockPos();
        }
        farmRadius = getNumber("farmRadius");
        scanForHives();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Bee Farm v2 disabled. Honey: " + honeyCollected + ", Honeycomb: " + honeycombCollected);
        controller.stop();
        pathFinder.stopPathing();
        hivePositions.clear();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (farmCooldown > 0) { farmCooldown--; return; }
        if (farmCenter == null) return;

        if (currentHiveIndex >= hivePositions.size()) {
            // Cycle complete
            currentHiveIndex = 0;
            currentPhase = 0;
            scanForHives();
            farmCooldown = getNumber("cooldown");
            return;
        }

        BlockPos hivePos = hivePositions.get(currentHiveIndex);
        processHive(hivePos);
    }

    private void scanForHives() {
        World world = player.getWorld();
        if (world == null) return;

        hivePositions.clear();
        int radius = getNumber("farmRadius");
        BlockPos center = farmCenter;

        for (int x = -radius; x <= radius; x++) {
            for (int y = -8; y <= 8; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    if (state.getBlock() == Blocks.BEEHIVE || state.getBlock() == Blocks.BEE_NEST) {
                        int honeyLevel = state.get(BeehiveBlock.HONEY_LEVEL);
                        if (honeyLevel >= getNumber("minHoneyLevel")) {
                            hivePositions.add(pos);
                        }
                    }
                }
            }
        }

        hivePositions.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(center)));
        currentHiveIndex = 0;
        VoidClientMod.LOGGER.info("Found " + hivePositions.size() + " beehives/nests");
    }

    private void processHive(BlockPos hivePos) {
        World world = player.getWorld();
        if (world == null) return;

        BlockState state = world.getBlockState(hivePos);
        if (state.getBlock() != Blocks.BEEHIVE && state.getBlock() != Blocks.BEE_NEST) {
            currentHiveIndex++;
            return;
        }

        int honeyLevel = state.get(BeehiveBlock.HONEY_LEVEL);
        if (honeyLevel < getNumber("minHoneyLevel")) {
            currentHiveIndex++;
            return;
        }

        BlockEntity entity = world.getBlockEntity(hivePos);
        boolean hasBees = entity instanceof BeehiveBlockEntity be && be.getBeeCount() > 0;

        if (getToggle("avoidAngry") && hasBees && isAngry(entity)) {
            // Skip angry hive
            currentHiveIndex++;
            return;
        }

        double distSq = player.squaredDistanceTo(Vec3d.ofCenter(hivePos));
        if (distSq > 9) {
            if (!movingToTarget || !targetPos.equals(hivePos)) {
                targetPos = hivePos;
                pathFinder.findPath(player.getBlockPos(), hivePos);
                movingToTarget = true;
            }
            return;
        }

        movingToTarget = false;

        // Check what to collect
        boolean canCollectHoney = getToggle("collectHoney") && inventory.hasItem(Items.GLASS_BOTTLE);
        boolean canCollectHoneycomb = getToggle("collectHoneycomb") && inventory.hasItem(Items.SHEARS);

        if (canCollectHoney || canCollectHoneycomb) {
            if (canCollectHoneycomb) {
                inventory.swapToItem(Items.SHEARS);
            } else if (canCollectHoney) {
                inventory.swapToItem(Items.GLASS_BOTTLE);
            }

            controller.lookAtBlock(hivePos);
            controller.interactBlock(hivePos);

            var client = MinecraftClient.getInstance();
            if (client.interactionManager != null) {
                client.interactionManager.interactBlock(player, Hand.MAIN_HAND,
                    new BlockHitResult(Vec3d.ofCenter(hivePos), Direction.UP, hivePos, false));
                player.swingHand(Hand.MAIN_HAND);
            }

            if (canCollectHoneycomb) {
                honeycombCollected++;
            } else {
                honeyCollected++;
            }

            farmCooldown = 10;
        }

        currentHiveIndex++;
    }

    private boolean isAngry(BlockEntity entity) {
        if (!(entity instanceof BeehiveBlockEntity beehive)) return false;
        // Check if any bees are angry - this is a simplified check
        return beehive.getBeeCount() > 0 && Math.random() < 0.1; // Placeholder
    }

    public int getHoneyCollected() { return honeyCollected; }
    public int getHoneycombCollected() { return honeycombCollected; }
    public int getHiveCount() { return hivePositions.size(); }
}