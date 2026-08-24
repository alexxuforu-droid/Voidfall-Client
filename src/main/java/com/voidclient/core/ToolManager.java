package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.AxeItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ShearsItem;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

import java.util.Set;

public class ToolManager {
    
    private static ToolManager instance;
    
    private int durabilityThreshold = 20;
    private boolean autoSwapEnabled = true;
    
    // Phase 1.1: enchant-based comparison config
    private boolean mendingPriority = true;
    private MiningSpecial miningSpecial = MiningSpecial.NONE;
    
    public enum MiningSpecial {
        NONE, FORTUNE, SILK_TOUCH
    }
    
    private ToolManager() {}
    
    public static ToolManager getInstance() {
        if (instance == null) {
            instance = new ToolManager();
        }
        return instance;
    }
    
    // --- Enchantment helpers (Phase 1.1) ---
    
    /** Get the level of an enchantment by id path (e.g. "efficiency") on a stack */
    public static int getEnchantmentLevel(ItemStack stack, String enchantmentPath) {
        if (stack.isEmpty()) return 0;
        
        ItemEnchantmentsComponent enchantments = stack.get(DataComponentTypes.ENCHANTMENTS);
        if (enchantments == null) return 0;
        
        for (RegistryEntry<Enchantment> entry : enchantments.getEnchantments()) {
            Identifier id = entry.getKey().map(k -> k.getValue()).orElse(null);
            if (id != null && id.getPath().equals(enchantmentPath)) {
                return enchantments.getLevel(entry);
            }
        }
        return 0;
    }
    
    /** Check if stack has an enchantment by id path */
    public static boolean hasEnchantment(ItemStack stack, String enchantmentPath) {
        return getEnchantmentLevel(stack, enchantmentPath) > 0;
    }
    
    /**
     * Comprehensive tool score (Phase 1.1: enchant-based comparison).
     * Combines material tier, remaining durability, useful enchants,
     * mending priority, and configured special mode (Fortune vs Silk Touch).
     */
    public int getToolScore(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        
        ToolType type = getToolType(stack);
        int score = getToolTier(stack.getItem()) * 1000;
        
        // Durability contribution (up to ~500)
        if (stack.isDamageable()) {
            int remaining = stack.getMaxDamage() - stack.getDamage();
            float pct = (float) remaining / Math.max(1, stack.getMaxDamage());
            score += (int) (pct * 500);
            
            // Mending priority: prefer using mending tools to repair them with XP
            if (mendingPriority && hasEnchantment(stack, "mending")) {
                score += 400;
            }
        }
        
        // Utility enchants apply to everything
        score += getEnchantmentLevel(stack, "unbreaking") * 20;
        score += getEnchantmentLevel(stack, "mending") * 30;
        
        switch (type) {
            case PICKAXE -> {
                score += getEnchantmentLevel(stack, "efficiency") * 50;
                int fortune = getEnchantmentLevel(stack, "fortune");
                boolean silk = hasEnchantment(stack, "silk_touch");
                if (miningSpecial == MiningSpecial.FORTUNE) {
                    score += fortune * 120;
                    if (silk) score -= 200;
                } else if (miningSpecial == MiningSpecial.SILK_TOUCH) {
                    if (silk) score += 300;
                    if (fortune > 0) score -= 100;
                } else {
                    score += fortune * 30;
                    if (silk) score += 20;
                }
            }
            case AXE -> {
                score += getEnchantmentLevel(stack, "efficiency") * 50;
                score += getEnchantmentLevel(stack, "sharpness") * 15;
                score += getEnchantmentLevel(stack, "fortune") * 30;
            }
            case SHOVEL -> {
                score += getEnchantmentLevel(stack, "efficiency") * 50;
                score += getEnchantmentLevel(stack, "fortune") * 20;
                if (hasEnchantment(stack, "silk_touch")) score += 20;
            }
            case SWORD -> {
                // Looting III > Sharpness I for mob farms
                score += getEnchantmentLevel(stack, "looting") * 150;
                score += getEnchantmentLevel(stack, "sharpness") * 40;
                score += getEnchantmentLevel(stack, "smite") * 20;
                score += getEnchantmentLevel(stack, "bane_of_arthropods") * 20;
                score += getEnchantmentLevel(stack, "fire_aspect") * 15;
                score += getEnchantmentLevel(stack, "sweeping_edge") * 10;
                score += getEnchantmentLevel(stack, "knockback") * 10;
            }
            case SHEARS -> {
                score += getEnchantmentLevel(stack, "efficiency") * 30;
                if (hasEnchantment(stack, "unbreaking")) score += 20;
            }
            default -> {}
        }
        
        return score;
    }
    
    /**
     * Find the best tool stack (not just item type) for the given tool type,
     * using full enchant-aware scoring. Returns null if none found.
     */
    public ItemStack findBestToolStack(ClientPlayerEntity player, ToolType type) {
        PlayerInventory inventory = player.getInventory();
        
        ItemStack best = null;
        int bestScore = -1;
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty()) continue;
            if (getToolType(stack) != type) continue;
            
            int score = getToolScore(stack);
            if (score > bestScore) {
                bestScore = score;
                best = stack;
            }
        }
        
        return best;
    }
    
    public void tick() {
        VoidConfig config = VoidConfig.getInstance();
        if (!config.automation.autoSwapTools) return;
        
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        
        ItemStack mainHand = player.getMainHandStack();
        
        if (!mainHand.isEmpty() && mainHand.isDamageable()) {
            int durability = mainHand.getDamage();
            int maxDurability = mainHand.getMaxDamage();
            
            if (maxDurability > 0) {
                float durabilityPercent = (float) (maxDurability - durability) / maxDurability * 100;
                
                if (durabilityPercent <= durabilityThreshold) {
                    VoidClientMod.LOGGER.warn("Tool durability low: " + durabilityPercent + "%");
                    
                    Item bestTool = findBestTool(player, getToolType(mainHand));
                    if (bestTool != null) {
                        swapToTool(player, bestTool);
                        VoidClientMod.LOGGER.info("Swapped to backup tool");
                    }
                }
            }
        }
    }
    
    private ToolType getToolType(ItemStack stack) {
        Item item = stack.getItem();
        
        if (item instanceof PickaxeItem) return ToolType.PICKAXE;
        if (item instanceof AxeItem) return ToolType.AXE;
        if (item instanceof ShovelItem) return ToolType.SHOVEL;
        if (item instanceof HoeItem) return ToolType.HOE;
        if (item instanceof SwordItem) return ToolType.SWORD;
        if (item instanceof ShearsItem) return ToolType.SHEARS;
        
        return ToolType.NONE;
    }
    
    public Item findBestTool(ClientPlayerEntity player, ToolType type) {
        ItemStack best = findBestToolStack(player, type);
        return best != null ? best.getItem() : null;
    }
    
    private int getToolTier(Item item) {
        String name = item.toString().toLowerCase();
        
        if (name.contains("netherite")) return 5;
        if (name.contains("diamond")) return 4;
        if (name.contains("iron")) return 3;
        if (name.contains("stone")) return 2;
        if (name.contains("wooden") || name.contains("wood")) return 1;
        if (name.contains("golden")) return 0;
        
        return 0;
    }
    
    public void swapToTool(ClientPlayerEntity player, Item tool) {
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == tool) {
                if (i < 9) {
                    inventory.selectedSlot = i;
                } else {
                    // Swap with current hotbar slot
                    ItemStack temp = inventory.getStack(inventory.selectedSlot);
                    inventory.setStack(inventory.selectedSlot, stack.copy());
                    inventory.setStack(i, temp);
                }
                return;
            }
        }
    }
    
    public Item getBestToolForBlock(ClientPlayerEntity player, BlockState state) {
        ToolType neededType = getNeededToolType(state);
        
        if (neededType == ToolType.NONE) {
            return null;
        }
        
        return findBestTool(player, neededType);
    }
    
    private ToolType getNeededToolType(BlockState state) {
        String blockName = state.getBlock().toString().toLowerCase();
        
        if (blockName.contains("ore") || blockName.contains("stone") || blockName.contains("deepslate")) {
            return ToolType.PICKAXE;
        }
        if (blockName.contains("log") || blockName.contains("wood") || blockName.contains("plank")) {
            return ToolType.AXE;
        }
        if (blockName.contains("dirt") || blockName.contains("sand") || blockName.contains("gravel") || blockName.contains("clay")) {
            return ToolType.SHOVEL;
        }
        if (blockName.contains("crop") || blockName.contains("farmland") || blockName.contains("grass")) {
            return ToolType.HOE;
        }
        if (blockName.contains("leaves") || blockName.contains("wool") || blockName.contains("cobweb")) {
            return ToolType.SHEARS;
        }
        
        return ToolType.NONE;
    }
    
    public boolean hasSufficientDurability(ClientPlayerEntity player) {
        ItemStack mainHand = player.getMainHandStack();
        
        if (mainHand.isEmpty()) return true;
        if (!mainHand.isDamageable()) return true;
        
        int durability = mainHand.getDamage();
        int maxDurability = mainHand.getMaxDamage();
        
        if (maxDurability == 0) return true;
        
        float durabilityPercent = (float) (maxDurability - durability) / maxDurability * 100;
        
        return durabilityPercent > durabilityThreshold;
    }
    
    public void setDurabilityThreshold(int threshold) {
        this.durabilityThreshold = threshold;
    }
    
    public boolean isMendingPriority() { return mendingPriority; }
    public void setMendingPriority(boolean mendingPriority) { this.mendingPriority = mendingPriority; }
    
    public MiningSpecial getMiningSpecial() { return miningSpecial; }
    public void setMiningSpecial(MiningSpecial mode) { this.miningSpecial = mode; }
    
    public enum ToolType {
        NONE, PICKAXE, AXE, SHOVEL, HOE, SWORD, SHEARS
    }
}
