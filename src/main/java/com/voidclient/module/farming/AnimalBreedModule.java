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
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.passive.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.Identifier;
import net.minecraft.registry.Registries;
import net.minecraft.world.World;

import java.util.*;

public class AnimalBreedModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int breedCooldown = 0;
    private int animalsBred = 0;

    private BlockPos farmCenter;
    private int farmRadius;
    private List<Entity> breedableAnimals;
    private int currentAnimalIndex;
    private BlockPos targetPos;
    private boolean movingToTarget = false;
    private boolean waitingForBreed = false;
    private int breedWaitTicks = 0;

    public AnimalBreedModule() {
        super("Animal Breed v2", "Automatically breed nearby animals", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle animal breed", false));
        addSetting(ModuleSetting.number("farmRadius", "Farm Radius", "Radius to scan for animals", 8, 64, 24));
        addSetting(ModuleSetting.dropdown("animalType", "Animal Type", "Type of animal to breed",
            new String[]{"All", "Cow", "Sheep", "Pig", "Chicken", "Horse", "Wolf", "Cat", "Axolotl", "Frog"}, 0));
        addSetting(ModuleSetting.toggle("autoFeed", "Auto Feed", "Automatically feed animals", true));
        addSetting(ModuleSetting.number("breedCooldown", "Breed Cooldown", "Ticks between breed attempts", 100, 1000, 300));
        addSetting(ModuleSetting.toggle("requireLoveMode", "Require Love Mode", "Only breed animals in love mode", false));
        addSetting(ModuleSetting.toggle("collectProducts", "Collect Products", "Collect drops after breeding", true));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Animal Breed v2 enabled");
        animalsBred = 0;
        breedableAnimals = new ArrayList<>();
        currentAnimalIndex = 0;
        waitingForBreed = false;
        breedWaitTicks = 0;

        if (player != null) {
            farmCenter = player.getBlockPos();
        }
        farmRadius = getNumber("farmRadius");
        scanForAnimals();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Animal Breed v2 disabled. Bred: " + animalsBred);
        controller.stop();
        pathFinder.stopPathing();
        breedableAnimals.clear();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (breedCooldown > 0) { breedCooldown--; return; }
        if (farmCenter == null) return;

        if (waitingForBreed) {
            breedWaitTicks++;
            if (breedWaitTicks > 40) {
                waitingForBreed = false;
                breedWaitTicks = 0;
                breedCooldown = getNumber("breedCooldown");
            }
            return;
        }

        if (currentAnimalIndex >= breedableAnimals.size()) {
            // Cycle complete
            currentAnimalIndex = 0;
            scanForAnimals();
            breedCooldown = getNumber("breedCooldown");
            return;
        }

        Entity animal = breedableAnimals.get(currentAnimalIndex);
        if (animal == null || !animal.isAlive()) {
            currentAnimalIndex++;
            return;
        }

        processAnimal(animal);
    }

    private void scanForAnimals() {
        World world = player.getWorld();
        if (world == null) return;

        breedableAnimals.clear();
        int radius = getNumber("farmRadius");
        BlockPos center = farmCenter;

        Box box = new Box(
            center.getX() - radius, center.getY() - radius, center.getZ() - radius,
            center.getX() + radius, center.getY() + radius, center.getZ() + radius
        );

        String type = getDropdown("animalType");
        List<EntityType<?>> targetTypes = getTargetEntityTypes(type);

        for (Entity entity : world.getOtherEntities(player, box, e -> e.isAlive())) {
            if (targetTypes.contains(entity.getType()) && isBreedable(entity)) {
                if (!getToggle("requireLoveMode") || (entity instanceof AnimalEntity ae && ae.isInLove())) {
                    breedableAnimals.add(entity);
                }
            }
        }

        breedableAnimals.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(player)));
        currentAnimalIndex = 0;
        VoidClientMod.LOGGER.info("Found " + breedableAnimals.size() + " breedable animals");
    }

    private List<EntityType<?>> getTargetEntityTypes(String type) {
        List<EntityType<?>> types = new ArrayList<>();
        if (type.equals("All")) {
            types.add(EntityType.COW);
            types.add(EntityType.SHEEP);
            types.add(EntityType.PIG);
            types.add(EntityType.CHICKEN);
            types.add(EntityType.HORSE);
            types.add(EntityType.WOLF);
            types.add(EntityType.CAT);
            types.add(EntityType.AXOLOTL);
            types.add(EntityType.FROG);
        } else {
            try {
                Identifier id = Identifier.tryParse("minecraft:" + type.toLowerCase());
                if (id != null) {
                    EntityType<?> entityType = Registries.ENTITY_TYPE.get(id);
                    if (entityType != null) {
                        types.add(entityType);
                    } else {
                        types.add(EntityType.COW);
                    }
                } else {
                    types.add(EntityType.COW);
                }
            } catch (Exception e) {
                types.add(EntityType.COW);
            }
        }
        return types;
    }

    private boolean isBreedable(Entity entity) {
        return entity instanceof AnimalEntity animal && animal.getBreedingAge() == 0;
    }

    private void processAnimal(Entity animal) {
        double distSq = player.squaredDistanceTo(animal);
        if (distSq > 9) {
            if (!movingToTarget || !targetPos.equals(animal.getBlockPos())) {
                targetPos = animal.getBlockPos();
                pathFinder.findPath(player.getBlockPos(), animal.getBlockPos());
                movingToTarget = true;
            }
            return;
        }

        movingToTarget = false;

        if (!getToggle("autoFeed")) {
            currentAnimalIndex++;
            return;
        }

        // Feed the animal
        ItemStack food = getFoodForAnimal(animal);
        if (food == null) {
            currentAnimalIndex++;
            return;
        }

        if (!inventory.hasItem(food.getItem())) {
            currentAnimalIndex++;
            return;
        }

        inventory.swapToItem(food.getItem());
        controller.lookAtBlock(animal.getBlockPos());
        controller.interactEntity(animal);

        var client = MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.interactEntity(player, animal, Hand.MAIN_HAND);
            player.swingHand(Hand.MAIN_HAND);
        }

        animalsBred++;
        waitingForBreed = true;
        breedWaitTicks = 0;
        breedCooldown = getNumber("breedCooldown");
        currentAnimalIndex++;
    }

    private ItemStack getFoodForAnimal(Entity animal) {
        EntityType<?> type = animal.getType();
        if (type == EntityType.COW || type == EntityType.MOOSHROOM) return new ItemStack(Items.WHEAT);
        if (type == EntityType.SHEEP) return new ItemStack(Items.WHEAT);
        if (type == EntityType.PIG) return new ItemStack(Items.CARROT);
        if (type == EntityType.CHICKEN) return new ItemStack(Items.WHEAT_SEEDS);
        if (type == EntityType.HORSE || type == EntityType.DONKEY || type == EntityType.MULE) return new ItemStack(Items.GOLDEN_APPLE);
        if (type == EntityType.WOLF) return new ItemStack(Items.BONE);
        if (type == EntityType.CAT || type == EntityType.OCELOT) return new ItemStack(Items.COD);
        if (type == EntityType.AXOLOTL) return new ItemStack(Items.TROPICAL_FISH);
        if (type == EntityType.FROG) return new ItemStack(Items.SLIME_BALL);
        return new ItemStack(Items.WHEAT);
    }

    public int getAnimalsBred() { return animalsBred; }
    public int getAnimalCount() { return breedableAnimals.size(); }
}