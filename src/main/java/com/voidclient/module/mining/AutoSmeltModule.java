package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.block.entity.SmokerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

/**
 * Auto Smelt (Phase 2.2): Mine ores and auto-smelt in nearby furnaces.
 * - Detects ores and mines them
 * - Finds nearby furnaces/blast furnaces/smokers
 * - Auto-feeds fuel and ores
 * - Collects smelted results
 */
public class AutoSmeltModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int state = 0; // 0=find ore, 1=mine ore, 2=find furnace, 2=fuel furnace, 3=smelt, 4=collect
    private int tickCooldown = 0;
    private BlockPos currentOre = null;
    private BlockPos currentFurnace = null;
    private int oresMined = 0;
    private int itemsSmelted = 0;

    public int getItemsSmelted() {
        return itemsSmelted;
    }

    public AutoSmeltModule() {
        super("Auto Smelt", "Mine ores and auto-smelt in nearby furnaces", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "What to auto-smelt",
            new String[]{"All Ores", "Iron/Gold Only", "Ancient Debris Only", "Custom"}, 0));
        addSetting(ModuleSetting.number("furnaceRange", "Furnace Range", "Max distance to furnace", 8, 32, 16));
        addSetting(ModuleSetting.toggle("useBlastFurnace", "Use Blast Furnace", "Prefer blast furnaces for ores", true));
        addSetting(ModuleSetting.toggle("useSmoker", "Use Smoker", "Use smokers for food (if applicable)", false));
        addSetting(ModuleSetting.toggle("autoFuel", "Auto Fuel", "Keep furnaces fueled", true));
        addSetting(ModuleSetting.number("minFuel", "Min Fuel", "Minimum fuel items per furnace", 1, 64, 8));
        addSetting(ModuleSetting.toggle("collectResults", "Collect Results", "Auto-collect smelted items", true));
    }

    @Override
    protected void registerDependencies() {
        // Needs pickaxe for mining
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Smelt enabled");
        oresMined = 0;
        itemsSmelted = 0;
        state = 0;
        currentOre = null;
        currentFurnace = null;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Smelt disabled. Mined: " + oresMined + ", Smelted: " + itemsSmelted);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }

        switch (state) {
            case 0 -> findOre();
            case 1 -> mineOre();
            case 2 -> findFurnace();
            case 3 -> ensureFuel();
            case 4 -> smeltOre();
            case 5 -> collectResults();
        }
    }

    private void findOre() {
        String mode = getDropdown("mode");
        Block[] targetBlocks;
        
        if (mode.equals("Iron/Gold Only")) {
            targetBlocks = new Block[]{Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.RAW_IRON_BLOCK,
                Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.RAW_GOLD_BLOCK};
        } else if (mode.equals("Ancient Debris Only")) {
            targetBlocks = new Block[]{Blocks.ANCIENT_DEBRIS};
        } else if (mode.equals("Custom")) {
            // Would use configurable list
            targetBlocks = new Block[]{Blocks.IRON_ORE, Blocks.GOLD_ORE, Blocks.COPPER_ORE};
        } else {
            // All ores
            targetBlocks = new Block[]{
                Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
                Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
                Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
                Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
                Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
                Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
                Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE,
                Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE,
                Blocks.ANCIENT_DEBRIS,
                Blocks.NETHER_GOLD_ORE, Blocks.NETHER_QUARTZ_ORE
            };
        }
        
        List<BlockPos> ores = scanner.findBlocksCached(player.getBlockPos(), 16, targetBlocks);
        
        if (ores.isEmpty()) {
            tickCooldown = 40; // Wait before rescanning
            return;
        }
        
        // Pick closest ore
        currentOre = ores.stream()
            .min(Comparator.comparingDouble(p -> player.squaredDistanceTo(Vec3d.ofCenter(p))))
            .orElse(null);
        
        if (currentOre != null) {
            state = 1;
            tickCooldown = 5;
        }
    }

    private void mineOre() {
        if (currentOre == null) { state = 0; return; }
        
        // Check if ore still exists
        BlockState oreState = player.getWorld().getBlockState(currentOre);
        if (oreState.isAir()) {
            oresMined++;
            state = 2;
            return;
        }
        
        // Mine the ore
        double dist = player.squaredDistanceTo(currentOre.getX() + 0.5, currentOre.getY(), currentOre.getZ() + 0.5);
        if (dist > 25) {
            // Move closer
            controller.moveTo(net.minecraft.util.math.Vec3d.ofCenter(currentOre).add(0, 1, 0));
            return;
        }
        
        // Use correct tool
        inventory.swapToBestTool(oreState);
        
        if (controller.breakBlock(currentOre)) {
            tickCooldown = 10;
        }
    }

    private void findFurnace() {
        List<BlockPos> furnaces = new ArrayList<>();
        int range = getNumber("furnaceRange");
        
        furnaces.addAll(scanner.findBlocksCached(player.getBlockPos(), range, Blocks.FURNACE));
        if (getToggle("useBlastFurnace")) furnaces.addAll(scanner.findBlocksCached(player.getBlockPos(), range, Blocks.BLAST_FURNACE));
        if (getToggle("useSmoker")) furnaces.addAll(scanner.findBlocksCached(player.getBlockPos(), range, Blocks.SMOKER));
        
        if (furnaces.isEmpty()) {
            VoidClientMod.LOGGER.warn("No furnaces found in range!");
            // Could build one
            state = 0;
            return;
        }
        
        // Pick closest furnace with space
        currentFurnace = furnaces.stream()
            .filter(this::hasFurnaceSpace)
            .min(Comparator.comparingDouble(p -> player.squaredDistanceTo(Vec3d.ofCenter(p))))
            .orElse(null);
        
        if (currentFurnace != null) {
            state = 3;
        } else {
            state = 0; // No available furnace
        }
    }

    private boolean hasFurnaceSpace(BlockPos pos) {
        BlockEntity be = player.getWorld().getBlockEntity(pos);
        if (be instanceof FurnaceBlockEntity furnace) {
            // Check if there's space in output slot (slot 2)
            return furnace.getStack(2).isEmpty() || furnace.getStack(3).isEmpty(); // fuel slot
        }
        return false;
    }

    private void ensureFuel() {
        if (!getToggle("autoFuel")) { state = 4; return; }
        
        BlockEntity be = player.getWorld().getBlockEntity(currentFurnace);
        if (!(be instanceof FurnaceBlockEntity furnace)) { state = 4; return; }
        
        // Check fuel slot (slot 1)
        ItemStack fuelSlot = furnace.getStack(1);
        if (fuelSlot.isEmpty() || fuelSlot.getCount() < getNumber("minFuel")) {
            // Need fuel - use coal, charcoal, lava bucket, blaze rod
            Item[] fuels = {Items.COAL, Items.CHARCOAL, Items.BLAZE_ROD, Items.LAVA_BUCKET};
            
            for (Item fuel : fuels) {
                if (inventory.hasItem(fuel)) {
                    inventory.swapToItem(fuel);
                    // Interact with furnace to put fuel in
                    controller.interactBlock(currentFurnace);
                    tickCooldown = 10;
                    return;
                }
            }
        }
        
        state = 4;
    }

    private void smeltOre() {
        BlockEntity be = player.getWorld().getBlockEntity(currentFurnace);
        if (!(be instanceof FurnaceBlockEntity furnace)) { state = 2; return; }
        
        // Check input slot (slot 0)
        ItemStack inputSlot = furnace.getStack(0);
        
        if (inputSlot.isEmpty() && currentOre != null) {
            // Put ore in furnace
            BlockState oreState = player.getWorld().getBlockState(currentOre);
            Item oreItem = getOreItem(oreState.getBlock());
            
            if (oreItem != null && inventory.hasItem(oreItem)) {
                inventory.swapToItem(oreItem);
                controller.interactBlock(currentFurnace);
                tickCooldown = 10;
                return;
            }
        }
        
        // Check if smelting is done
        if (furnace.getStack(2).isEmpty() && furnace.getStack(0).isEmpty()) {
            state = getToggle("collectResults") ? 5 : 0;
        } else {
            tickCooldown = 20; // Wait for smelting
        }
    }

    private void collectResults() {
        BlockEntity be = player.getWorld().getBlockEntity(currentFurnace);
        if (!(be instanceof FurnaceBlockEntity furnace)) { state = 0; return; }
        
        // Collect from output slot (slot 2)
        ItemStack output = furnace.getStack(2);
        if (!output.isEmpty()) {
            controller.interactBlock(currentFurnace);
            itemsSmelted++;
            tickCooldown = 5;
            return;
        }
        
        // Check if more ores to smelt
        if (furnace.getStack(0).isEmpty() && currentOre != null) {
            state = 3; // Add more ore
        } else if (furnace.getStack(0).isEmpty()) {
            state = 0; // Find new ore
        } else {
            state = 4; // Wait for current smelting
        }
    }

    private Item getOreItem(Block block) {
        String blockId = Registries.BLOCK.getId(block).toString();
        return switch (blockId) {
            case "minecraft:iron_ore", "minecraft:deepslate_iron_ore" -> Items.RAW_IRON;
            case "minecraft:gold_ore", "minecraft:deepslate_gold_ore" -> Items.RAW_GOLD;
            case "minecraft:copper_ore", "minecraft:deepslate_copper_ore" -> Items.RAW_COPPER;
            case "minecraft:diamond_ore", "minecraft:deepslate_diamond_ore" -> Items.DIAMOND;
            case "minecraft:emerald_ore", "minecraft:deepslate_emerald_ore" -> Items.EMERALD;
            case "minecraft:lapis_ore", "minecraft:deepslate_lapis_ore" -> Items.LAPIS_LAZULI;
            case "minecraft:redstone_ore", "minecraft:deepslate_redstone_ore" -> Items.REDSTONE;
            case "minecraft:coal_ore", "minecraft:deepslate_coal_ore" -> Items.COAL;
            case "minecraft:ancient_debris" -> Items.ANCIENT_DEBRIS;
            default -> null;
        };
    }
}