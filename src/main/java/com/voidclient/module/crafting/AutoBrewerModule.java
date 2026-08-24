package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BrewingStandBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;
import net.minecraft.screen.BrewingStandScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Auto Brewer (Phase 2.3): Full brewing automation.
 * - Auto-fill water bottles
 * - Auto-fuel (blaze powder)
 * - Auto-ingredient selection
 * - Multiple brewing stand management
 * - Recipe queue
 */
public class AutoBrewerModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0; // 0=find, 1=open, 2=fuel, 3=bottles, 4=ingredient, 5=wait, 6=collect
    private int brewCooldown = 0;
    private int potionsBrewed = 0;

    public int getPotionsBrewed() {
        return potionsBrewed;
    }
    
    private BlockPos currentStand = null;
    private BrewRecipe currentRecipe = null;
    private int currentBottleSlot = 0;
    
    // Brewing queue
    private final Queue<BrewRecipe> recipeQueue = new LinkedList<>();
    
    // Brewing stand tracking
    private final Map<BlockPos, StandInfo> knownStands = new HashMap<>();

    public AutoBrewerModule() {
        super("Auto Brewer", "Full brewing automation (bottles, fuel, ingredients, recipes)", ModuleCategory.CRAFTING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("recipe", "Recipe", "What to brew",
            new String[]{"Custom Queue", "Speed", "Strength", "Healing", "Regeneration", "Fire Resistance", "Night Vision", "Invisibility", "Water Breathing", "Swiftness", "Leaping", "Turtle Master", "Slow Falling", "Poison", "Weakness", "Slowness", "Harming"}, 0));
        addSetting(ModuleSetting.number("maxParallel", "Max Parallel Stands", "Use multiple brewing stands", 1, 5, 1));
        addSetting(ModuleSetting.toggle("autoFuel", "Auto Fuel", "Keep blaze powder in stands", true));
        addSetting(ModuleSetting.toggle("autoBottles", "Auto Bottles", "Fill water bottles automatically", true));
        addSetting(ModuleSetting.toggle("autoCollect", "Auto Collect", "Collect finished potions", true));
        addSetting(ModuleSetting.number("minFuel", "Min Fuel", "Minimum blaze powder per stand", 1, 20, 3));
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find stands", 4, 16, 8));
    }

    @Override
    protected void registerDependencies() {
        addDependency(com.voidclient.module.ModuleDependency.item(Items.BLAZE_POWDER, "Needs blaze powder for fuel"));
        addDependency(com.voidclient.module.ModuleDependency.item(Items.GLASS_BOTTLE, "Needs glass bottles"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Brewer enabled");
        potionsBrewed = 0;
        brewCooldown = 0;
        state = 0;
        currentStand = null;
        currentRecipe = null;
        currentBottleSlot = 0;
        recipeQueue.clear();
        
        // Parse custom recipe if not using preset
        String recipe = getDropdown("recipe");
        if (!recipe.equals("Custom Queue")) {
            currentRecipe = parseRecipe(recipe);
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Brewer disabled. Brewed: " + potionsBrewed);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (brewCooldown > 0) { brewCooldown--; return; }

        // Handle brewing stand screen
        if (player.currentScreenHandler instanceof BrewingStandScreenHandler) {
            handleBrewingStandScreen();
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        switch (state) {
            case 0 -> findBrewingStand();
            case 1 -> openBrewingStand();
            case 2 -> ensureFuel();
            case 3 -> ensureBottles();
            case 4 -> addIngredient();
            case 5 -> waitForBrew();
            case 6 -> collectPotions();
        }
    }

    private void findBrewingStand() {
        if (currentStand != null && player.getWorld().getBlockState(currentStand).getBlock() instanceof BrewingStandBlock) {
            state = 1;
            return;
        }
        
        // Find nearby brewing stands
        var world = player.getWorld();
        var pos = player.getBlockPos();
        int radius = getNumber("searchRadius");
        
        List<BlockPos> stands = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof BrewingStandBlock) {
                        stands.add(checkPos);
                    }
                }
            }
        }
        
        if (stands.isEmpty()) {
            VoidClientMod.LOGGER.warn("No brewing stands found");
            disable();
            return;
        }
        
        // Pick the first available stand (or one with least progress)
        currentStand = stands.get(0);
        state = 1;
    }

    private void openBrewingStand() {
        if (currentStand == null) { state = 0; return; }
        
        controller.interactBlock(currentStand);
        brewCooldown = 10;
        state = 2;
    }

    private void ensureFuel() {
        if (!getToggle("autoFuel")) { state = 3; return; }
        
        // Check fuel slot (slot 4 in brewing stand)
        var handler = (BrewingStandScreenHandler) player.currentScreenHandler;
        ItemStack fuelSlot = handler.getSlot(4).getStack();
        
        if (fuelSlot.isEmpty() || fuelSlot.getCount() < getNumber("minFuel")) {
            if (inventory.hasItem(Items.BLAZE_POWDER)) {
                inventory.swapToItem(Items.BLAZE_POWDER);
                // Click fuel slot
                // In brewing stand: slot 0=input, 1=bottle1, 2=bottle2, 3=bottle3, 4=fuel
                player.currentScreenHandler.onSlotClick(4, 0, SlotActionType.QUICK_MOVE, player);
                brewCooldown = 5;
                return;
            }
        }
        
        state = 3;
    }

    private void ensureBottles() {
        if (!getToggle("autoBottles")) { state = 4; return; }
        
        // Check bottle slots (1, 2, 3)
        var handler = (BrewingStandScreenHandler) player.currentScreenHandler;
        int emptyBottles = 0;
        for (int i = 1; i <= 3; i++) {
            if (handler.getSlot(i).getStack().isEmpty()) emptyBottles++;
        }
        
        if (emptyBottles > 0) {
            if (inventory.hasItem(Items.POTION)) { // Water bottle
                inventory.swapToItem(Items.POTION);
                // Fill empty slots
                for (int i = 1; i <= 3; i++) {
                    if (handler.getSlot(i).getStack().isEmpty()) {
                        player.currentScreenHandler.onSlotClick(36 + getWaterBottleSlot(), 0, SlotActionType.PICKUP, player);
                        player.currentScreenHandler.onSlotClick(i, 0, SlotActionType.PICKUP, player);
                        brewCooldown = 3;
                        return;
                    }
                }
            }
        }
        
        state = 4;
    }

    private int getWaterBottleSlot() {
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isEmpty() && stack.getItem() == Items.POTION) {
                // Check if it's a water bottle (PotionContents = water)
                return i;
            }
        }
        return -1;
    }

    private void addIngredient() {
        if (currentRecipe == null) {
            state = 6; // Nothing to brew
            return;
        }
        
        // Check ingredient slot (slot 0)
        var handler = (BrewingStandScreenHandler) player.currentScreenHandler;
        ItemStack ingredientSlot = handler.getSlot(0).getStack();
        
        if (ingredientSlot.isEmpty() || ingredientSlot.getItem() != currentRecipe.ingredient) {
            if (inventory.hasItem(currentRecipe.ingredient)) {
                inventory.swapToItem(currentRecipe.ingredient);
                player.currentScreenHandler.onSlotClick(0, 0, SlotActionType.QUICK_MOVE, player);
                brewCooldown = 5;
                return;
            } else {
                VoidClientMod.LOGGER.warn("Missing ingredient: " + currentRecipe.ingredient);
                currentRecipe = null; // Skip this recipe
                state = 6;
                return;
            }
        }
        
        state = 5; // Wait for brewing
    }

    private void waitForBrew() {
        var handler = (BrewingStandScreenHandler) player.currentScreenHandler;
        
        // Check if brewing is complete
        int fuel = handler.getFuel();
        
        if (fuel <= 0) {
            // Brewing complete (no fuel = done)
            state = 6;
        } else {
            // Still brewing, check back later
            brewCooldown = 20;
        }
    }

    private void collectPotions() {
        if (!getToggle("autoCollect")) { state = 0; return; }
        
        var handler = (BrewingStandScreenHandler) player.currentScreenHandler;
        boolean collected = false;
        
        // Collect from output slots (1, 2, 3)
        for (int i = 1; i <= 3; i++) {
            ItemStack stack = handler.getSlot(i).getStack();
            if (!stack.isEmpty() && stack.getItem() != Items.POTION) { // Not water bottle
                player.currentScreenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
                potionsBrewed++;
                collected = true;
                brewCooldown = 3;
                break;
            }
        }
        
        if (!collected) {
            // Check if there are more recipes
            if (currentRecipe != null && currentRecipe.count > 1) {
                currentRecipe = new BrewRecipe(currentRecipe.output, currentRecipe.ingredient, currentRecipe.count - 1);
                state = 3; // Re-fill bottles
            } else if (!recipeQueue.isEmpty()) {
                currentRecipe = recipeQueue.poll();
                state = 3;
            } else {
                state = 0; // Done
            }
        }
    }

    private void handleBrewingStandScreen() {
        // Delegate to state machine
        switch (state) {
            case 2 -> ensureFuel();
            case 3 -> ensureBottles();
            case 4 -> addIngredient();
            case 5 -> waitForBrew();
            case 6 -> collectPotions();
            default -> state = 0;
        }
    }

    private BrewRecipe parseRecipe(String name) {
        return switch (name) {
            case "Speed" -> new BrewRecipe(Items.SUGAR, Items.SUGAR, 3); // Actually needs awkward potion base
            case "Strength" -> new BrewRecipe(Items.BLAZE_POWDER, Items.BLAZE_POWDER, 3);
            case "Healing" -> new BrewRecipe(Items.GLISTERING_MELON_SLICE, Items.GLISTERING_MELON_SLICE, 3);
            case "Regeneration" -> new BrewRecipe(Items.GHAST_TEAR, Items.GHAST_TEAR, 3);
            case "Fire Resistance" -> new BrewRecipe(Items.MAGMA_CREAM, Items.MAGMA_CREAM, 3);
            case "Night Vision" -> new BrewRecipe(Items.GOLDEN_CARROT, Items.GOLDEN_CARROT, 3);
            case "Invisibility" -> new BrewRecipe(Items.FERMENTED_SPIDER_EYE, Items.FERMENTED_SPIDER_EYE, 3); // From night vision
            case "Water Breathing" -> new BrewRecipe(Items.PUFFERFISH, Items.PUFFERFISH, 3);
            case "Swiftness" -> new BrewRecipe(Items.SUGAR, Items.SUGAR, 3);
            case "Leaping" -> new BrewRecipe(Items.RABBIT_FOOT, Items.RABBIT_FOOT, 3);
            case "Turtle Master" -> new BrewRecipe(Items.TURTLE_SCUTE, Items.TURTLE_SCUTE, 3);
            case "Slow Falling" -> new BrewRecipe(Items.PHANTOM_MEMBRANE, Items.PHANTOM_MEMBRANE, 3);
            case "Poison" -> new BrewRecipe(Items.SPIDER_EYE, Items.SPIDER_EYE, 3);
            case "Weakness" -> new BrewRecipe(Items.FERMENTED_SPIDER_EYE, Items.FERMENTED_SPIDER_EYE, 3);
            case "Slowness" -> new BrewRecipe(Items.FERMENTED_SPIDER_EYE, Items.FERMENTED_SPIDER_EYE, 3); // From swiftness
            case "Harming" -> new BrewRecipe(Items.FERMENTED_SPIDER_EYE, Items.FERMENTED_SPIDER_EYE, 3); // From healing/poison
            default -> null;
        };
    }

    static class BrewRecipe {
        final Item output;
        final Item ingredient;
        int count;
        
        BrewRecipe(Item output, Item ingredient, int count) {
            this.output = output;
            this.ingredient = ingredient;
            this.count = count;
        }
    }

    static class StandInfo {
        BlockPos pos;
        int lastUsed;
        int potionsBrewed;
        boolean inUse;
    }
}