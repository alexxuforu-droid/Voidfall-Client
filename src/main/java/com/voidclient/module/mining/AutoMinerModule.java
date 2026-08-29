package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class AutoMinerModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();

    private int mineCooldown = 0;
    private int blocksMined = 0;

    private final Set<BlockPos> visited = ConcurrentHashMap.newKeySet();
    private final Queue<BlockPos> toMine = new ArrayDeque<>();

    private BlockPos targetPos;
    private boolean movingToTarget = false;

    public AutoMinerModule() {
        super("Auto Miner", "Automatically mine ores and valuable blocks", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle auto miner", false));
        addSetting(ModuleSetting.number("scanRadius", "Scan Radius", "Radius to scan for ores", 4, 32, 16));
        addSetting(ModuleSetting.number("maxBlocksPerTick", "Max Blocks Per Tick", "Maximum blocks to process per tick", 1, 5, 1));
        addSetting(ModuleSetting.toggle("requireTool", "Require Correct Tool", "Only mine if holding correct tool", true));
        addSetting(ModuleSetting.toggle("avoidLava", "Avoid Lava", "Don't mine blocks that expose lava", true));
        addSetting(ModuleSetting.dropdown("priority", "Priority", "Mining priority order",
            new String[]{"Value", "Distance", "Rarity"}, 0));
        addSetting(ModuleSetting.number("minValue", "Minimum Value", "Minimum block value to mine (1-100)", 1, 100, 10));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Miner enabled");
        blocksMined = 0;
        visited.clear();
        toMine.clear();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Miner disabled. Mined: " + blocksMined);
        controller.stop();
        pathFinder.stopPathing();
        visited.clear();
        toMine.clear();
        movingToTarget = false;
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (mineCooldown > 0) { mineCooldown--; return; }

        if (!toMine.isEmpty()) {
            processMiningQueue();
            return;
        }

        scanForTargets();
    }

    private void scanForTargets() {
        World world = player.getWorld();
        if (world == null) return;

        visited.clear();
        List<BlockPos> candidates = new ArrayList<>();

        int radius = getNumber("scanRadius");
        BlockPos playerPos = player.getBlockPos();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -8; y <= 8; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (visited.contains(pos)) continue;
                    visited.add(pos);

                    BlockState state = world.getBlockState(pos);
                    Block block = state.getBlock();
                    if (block == Blocks.AIR) continue;

                    int value = getBlockValue(block, state);
                    if (value >= getNumber("minValue")) {
                        if (getToggle("avoidLava") && wouldExposeLava(world, pos)) continue;
                        if (getToggle("requireTool") && !hasCorrectTool(state)) continue;
                        candidates.add(pos);
                    }
                }
            }
        }

        if (candidates.isEmpty()) return;

        String priority = getDropdown("priority");
        switch (priority) {
            case "Value" -> candidates.sort((a, b) -> Integer.compare(getBlockValue(world.getBlockState(b).getBlock(), world.getBlockState(b)), getBlockValue(world.getBlockState(a).getBlock(), world.getBlockState(a))));
            case "Distance" -> candidates.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(playerPos)));
            case "Rarity" -> candidates.sort((a, b) -> Integer.compare(getBlockRarity(world.getBlockState(b).getBlock()), getBlockRarity(world.getBlockState(a).getBlock())));
        }

        int maxAdd = getNumber("maxBlocksPerTick");
        for (int i = 0; i < Math.min(maxAdd, candidates.size()); i++) {
            toMine.add(candidates.get(i));
        }
    }

    private void processMiningQueue() {
        while (!toMine.isEmpty() && mineCooldown == 0) {
            BlockPos pos = toMine.poll();
            if (pos == null) continue;

            double distSq = player.squaredDistanceTo(Vec3d.ofCenter(pos));
            if (distSq > 36) {
                if (!movingToTarget || !targetPos.equals(pos)) {
                    targetPos = pos;
                    pathFinder.findPath(player.getBlockPos(), pos);
                    movingToTarget = true;
                }
                return;
            }

            movingToTarget = false;
            mineBlock(pos);
            blocksMined++;
            mineCooldown = 2;
        }
    }

    private void mineBlock(BlockPos pos) {
        World world = player.getWorld();
        if (world == null) return;

        BlockState state = world.getBlockState(pos);
        if (state.getBlock() == Blocks.AIR) return;

        controller.lookAtBlock(pos);
        controller.breakBlock(pos);

        if (getToggle("enabled")) {
            var mc = MinecraftClient.getInstance();
            if (mc.interactionManager != null) {
                mc.interactionManager.attackBlock(pos, Direction.DOWN);
                player.swingHand(Hand.MAIN_HAND);
            }
        }
    }

    private int getBlockValue(Block block, BlockState state) {
        String name = block.toString().toLowerCase();
        if (name.contains("diamond")) return 100;
        if (name.contains("emerald")) return 95;
        if (name.contains("ancient_debris")) return 90;
        if (name.contains("netherite")) return 85;
        if (name.contains("gold")) return 70;
        if (name.contains("iron")) return 50;
        if (name.contains("copper")) return 30;
        if (name.contains("redstone")) return 25;
        if (name.contains("lapis")) return 20;
        if (name.contains("coal")) return 10;
        if (name.contains("deepslate")) return 15;
        return 5;
    }

    private int getBlockRarity(Block block) {
        String name = block.toString().toLowerCase();
        if (name.contains("ancient_debris")) return 100;
        if (name.contains("emerald")) return 90;
        if (name.contains("diamond")) return 80;
        if (name.contains("netherite")) return 75;
        if (name.contains("gold")) return 40;
        if (name.contains("iron")) return 20;
        return 10;
    }

    private boolean hasCorrectTool(BlockState state) {
        ItemStack stack = player.getMainHandStack();
        return stack.isSuitableFor(state);
    }

    private boolean wouldExposeLava(World world, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockState neighbor = world.getBlockState(pos.offset(dir));
            if (neighbor.getBlock() == Blocks.LAVA) {
                return true;
            }
        }
        return false;
    }

    public int getBlocksMined() { return blocksMined; }
}