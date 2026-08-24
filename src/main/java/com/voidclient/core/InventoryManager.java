package com.voidclient.core;

import java.util.*;
import net.minecraft.inventory.Inventory;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;

public class InventoryManager {
    
    private static InventoryManager instance;
    
    private MinecraftClient client;
    
    private InventoryManager() {
        client = MinecraftClient.getInstance();
    }
    
    public static InventoryManager getInstance() {
        if (instance == null) {
            instance = new InventoryManager();
        }
        return instance;
    }
    
    public boolean hasItem(Item item) {
        ClientPlayerEntity player = client.player;
        if (player == null) return false;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == item) {
                return true;
            }
        }
        
        return false;
    }
    
    public int getItemCount(Item item) {
        ClientPlayerEntity player = client.player;
        if (player == null) return 0;
        
        PlayerInventory inventory = player.getInventory();
        int count = 0;
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == item) {
                count += stack.getCount();
            }
        }
        
        return count;
    }
    
    public int getSlotWithItem(Item item) {
        ClientPlayerEntity player = client.player;
        if (player == null) return -1;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == item) {
                return i;
            }
        }
        
        return -1;
    }
    
    public boolean swapToItem(Item item) {
        ClientPlayerEntity player = client.player;
        if (player == null) return false;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == item) {
                if (i < 9) {
                    inventory.selectedSlot = i;
                    return true;
                }
                ItemStack temp = inventory.getStack(inventory.selectedSlot);
                inventory.setStack(inventory.selectedSlot, stack.copy());
                inventory.setStack(i, temp);
                return true;
            }
        }
        
        return false;
    }
    
    public int getBestToolForBlock(net.minecraft.block.BlockState state) {
        ClientPlayerEntity player = client.player;
        if (player == null) return -1;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.isSuitableFor(state)) {
                return i;
            }
        }
        
        return -1;
    }
    
    public boolean swapToBestTool(net.minecraft.block.BlockState state) {
        int slot = getBestToolForBlock(state);
        if (slot != -1) {
            ClientPlayerEntity player = client.player;
            if (player != null) {
                player.getInventory().selectedSlot = slot;
                return true;
            }
        }
        return false;
    }
    
    // Food detection - check if item has food component
    public boolean hasFood() {
        ClientPlayerEntity player = client.player;
        if (player == null) return false;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (isFoodItem(stack)) {
                return true;
            }
        }
        
        return false;
    }
    
    public int getBestFoodSlot() {
        ClientPlayerEntity player = client.player;
        if (player == null) return -1;
        
        PlayerInventory inventory = player.getInventory();
        
        int bestSlot = -1;
        int bestHunger = 0;
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (isFoodItem(stack)) {
                int hunger = getFoodHunger(stack);
                if (hunger > bestHunger) {
                    bestHunger = hunger;
                    bestSlot = i;
                }
            }
        }
        
        return bestSlot;
    }
    
    public boolean swapToFood() {
        int slot = getBestFoodSlot();
        if (slot != -1) {
            ClientPlayerEntity player = client.player;
            if (player != null) {
                if (slot >= 9) {
                    ItemStack temp = player.getInventory().getStack(player.getInventory().selectedSlot);
                    ItemStack food = player.getInventory().getStack(slot);
                    player.getInventory().setStack(player.getInventory().selectedSlot, food);
                    player.getInventory().setStack(slot, temp);
                } else {
                    player.getInventory().selectedSlot = slot;
                }
                return true;
            }
        }
        return false;
    }
    
    // Helper method to check if item is food using component API
    private boolean isFoodItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        // In 1.21, food is stored in DataComponentTypes.FOOD
        return stack.get(DataComponentTypes.FOOD) != null;
    }
    
    private int getFoodHunger(ItemStack stack) {
        var foodComponent = stack.get(DataComponentTypes.FOOD);
        if (foodComponent != null) {
            return foodComponent.nutrition();
        }
        return 0;
    }
    
    public void sortInventory() {
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        
        PlayerInventory inventory = player.getInventory();
        
        // Sort by item type then count, only rearranging within hotbar (slots 0-8)
        // This avoids server desync issues with creative/non-hotbar slots
        for (int i = 0; i < 8; i++) {
            for (int j = i + 1; j < 9; j++) {
                ItemStack a = inventory.getStack(i);
                ItemStack b = inventory.getStack(j);
                if (!a.isEmpty() && !b.isEmpty()) {
                    // Sort by item name, then by count (higher first)
                    String nameA = a.getItem().toString();
                    String nameB = b.getItem().toString();
                    boolean shouldSwap = false;
                    if (nameA.compareTo(nameB) > 0) {
                        shouldSwap = true;
                    } else if (nameA.equals(nameB) && a.getCount() < b.getCount()) {
                        shouldSwap = true;
                    }
                    if (shouldSwap) {
                        inventory.selectedSlot = j;
                        inventory.selectedSlot = i;
                        // Use swapClick to send proper packet
                        ItemStack temp = inventory.getStack(i);
                        inventory.setStack(i, inventory.getStack(j));
                        inventory.setStack(j, temp);
                    }
                }
            }
        }
    }
    
    public void dropJunk(List<Item> junkItems) {
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = inventory.size() - 1; i >= 0; i--) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && junkItems.contains(stack.getItem())) {
                player.dropItem(stack, false);
                inventory.setStack(i, ItemStack.EMPTY);
            }
        }
    }
    
    public Map<Item, Integer> getInventoryContents() {
        ClientPlayerEntity player = client.player;
        if (player == null) return new HashMap<>();
        
        PlayerInventory inventory = player.getInventory();
        Map<Item, Integer> contents = new HashMap<>();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty()) {
                contents.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        
        return contents;
    }
    
    public boolean isInventoryFull() {
        ClientPlayerEntity player = client.player;
        if (player == null) return false;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.getStack(i).isEmpty()) {
                return false;
            }
        }
        
        return true;
    }
    
    public int getFreeSlots() {
        ClientPlayerEntity player = client.player;
        if (player == null) return 0;
        
        PlayerInventory inventory = player.getInventory();
        int free = 0;
        
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.getStack(i).isEmpty()) {
                free++;
            }
        }
        
        return free;
    }
    
    // Drop common junk items to free inventory space
    public void dropJunkItems() {
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        
        PlayerInventory inventory = player.getInventory();
        
        // Common junk: cobblestone, andesite, diorite, granite, dirt, gravel
        Set<String> junkNames = Set.of(
            "cobblestone", "andesite", "diorite", "granite",
            "dirt", "gravel", "flint", "rotten_flesh",
            "poisonous_potato", "dead_bush"
        );
        
        for (int i = inventory.size() - 1; i >= 0; i--) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && junkNames.contains(stack.getItem().toString())) {
                player.dropItem(stack, false);
                inventory.setStack(i, ItemStack.EMPTY);
            }
        }
    }
    
    // Compare two tools and return true if a is better than b
    public boolean isBetterTool(ItemStack a, ItemStack b) {
        if (a.isEmpty()) return false;
        if (b.isEmpty()) return true;
        
        // Higher durability remaining = better
        int durabilityA = a.getMaxDamage() - a.getDamage();
        int durabilityB = b.getMaxDamage() - b.getDamage();
        return durabilityA > durabilityB;
    }
    
    // --- Container scanning (Phase 1.1) ---
    
    /**
     * Preview the contents of a container block (chest, barrel, shulker, hopper,
     * furnace, etc.) WITHOUT opening it — reads the synced block entity data.
     * Returns an empty list if the block is not a container.
     */
    public List<ItemStack> scanContainer(BlockPos pos) {
        World world = client.world;
        if (world == null) return new ArrayList<>();
        
        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof Inventory inventory)) return new ArrayList<>();
        
        List<ItemStack> contents = new ArrayList<>();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty()) {
                contents.add(stack.copy());
            }
        }
        return contents;
    }
    
    /** Aggregated item counts for a container block at pos */
    public Map<Item, Integer> getContainerSummary(BlockPos pos) {
        Map<Item, Integer> summary = new LinkedHashMap<>();
        
        for (ItemStack stack : scanContainer(pos)) {
            summary.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return summary;
    }
    
    /** Total number of item stacks stored in the container */
    public int getContainerSlotCount(BlockPos pos) {
        return scanContainer(pos).size();
    }
    
    /** Check whether the block at pos is any kind of container with inventory */
    public boolean isContainer(BlockPos pos) {
        World world = client.world;
        if (world == null) return false;
        return world.getBlockEntity(pos) instanceof Inventory;
    }
    
    /** Check if the container at pos contains at least one of the given items */
    public boolean containerHasAny(BlockPos pos, Item... items) {
        Set<Item> wanted = new HashSet<>(Arrays.asList(items));
        for (ItemStack stack : scanContainer(pos)) {
            if (wanted.contains(stack.getItem())) return true;
        }
        return false;
    }
    
    // --- Shulker box inventory preview (Phase 1.1) ---
    
    /**
     * Peek inside a shulker box ITEM held in the player inventory without opening it,
     * using the container data component.
     */
    public List<ItemStack> peekShulkerBox(ItemStack shulkerStack) {
        List<ItemStack> contents = new ArrayList<>();
        if (shulkerStack.isEmpty()) return contents;
        
        var containerComponent = shulkerStack.get(DataComponentTypes.CONTAINER);
        if (containerComponent == null) return contents;
        
        // ContainerComponent iteration - try stream() first (1.21+)
        try {
            for (ItemStack stack : containerComponent.stream().toList()) {
                if (!stack.isEmpty()) {
                    contents.add(stack);
                }
            }
        } catch (Exception e) {
            // Fallback: reflection for iterateCopy or other methods
            try {
                var method = containerComponent.getClass().getMethod("iterateCopy");
                @SuppressWarnings("unchecked")
                Iterable<ItemStack> iterable = (Iterable<ItemStack>) method.invoke(containerComponent);
                for (ItemStack stack : iterable) {
                    if (!stack.isEmpty()) contents.add(stack);
                }
            } catch (Exception ignored) {}
        }
        
        return contents;
    }
    
    /** Find the first shulker box in player inventory and peek its contents */
    public List<ItemStack> peekFirstShulkerInInventory() {
        ClientPlayerEntity player = client.player;
        if (player == null) return new ArrayList<>();
        
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.contains(DataComponentTypes.CONTAINER)) {
                return peekShulkerBox(stack);
            }
        }
        return new ArrayList<>();
    }
}
