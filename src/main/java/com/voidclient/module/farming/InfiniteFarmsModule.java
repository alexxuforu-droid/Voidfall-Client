package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.*;

/**
 * Infinite Farms (Phase 2.3): Auto-build and maintain infinite generators.
 * - Cobblestone generator (lava + water)
 * - Basalt generator (lava + blue ice + soul soil)
 * - Obsidian generator (water + lava)
 * - Stone generator (lava + water on stone)
 */
public class InfiniteFarmsModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0; // 0=build, 1=operate
    private int tickCooldown = 0;
    private List<BlockPos> buildQueue = new ArrayList<>();
    private int buildIndex = 0;
    private BlockPos basePos = null;

    public InfiniteFarmsModule() {
        super("Infinite Farms", "Build and maintain infinite generators (cobble, basalt, obsidian, stone)", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("generatorType", "Generator", "Type of infinite generator",
            new String[]{"Cobblestone", "Basalt", "Obsidian", "Stone", "All"}, 0));
        addSetting(ModuleSetting.number("count", "Count", "Number of generators", 1, 10, 2));
        addSetting(ModuleSetting.toggle("autoCollect", "Auto Collect", "Mine and collect output", true));
        addSetting(ModuleSetting.toggle("autoFuel", "Auto Fuel", "Keep lava/water supplied", true));
    }

    @Override
    protected void registerDependencies() {
        // Needs lava buckets, water buckets, building materials
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Infinite Farms enabled");
        buildQueue.clear();
        buildIndex = 0;
        state = 0;
        
        basePos = player.getBlockPos();
        generateFarms();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Infinite Farms disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }

        if (state == 0) {
            if (buildIndex >= buildQueue.size()) {
                state = 1;
                VoidClientMod.LOGGER.info("Infinite farms built!");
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
        } else if (state == 1) {
            operateGenerators();
        }
    }

    private void generateFarms() {
        buildQueue.clear();
        
        String type = getDropdown("generatorType");
        int count = getNumber("count");
        
        for (int i = 0; i < count; i++) {
            BlockPos pos = basePos.add(i * 6, 0, 0); // Space generators 6 blocks apart
            
            switch (type) {
                case "Cobblestone" -> generateCobbleGen(pos);
                case "Basalt" -> generateBasaltGen(pos);
                case "Obsidian" -> generateObsidianGen(pos);
                case "Stone" -> generateStoneGen(pos);
                case "All" -> {
                    if (i % 4 == 0) generateCobbleGen(pos);
                    else if (i % 4 == 1) generateBasaltGen(pos.add(10, 0, 0));
                    else if (i % 4 == 2) generateObsidianGen(pos.add(20, 0, 0));
                    else generateStoneGen(pos.add(30, 0, 0));
                }
            }
        }
        
        VoidClientMod.LOGGER.info("Infinite farms generated: " + buildQueue.size() + " blocks");
    }

    // Cobblestone: Lava + Water touching = Cobblestone
    private void generateCobbleGen(BlockPos pos) {
        // 4x4 platform with lava on one side, water on other
        // Center block where they meet generates cobblestone
        buildQueue.add(pos.up()); // Mining position
        
        // Lava source
        buildQueue.add(pos.add(-1, 1, 0));
        // Water source  
        buildQueue.add(pos.add(1, 1, 0));
        // Containment walls
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                buildQueue.add(pos.add(x, 0, z));
                buildQueue.add(pos.add(x, 1, z));
            }
        }
    }

    // Basalt: Lava + Blue Ice + Soul Soil = Basalt
    private void generateBasaltGen(BlockPos pos) {
        // Soul soil at bottom
        buildQueue.add(pos.down());
        // Blue ice above soul soil
        buildQueue.add(pos);
        // Lava source above blue ice
        buildQueue.add(pos.up());
        // Mining position
        buildQueue.add(pos.up(2));
    }

    // Obsidian: Water + Lava source = Obsidian
    private void generateObsidianGen(BlockPos pos) {
        // Lava pool
        buildQueue.add(pos.add(-1, 0, 0));
        buildQueue.add(pos.add(1, 0, 0));
        // Water source above
        buildQueue.add(pos.up());
        // Mining spot
        buildQueue.add(pos.up(2));
    }

    // Stone: Lava + Water on Stone = Stone (replaces cobble gen)
    private void generateStoneGen(BlockPos pos) {
        // Similar to cobble but with stone base
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                buildQueue.add(pos.add(x, 0, z)); // Stone base
            }
        }
        generateCobbleGen(pos); // Same liquid setup
    }

    private void operateGenerators() {
        // Mine the generated blocks
        if (getToggle("autoCollect")) {
            // Would integrate with mining modules
            tickCooldown = 100;
        }
        
        // Refill lava/water if needed
        if (getToggle("autoFuel")) {
            // Check and refill sources
        }
    }

    private Item getBuildMaterial() {
        return Items.COBBLESTONE; // Default building material
    }
}