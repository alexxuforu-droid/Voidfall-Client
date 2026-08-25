package com.voidclient.safety;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Fall damage calculator & void detector (Phase 1.5).
 * Computes exact expected damage before jumping so modules can avoid lethal drops.
 */
public final class FallCalculator {

    private static final int MAX_SCAN_DEPTH = 64;

    private FallCalculator() {}

    /**
     * Find the landing Y level below startPos.
     * Returns null if no landing spot found within MAX_SCAN_DEPTH (void!).
     */
    public static Integer findLandingY(World world, BlockPos startPos) {
        if (world == null) return null;

        BlockPos.Mutable mutable = new BlockPos.Mutable(
            startPos.getX(), startPos.getY(), startPos.getZ());

        for (int i = 0; i < MAX_SCAN_DEPTH; i++) {
            mutable.move(net.minecraft.util.math.Direction.DOWN);

            if (mutable.getY() < world.getBottomY()) {
                return null; // fell out of the world = void
            }

            BlockState state = world.getBlockState(mutable);

            // Water, cobweb, hay bales, powder snow break falls safely
            if (state.isOf(Blocks.WATER) || state.isOf(Blocks.COBWEB)
                || state.isOf(Blocks.HAY_BLOCK) || state.isOf(Blocks.POWDER_SNOW)) {
                return mutable.getY();
            }

            // Slime bounce
            if (state.isOf(Blocks.SLIME_BLOCK)) {
                return mutable.getY();
            }

            if (state.isSolidBlock(world, mutable)) {
                return mutable.up().getY(); // land on top of solid block
            }
        }

        return null;
    }

    /**
     * Calculate exact fall damage (in half-hearts/HP) from falling from startPos
     * to whatever is below. Accounts for armor + Feather Falling. Returns MAX_VALUE if void.
     */
    public static int calculateFallDamage(World world, BlockPos startPos) {
        Integer landingY = findLandingY(world, startPos);
        if (landingY == null) return Integer.MAX_VALUE;
        int fallDistance = startPos.getY() - landingY;
        if (fallDistance <= 3) return 0;
        BlockState landing = getLandingBlock(world, startPos);
        if (landing != null && (landing.isOf(Blocks.WATER) || landing.isOf(Blocks.COBWEB))) return 0;
        if (landing != null && landing.isOf(Blocks.HAY_BLOCK)) return Math.max(0, (int) ((fallDistance - 3) * 0.2f));
        int raw = fallDistance - 3;
        // Armor + Feather Falling reduction
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.player != null) {
                // Armor: each point 4% up to 80% (vanilla DamageUtil)
                int armor = mc.player.getArmor();
                float armorReduction = Math.min(20, armor) * 0.04f;
                raw = (int) (raw * (1 - armorReduction));
                // Feather Falling: level*12% per level, max 48% at IV, plus Protection
                int feather = 0;
                for (var stack : mc.player.getArmorItems()) {
                    try {
                        var reg = mc.world.getRegistryManager().get(net.minecraft.registry.RegistryKeys.ENCHANTMENT);
                        var entry = reg.getEntry(net.minecraft.enchantment.Enchantments.FEATHER_FALLING).orElse(null);
                        if (entry != null) feather = Math.max(feather, net.minecraft.enchantment.EnchantmentHelper.getLevel(entry, stack));
                    } catch (Exception ignored) {}
                }
                if (feather > 0) {
                    float ffReduction = feather * 0.12f; // 12% per level
                    raw = (int) (raw * (1 - Math.min(0.48f, ffReduction)));
                }
                // Status effects: Slow Falling, Jump Boost reduce
                if (mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOW_FALLING)) raw = 0;
                if (mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.JUMP_BOOST)) raw = Math.max(0, raw - 1);
                // Powder snow, slime already handled via landing
            }
        } catch (Exception e) { /* fallback to raw */ }
        return Math.max(0, raw);
    }

    private static BlockState getLandingBlock(World world, BlockPos startPos) {
        Integer landingY = findLandingY(world, startPos);
        if (landingY == null) return null;
        return world.getBlockState(new BlockPos(startPos.getX(), landingY, startPos.getZ()));
    }

    /**
     * Check whether it's currently safe to walk/jump off this position,
     * given the player's current health.
     */
    public static boolean isFallSafe(BlockPos pos) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return false;
        World world = client.world;
        if (world == null || client.player == null) return false;

        int damage = calculateFallDamage(world, pos);
        if (damage == Integer.MAX_VALUE) return false; // void

        float health = client.player.getHealth();
        // Keep a small buffer: never allow damage that could kill us
        return damage < health - 2;
    }

    /**
     * Void detector (Phase 1.5): true if dropping from this position
     * leads into the void with no landing spot.
     */
    public static boolean leadsToVoid(BlockPos pos) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return false;
        World world = client.world;
        if (world == null) return false;

        return findLandingY(world, pos) == null;
    }
}
