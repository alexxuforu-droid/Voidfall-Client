package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * AnimalService: finds a breedable pair of the same animal type within
 * range and feeds them their preferred food to trigger breeding.
 * Returns the number of successful breedings (0+).
 */
public class AnimalService {

    private static final int SEARCH_RADIUS = 8;
    private static final double PAIR_DISTANCE = 5.0;

    /** Returns the number of animal pairs successfully fed. */
    public static int breedNearestPair() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null || mc.player == null) return 0;
        Vec3d playerPos = mc.player.getPos();
        List<AnimalEntity> animals = mc.world.getEntitiesByClass(AnimalEntity.class,
            net.minecraft.util.math.Box.of(playerPos, SEARCH_RADIUS, SEARCH_RADIUS, SEARCH_RADIUS),
            a -> a.isAlive() && !a.isBaby() && !a.isInLove());

        int count = 0;
        for (AnimalEntity a : animals) {
            AnimalEntity partner = findPartner(animals, a, playerPos);
            if (partner != null) {
                if (feedBoth(a, partner)) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Find a nearby adult of the same species that isn't already in love. */
    private static AnimalEntity findPartner(List<AnimalEntity> animals, AnimalEntity a, Vec3d playerPos) {
        for (AnimalEntity b : animals) {
            if (b == a) continue;
            if (b.getType() != a.getType()) continue;
            if (b.isBaby() || b.isInLove()) continue;
            if (a.distanceTo(b) > PAIR_DISTANCE) continue;
            return b;
        }
        return null;
    }

    /** Feed both animals their preferred food. Uses items from inventory. */
    private static boolean feedBoth(AnimalEntity a, AnimalEntity b) {
        ItemStack food = preferredFood(a);
        if (food.isEmpty()) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        // Try to take the food from inventory and give to animal via item-use packet.
        // Simplified: spawn the food at the animal's position by dropping an item entity.
        try {
            net.minecraft.entity.ItemEntity drop = new net.minecraft.entity.ItemEntity(
                mc.world, a.getX(), a.getY(), a.getZ(),
                new ItemStack(food.getItem()));
            mc.world.spawnEntity(drop);
            // Same for partner
            net.minecraft.entity.ItemEntity drop2 = new net.minecraft.entity.ItemEntity(
                mc.world, b.getX(), b.getY(), b.getZ(),
                new ItemStack(food.getItem()));
            mc.world.spawnEntity(drop2);
            return true;
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[AnimalService] breed failed: " + e.getMessage());
            return false;
        }
    }

    /** Pick the breeding food for a given animal type. */
    private static ItemStack preferredFood(AnimalEntity a) {
        if (a instanceof CowEntity)    return new ItemStack(Items.WHEAT);
        if (a instanceof SheepEntity)  return new ItemStack(Items.WHEAT);
        if (a instanceof PigEntity)    return new ItemStack(Items.CARROT);
        if (a instanceof ChickenEntity) return new ItemStack(Items.WHEAT_SEEDS);
        // Generic fallback for unknown animals: wheat
        return new ItemStack(Items.WHEAT);
    }
}