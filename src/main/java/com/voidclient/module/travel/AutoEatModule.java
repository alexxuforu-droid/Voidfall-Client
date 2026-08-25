package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

import java.util.*;

public class AutoEatModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int eatCooldown = 0;
    private int itemsEaten = 0;
    private int hungerRestored = 0;

    private boolean wasEating = false;

    public AutoEatModule() {
        super("Auto Eat v2", "Automatically eat food when hungry", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle auto eat", false));
        addSetting(ModuleSetting.number("hungerThreshold", "Hunger Threshold", "Hunger level to start eating (0-20)", 0, 20, 14));
        addSetting(ModuleSetting.dropdown("foodPriority", "Food Priority", "Food selection priority",
            new String[]{"Best Hunger", "Best Saturation", "Golden First", "Fastest"}, 0));
        addSetting(ModuleSetting.toggle("eatWhileWalking", "Eat While Walking", "Continue moving while eating", false));
        addSetting(ModuleSetting.toggle("swapBack", "Swap Back", "Return to previous item after eating", true));
        addSetting(ModuleSetting.toggle("avoidBadFood", "Avoid Bad Food", "Don't eat rotten flesh/pufferfish unless starving", true));
        addSetting(ModuleSetting.number("starvingThreshold", "Starving Threshold", "Hunger level for emergency eating", 0, 10, 6));
        addSetting(ModuleSetting.toggle("offhandEat", "Offhand Eat", "Eat from offhand if available", true));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Eat v2 enabled");
        itemsEaten = 0;
        hungerRestored = 0;
        wasEating = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Eat v2 disabled. Items eaten: " + itemsEaten + ", Hunger restored: " + hungerRestored);
        var client = MinecraftClient.getInstance();
        if (client.player != null && wasEating) {
            client.options.useKey.setPressed(false);
        }
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (!getToggle("enabled")) return;
        if (eatCooldown > 0) { eatCooldown--; return; }

        var p = client.player;
        float hunger = p.getHungerManager().getFoodLevel();

        int threshold = getNumber("hungerThreshold");
        int starvingThreshold = getNumber("starvingThreshold");

        boolean isStarving = hunger <= starvingThreshold;
        boolean shouldEat = hunger <= threshold || isStarving;

        if (!shouldEat) {
            if (wasEating) {
                client.options.useKey.setPressed(false);
                wasEating = false;
            }
            return;
        }

        // Find best food
        ItemStack food = findBestFood(isStarving);
        if (food == null) return;

        // Check if already eating
        if (p.isUsingItem() && p.getActiveItem().getItem() == food.getItem()) {
            wasEating = true;
            return;
        }

        // Equip food
        Item previousItem = p.getMainHandStack().getItem();
        if (!inventory.swapToItem(food.getItem())) {
            if (getToggle("offhandEat") && p.getOffHandStack().getItem() == food.getItem()) {
                // Already in offhand
            } else {
                return;
            }
        }

        // Start eating
        if (!getToggle("eatWhileWalking")) {
            p.input.movementForward = 0;
            p.input.movementSideways = 0;
        }

        client.options.useKey.setPressed(true);
        wasEating = true;

        // Track eating completion (simplified)
        int eatTime = getEatTime(food);
        eatCooldown = eatTime + 5;

        // Simulate completion - just track stats
        itemsEaten++;
        hungerRestored += getHungerValue(food);

        // Swap back
        if (getToggle("swapBack") && previousItem != Items.AIR) {
            inventory.swapToItem(previousItem);
        }
    }

    private ItemStack findBestFood(boolean isStarving) {
        var p = MinecraftClient.getInstance().player;
        if (p == null) return null;

        List<FoodOption> options = new ArrayList<>();

        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack stack = p.getInventory().getStack(i);
            if (stack.isEmpty()) continue;

            if (isFoodItem(stack)) {
                if (getToggle("avoidBadFood") && !isStarving && isBadFood(stack)) {
                    continue;
                }
                options.add(new FoodOption(stack, i));
            }
        }

        if (options.isEmpty()) return null;

        String priority = getDropdown("foodPriority");
        options.sort((a, b) -> {
            return switch (priority) {
                case "Best Hunger" -> Integer.compare(b.hunger, a.hunger);
                case "Best Saturation" -> Float.compare(b.saturation, a.saturation);
                case "Golden First" -> {
                    boolean aGold = isGoldenFood(a.stack);
                    boolean bGold = isGoldenFood(b.stack);
                    if (aGold != bGold) yield Boolean.compare(bGold, aGold);
                    yield Float.compare(b.saturation, a.saturation);
                }
                case "Fastest" -> Integer.compare(a.eatTime, b.eatTime);
                default -> Float.compare(b.saturation, a.saturation);
            };
        });

        return options.get(0).stack;
    }

    private boolean isFoodItem(ItemStack stack) {
        return stack.get(DataComponentTypes.FOOD) != null;
    }

    private boolean isBadFood(ItemStack stack) {
        Item item = stack.getItem();
        return item == Items.ROTTEN_FLESH || item == Items.PUFFERFISH || item == Items.SPIDER_EYE;
    }

    private boolean isGoldenFood(ItemStack stack) {
        Item item = stack.getItem();
        return item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE || item == Items.GOLDEN_CARROT;
    }

    private int getHungerValue(ItemStack stack) {
        var food = stack.get(DataComponentTypes.FOOD);
        return food != null ? food.nutrition() : 0;
    }

    private float getSaturation(ItemStack stack) {
        var food = stack.get(DataComponentTypes.FOOD);
        return food != null ? food.saturation() : 0;
    }

    private int getEatTime(ItemStack stack) {
        Item item = stack.getItem();
        if (item == Items.DRIED_KELP) return 4;
        if (item == Items.HONEY_BOTTLE) return 16;
        return 32; // Default eat time
    }

    public int getItemsEaten() { return itemsEaten; }
    public int getHungerRestored() { return hungerRestored; }

    private record FoodOption(ItemStack stack, int slot, int hunger, float saturation, int eatTime) {
        FoodOption(ItemStack stack, int slot) {
            this(stack, slot,
                stack.get(DataComponentTypes.FOOD) != null ? stack.get(DataComponentTypes.FOOD).nutrition() : 0,
                stack.get(DataComponentTypes.FOOD) != null ? stack.get(DataComponentTypes.FOOD).saturation() : 0,
                getEatTimeStatic(stack));
        }

        private static int getEatTimeStatic(ItemStack stack) {
            Item item = stack.getItem();
            if (item == Items.DRIED_KELP) return 4;
            if (item == Items.HONEY_BOTTLE) return 16;
            return 32;
        }
    }
}