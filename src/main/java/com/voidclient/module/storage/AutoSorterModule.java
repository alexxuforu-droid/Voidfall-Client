package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.*;

/**
 * Auto Sorter (Phase 2.6): Build and manage item sorting systems.
 * - Build hopper chains and chest sorting
 * - Configure filters per chest
 * - Auto-route items to correct chests
 * - Manage overflow protection
 */
public class AutoSorterModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int state = 0; // 0=build, 2=configure, 3=run
    private int tickCooldown = 0;
    private int operationsDone = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;
    private Map<BlockPos, Item> chestFilters = new HashMap<>();

    public AutoSorterModule() {
        super("Auto Sorter", "Build and manage item sorting systems (hopper chains, filters)", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Operation mode",
            new String[]{"Build Sorter", "Configure Filters", "Run Sorter", "Expand System"}, 0));
        addSetting(ModuleSetting.dropdown("itemType", "Item Type", "Type of items to sort",
            new String[]{"Ores", "Food", "Blocks", "Mob Drops", "All"}, 0));
        addSetting(ModuleSetting.number("chestCount", "Chest Count", "Number of sorting chests", 1, 54, 9));
        addSetting(ModuleSetting.toggle("overflowProtection", "Overflow Protection", "Stop when chests full", true));
        addSetting(ModuleSetting.toggle("autoExpand", "Auto Expand", "Add chests when full", false));
    }

    @Override
    protected void registerDependencies() {
        // Needs hoppers, chests, building materials
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Sorter enabled");
        buildQueue.clear();
        buildIndex = 0;
        state = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Sorter disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }

        String mode = getDropdown("mode");
        
        switch (mode) {
            case "Build Sorter" -> buildSorter();
            case "Configure Filters" -> configureFilters();
            case "Run Sorter" -> runSorter();
            case "Expand System" -> expandSystem();
        }
    }

    private void buildSorter() {
        if (buildIndex >= buildQueue.size()) {
            VoidClientMod.LOGGER.info("Sorter built: " + buildQueue.size() + " blocks");
            state = 0;
            return;
        }
        
        if (buildQueue.isEmpty()) {
            generateSorter();
            return;
        }
        
        if (buildIndex >= buildQueue.size()) {
            VoidClientMod.LOGGER.info("Sorter build complete!");
            state = 0;
            return;
        }
        
        if (tickCooldown > 0) { tickCooldown--; return; }
        
        BlockPos target = buildQueue.get(buildIndex);
        
        if (!player.getWorld().getBlockState(target).isAir()) {
            buildIndex++;
            return;
        }
        
        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 25) {
            controller.moveTo(net.minecraft.util.math.Vec3d.ofCenter(target).add(0, 1, 0));
            return;
        }
        
        Item material = getBuildMaterial();
        if (!inventory.hasItem(material)) {
            VoidClientMod.LOGGER.warn("Out of building material");
            disable();
            return;
        }
        
        inventory.swapToItem(material);
        if (controller.placeBlock(target, Direction.UP)) {
            buildIndex++;
            tickCooldown = 3;
        }
    }

    private void generateSorter() {
        buildQueue.clear();
        
        int chestCount = getNumber("chestCount");
        BlockPos base = player.getBlockPos().add(3, 0, 3);
        
        // Build hopper chain leading into chests
        for (int i = 0; i < chestCount; i++) {
            int x = base.getX() + (i % 9) * 2;
            int z = base.getZ() + (i / 9) * 2;
            int y = player.getBlockPos().getY();
            
            // Chest
            buildQueue.add(new BlockPos(x, y, z));
            // Hopper above chest
            buildQueue.add(new BlockPos(x, y + 1, z));
            // Hopper chain connecting to next
            if (i < chestCount - 1) {
                int nextX = base.getX() + ((i + 1) % 9) * 2;
                int nextZ = base.getZ() + ((i + 1) / 9) * 2;
                // Hopper pointing to next chest
                buildQueue.add(new BlockPos(x, y + 1, z).offset(
                    net.minecraft.util.math.Direction.fromHorizontal((nextX - x) > 0 ? 1 : (nextX - x) < 0 ? 3 : (nextZ - z) > 0 ? 2 : 0)));
            }
        }
        
        // Input hopper at start
        buildQueue.add(new BlockPos(base.getX(), base.getY() + 1, base.getZ() - 1));
        
        // Top chest for input
        buildQueue.add(new BlockPos(base.getX(), base.getY() + 2, base.getZ() - 1));
        
        VoidClientMod.LOGGER.info("Sorter generated: " + buildQueue.size() + " blocks for " + getNumber("chestCount") + " chests");
    }

    private void configureFilters() {
        // When chest screen is open, set hopper filters
        if (player.currentScreenHandler != null) {
            // Set filter items in hopper slots
            // First slot = filter item
            operationsDone++;
            state = 0;
            player.closeHandledScreen();
            tickCooldown = 20;
        } else {
            // Open chest to configure
            for (var entry : chestFilters.entrySet()) {
                if (player.squaredDistanceTo(entry.getKey().getX() + 0.5, entry.getKey().getY(), entry.getKey().getZ() + 0.5) < 25) {
                    controller.interactBlock(entry.getKey());
                    tickCooldown = 10;
                    return;
                }
            }
        }
    }

    private void runSorter() {
        // Monitor hoppers and chests, move items
        if (getToggle("overflowProtection")) {
            checkOverflow();
        }
        
        if (getToggle("autoExpand") && needsExpansion()) {
            expandSystem();
        }
        
        tickCooldown = 40;
    }

    private void expandSystem() {
        // Add more chests/hoppers when current ones fill up
        state = 0; // Go back to build mode
    }

    private void checkOverflow() {
        // Check if any chest is full
        for (var entry : chestFilters.entrySet()) {
            BlockEntity be = player.getWorld().getBlockEntity(entry.getKey());
            if (be instanceof ChestBlockEntity chest) {
                boolean full = true;
                for (int i = 0; i < chest.size(); i++) {
                    if (chest.getStack(i).isEmpty()) { full = false; break; }
                }
                if (full && getToggle("autoExpand")) {
                    expandSystem();
                    break;
                }
            }
        }
    }

    private boolean needsExpansion() {
        // Check if system needs more chests
        return false;
    }

    private Item getBuildMaterial() {
        return Items.COBBLESTONE;
    }
}