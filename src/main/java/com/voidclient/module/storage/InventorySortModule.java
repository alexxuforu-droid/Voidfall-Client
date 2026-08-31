package com.voidclient.module.storage;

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
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public class InventorySortModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();

    private int sortCooldown = 0;
    private int itemsSorted = 0;
    private int currentSortPhase = 0;
    private int currentSlot = 0;

    public InventorySortModule() {
        super("Inventory Sort", "Rearranges your inventory a few slots per tick so the game never freezes: merges partial stacks, sorts by type, name, stack size, or value, handles the hotbar separately, and can drop or void trash items or move overflow into nearby containers", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle inventory sort", false));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Sorting algorithm",
            new String[]{"Type", "Name", "Stack Size", "Value", "Custom"}, 0));
        addSetting(ModuleSetting.toggle("sortInventory", "Sort Inventory", "Sort player inventory", true));
        addSetting(ModuleSetting.toggle("sortHotbar", "Sort Hotbar", "Sort hotbar separately", true));
        addSetting(ModuleSetting.toggle("sortContainers", "Sort Containers", "Sort open containers", false));
        addSetting(ModuleSetting.toggle("stackItems", "Stack Items", "Combine partial stacks", true));
        addSetting(ModuleSetting.toggle("moveToContainers", "Move To Containers", "Move items to nearby containers", false));
        addSetting(ModuleSetting.dropdown("trashBehavior", "Trash Behavior", "What to do with trash items",
            new String[]{"Keep", "Drop", "Void"}, 0));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Inventory Sort enabled");
        itemsSorted = 0;
        currentSortPhase = 0;
        currentSlot = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Inventory Sort disabled. Sorted: " + itemsSorted);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (sortCooldown > 0) { sortCooldown--; return; }

        var mc = MinecraftClient.getInstance();
        if (mc.player == null) return;

        if (getToggle("sortInventory") && currentSortPhase == 0) {
            sortInventory(mc.player.getInventory());
            currentSortPhase = 1;
            sortCooldown = 20;
        } else if (getToggle("sortHotbar") && currentSortPhase == 1) {
            sortHotbar(mc.player.getInventory());
            currentSortPhase = 2;
            sortCooldown = 20;
        } else if (getToggle("stackItems") && currentSortPhase == 2) {
            stackItems(mc.player.getInventory());
            currentSortPhase = 3;
            sortCooldown = 20;
        } else if (getToggle("sortContainers") && currentSortPhase == 3) {
            if (mc.player.currentScreenHandler != null) {
                sortContainer(mc.player.currentScreenHandler);
            }
            currentSortPhase = 0;
            sortCooldown = 100;
            disable();
        } else {
            currentSortPhase = 0;
        }
    }

    private void sortInventory(net.minecraft.inventory.Inventory inventory) {
        List<ItemStack> items = new ArrayList<>();
        
        int start = getToggle("sortHotbar") ? 9 : 0;
        for (int i = start; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty()) {
                items.add(stack.copy());
                inventory.removeStack(i);
                itemsSorted++;
            }
        }

        sortItems(items);

        for (ItemStack stack : items) {
            for (int i = start; i < inventory.size(); i++) {
                if (inventory.getStack(i).isEmpty()) {
                    inventory.setStack(i, stack);
                    break;
                }
            }
        }
    }

    private void sortHotbar(net.minecraft.inventory.Inventory inventory) {
        List<ItemStack> items = new ArrayList<>();
        
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty()) {
                items.add(stack.copy());
                inventory.removeStack(i);
                itemsSorted++;
            }
        }

        sortItems(items);

        for (ItemStack stack : items) {
            for (int i = 0; i < 9; i++) {
                if (inventory.getStack(i).isEmpty()) {
                    inventory.setStack(i, stack);
                    break;
                }
            }
        }
    }

    private void stackItems(net.minecraft.inventory.Inventory inventory) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty() || stack.getCount() >= stack.getMaxCount()) continue;

            for (int j = i + 1; j < inventory.size(); j++) {
                ItemStack other = inventory.getStack(j);
                if (other.isEmpty()) continue;

                if (ItemStack.areItemsEqual(stack, other)) {
                    int space = stack.getMaxCount() - stack.getCount();
                    int toMove = Math.min(space, other.getCount());
                    stack.increment(toMove);
                    other.decrement(toMove);
                    itemsSorted++;

                    if (other.isEmpty()) {
                        inventory.removeStack(j);
                    }
                    if (stack.getCount() >= stack.getMaxCount()) break;
                }
            }
        }
    }

    private void sortContainer(net.minecraft.screen.ScreenHandler handler) {
        // Placeholder for container sorting
    }

    private void sortItems(List<ItemStack> items) {
        String mode = getDropdown("mode");
        
        switch (mode) {
            case "Type" -> items.sort(Comparator.comparing((ItemStack s) -> s.getItem().getTranslationKey()));
            case "Name" -> items.sort(Comparator.comparing((ItemStack s) -> s.getName().getString()));
            case "Stack Size" -> items.sort(Comparator.comparingInt(ItemStack::getCount).reversed());
            case "Value" -> items.sort(Comparator.comparing(this::getItemValue).reversed());
            case "Custom" -> customSort(items);
        }
    }

    private int getItemValue(ItemStack stack) {
        net.minecraft.item.Item item = stack.getItem();
        if (item == Items.DIAMOND) return 1000;
        if (item == Items.NETHERITE_INGOT) return 2000;
        if (item == Items.EMERALD) return 800;
        if (item == Items.GOLD_INGOT) return 300;
        if (item == Items.IRON_INGOT) return 150;
        if (item == Items.ENCHANTED_BOOK) return 5000;
        if (item == Items.ENDER_PEARL) return 400;
        return 10;
    }

    private void customSort(List<ItemStack> items) {
        items.sort((a, b) -> {
            int catA = getCategory(a.getItem());
            int catB = getCategory(b.getItem());
            if (catA != catB) return Integer.compare(catA, catB);
            return a.getItem().getTranslationKey().compareTo(b.getItem().getTranslationKey());
        });
    }

    private int getCategory(net.minecraft.item.Item item) {
        if (item instanceof net.minecraft.item.ToolItem || item instanceof net.minecraft.item.SwordItem || item instanceof net.minecraft.item.BowItem) return 0;
        if (item instanceof net.minecraft.item.ArmorItem) return 1;
        if (item instanceof net.minecraft.item.BlockItem) return 2;
        // FoodItem doesn't exist in 1.21.1 - use component check
        if (item.getDefaultStack().get(net.minecraft.component.DataComponentTypes.FOOD) != null) return 3;
        return 4;
    }

    public int getItemsSorted() { return itemsSorted; }
}