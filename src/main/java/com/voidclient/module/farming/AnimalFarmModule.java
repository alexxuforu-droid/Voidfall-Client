package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PathFinder;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.passive.*;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

import java.util.List;

/**
 * Animal Farming - Finds nearby animals, feeds them to breed.
 */
public class AnimalFarmModule extends Module {

    private InventoryManager inventory;
    private PathFinder pathFinder;
    private int breedCooldown = 0;
    private int animalsBred = 0;

    public AnimalFarmModule() {
        super("Animal Farming", "Auto-breed animals, collect resources", ModuleCategory.FARMING);
        inventory = InventoryManager.getInstance();
        pathFinder = PathFinder.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to search for animals", 4, 64, 16));
        addSetting(ModuleSetting.number("cooldown", "Breed Cooldown (ticks)", "Delay between breeding attempts", 10, 100, 30));
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Animal Farming enabled");
        breedCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Animal Farming disabled. Bred: " + animalsBred);
    }

    @Override
    public void onTick() {
        if (player == null || player.getWorld() == null) return;

        if (breedCooldown > 0) { breedCooldown--; return; }

        List<AnimalEntity> animals = player.getWorld().getEntitiesByClass(
            AnimalEntity.class,
            player.getBoundingBox().expand(getNumber("searchRadius")),
            AnimalEntity::isAlive
        );

        if (animals.isEmpty()) return;

        for (int i = 0; i < animals.size(); i++) {
            AnimalEntity animal1 = animals.get(i);
            if (animal1.isBaby() || animal1.isInLove()) continue;

            for (int j = i + 1; j < animals.size(); j++) {
                AnimalEntity animal2 = animals.get(j);
                if (animal2.isBaby() || animal2.isInLove()) continue;
                if (animal1.getType() != animal2.getType()) continue;

                double dist = animal1.squaredDistanceTo(animal2);
                if (dist > 9) continue;

                net.minecraft.item.Item food = findBreedFood(animal1);
                if (food == null) continue;

                double dist1 = player.squaredDistanceTo(animal1);
                if (dist1 > 4) {
                    pathFinder.findPath(player.getBlockPos(), animal1.getBlockPos());
                    return;
                }

                inventory.swapToItem(food);
                player.setYaw((float) Math.toDegrees(Math.atan2(
                    -(animal1.getX() - player.getX()),
                    animal1.getZ() - player.getZ()
                )));

                // Use interactionManager to interact
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.interactionManager != null) {
                    client.interactionManager.interactEntity(player, animal1, Hand.MAIN_HAND);
                }

                double dist2 = player.squaredDistanceTo(animal2);
                if (dist2 < 6 && client.interactionManager != null) {
                    client.interactionManager.interactEntity(player, animal2, Hand.MAIN_HAND);
                }

                animalsBred++;
                breedCooldown = 30;
                VoidClientMod.LOGGER.info("Bred animals");
                return;
            }
        }
    }

    private net.minecraft.item.Item findBreedFood(AnimalEntity animal) {
        if (animal instanceof CowEntity || animal instanceof SheepEntity || animal instanceof MooshroomEntity) {
            if (inventory.hasItem(Items.WHEAT)) return Items.WHEAT;
        } else if (animal instanceof PigEntity) {
            if (inventory.hasItem(Items.CARROT)) return Items.CARROT;
            if (inventory.hasItem(Items.POTATO)) return Items.POTATO;
            if (inventory.hasItem(Items.BEETROOT)) return Items.BEETROOT;
        } else if (animal instanceof ChickenEntity) {
            if (inventory.hasItem(Items.WHEAT_SEEDS)) return Items.WHEAT_SEEDS;
            if (inventory.hasItem(Items.MELON_SEEDS)) return Items.MELON_SEEDS;
        } else if (animal instanceof RabbitEntity) {
            if (inventory.hasItem(Items.CARROT)) return Items.CARROT;
        } else if (animal instanceof FoxEntity) {
            if (inventory.hasItem(Items.SWEET_BERRIES)) return Items.SWEET_BERRIES;
        }
        return null;
    }

    public int getAnimalsBred() { return animalsBred; }
}
