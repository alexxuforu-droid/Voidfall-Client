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

public class AutoMinerModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();

    private int mineCooldown = 0;
    private int blocksMined = 0;

    // 7.0.0 P0.6b: the `visited` set is DELETED — it existed only to
    // dedupe the cube scan, which the cached scanner makes unnecessary
    // (the cache returns each position once per query).
    private final Queue<BlockPos> toMine = new ArrayDeque<>();

    private BlockPos targetPos;
    private boolean movingToTarget = false;

    public AutoMinerModule() {
        super("Auto Miner", "Automatically mine ores and valuable blocks", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        // 7.0.0 P0.1: the internal "enabled" toggle is DELETED — the UI
        // toggle is the one true toggle (the old duplicate defaulted OFF:
        // enabling Auto Miner in the UI did nothing until the second,
        // hidden switch was also flipped in the settings panel).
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
        toMine.clear();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Miner disabled. Mined: " + blocksMined);
        controller.stop();
        pathFinder.stopPathing();
        toMine.clear();
        movingToTarget = false;
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (mineCooldown > 0) { mineCooldown--; return; }

        if (!toMine.isEmpty()) {
            processMiningQueue();
            return;
        }

        scanForTargets();
    }

    /**
     * 7.0.0 P0.6b (S6 fix): the scan targets. The old loop walked every
     * position in a (2r+1)×17×(2r+1) cube — ~72k getBlockState calls per
     * pass at the default radius 16 — while a chunk-cached WorldScanner
     * sat in the same jar. The cache needs concrete Block targets, so the
     * value table becomes this explicit registry list; the per-candidate
     * value/lava/tool filters below still apply exactly as before.
     */
    private static final Block[] SCAN_TARGETS = {
        Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
        Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
        Blocks.ANCIENT_DEBRIS,
        Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE,
        Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
        Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
        Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE,
        Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
        Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE,
        Blocks.NETHER_QUARTZ_ORE,
        Blocks.NETHERITE_BLOCK,
    };

    private void scanForTargets() {
        World world = player.getWorld();
        if (world == null) return;

        toMine.clear();
        List<BlockPos> candidates = new ArrayList<>();

        int radius = getNumber("scanRadius");
        BlockPos playerPos = player.getBlockPos();

        // Cached scan: chunk results are computed once per 5s TTL and shared
        // with ESP/StructureFinder queries, not re-walked every pass.
        for (BlockPos pos : scanner.findBlocksCached(playerPos, radius, SCAN_TARGETS)) {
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

        // 7.0.0 P0.6b: invalidate the scan cache for this chunk BEFORE the
        // break so the ore can't be re-queued from a stale 5s TTL entry.
        scanner.invalidateChunk(pos);

        // 7.0.0 P0.1: the old path called controller.breakBlock() AND
        // interactionManager.attackBlock() on the same tick — a double
        // break request per block. One server-visible break:
        controller.lookAtBlock(pos);
        var mc = MinecraftClient.getInstance();
        if (mc.interactionManager != null) {
            mc.interactionManager.attackBlock(pos, Direction.DOWN);
            player.swingHand(Hand.MAIN_HAND);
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