package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.*;

/**
 * Villager Breeder (Phase 2.3): Auto-breed villagers and manage workstations.
 * - Detects villagers and breeds them with food
 * - Places/manages workstations for professions
 * - Collects trades and optimizes
 * - Iron golem farm integration
 */
public class VillagerBreederModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int state = 0; // 0=find villagers, 1=feed, 2=manage workstations, 3=collect trades
    private int tickCooldown = 0;
    private int villagersBred = 0;
    private List<VillagerEntity> trackedVillagers = new ArrayList<>();

    public VillagerBreederModule() {
        super("Villager Breeder", "Auto-breed villagers, manage workstations, collect trades", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Breeding mode",
            new String[]{"Auto (Food + Beds)", "Food Only", "Trade Optimize"}, 0));
        addSetting(ModuleSetting.number("maxVillagers", "Max Villagers", "Maximum villagers to maintain", 10, 100, 20));
        addSetting(ModuleSetting.toggle("autoFeed", "Auto Feed", "Give food to willing villagers", true));
        addSetting(ModuleSetting.toggle("manageWorkstations", "Manage Workstations", "Assign optimal professions", true));
        addSetting(ModuleSetting.toggle("collectTrades", "Collect Trades", "Trade with villagers for emeralds", true));
        addSetting(ModuleSetting.dropdown("preferredProfession", "Preferred Profession", "Preferred villager profession",
            new String[]{"Any", "Librarian", "Farmer", "Armorer", "Toolsmith", "Weaponsmith", "Fletcher", "Cartographer", "Cleric"}, 0));
    }

    @Override
    protected void registerDependencies() {
        // Needs food and beds
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Villager Breeder enabled");
        villagersBred = 0;
        trackedVillagers.clear();
        state = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Villager Breeder disabled. Bred: " + villagersBred);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }

        switch (state) {
            case 0 -> findVillagers();
            case 1 -> feedVillagers();
            case 2 -> manageWorkstations();
            case 3 -> collectTrades();
        }
    }

    private void findVillagers() {
        List<VillagerEntity> villagers = scanner.findSpecificMob(
            player.getBlockPos(), 32, VillagerEntity.class);
        
        trackedVillagers.clear();
        for (VillagerEntity v : villagers) {
            if (v.isAlive() && !v.isBaby()) {
                trackedVillagers.add(v);
            }
        }
        
        if (trackedVillagers.size() >= 2 && trackedVillagers.size() < getNumber("maxVillagers")) {
            state = 1;
        } else if (trackedVillagers.size() >= getNumber("maxVillagers")) {
            state = 2; // Manage workstations
        }
        
        tickCooldown = 40; // Rescan periodically
    }

    private void feedVillagers() {
        if (!getToggle("autoFeed")) { state = 2; return; }
        
        // Find willing villagers (have food and beds nearby)
        List<VillagerEntity> willing = new ArrayList<>();
        for (VillagerEntity v : trackedVillagers) {
            if (isWilling(v)) {
                willing.add(v);
            }
        }
        
        if (willing.size() >= 2) {
            // Give food to willing villagers
            for (VillagerEntity v : willing) {
                giveFood(v);
                villagersBred++;
                tickCooldown = 100; // Wait for breeding
                return;
            }
        }
        
        // Also drop food on ground for them to pick up
        dropFoodForVillagers();
        
        state = 2;
    }

    private boolean isWilling(VillagerEntity villager) {
        // Check if villager has enough food and access to beds
        // Simplified: check if they have food in inventory or nearby
        // In reality would check villager data
        return true; // Simplified
    }

    private void giveFood(VillagerEntity villager) {
        // Drop food near villager
        Item[] foods = {Items.BREAD, Items.CARROT, Items.POTATO, Items.BEETROOT};
        for (Item food : foods) {
            if (inventory.hasItem(food)) {
                inventory.swapToItem(food);
                // Drop near villager
                controller.moveTo(net.minecraft.util.math.Vec3d.ofCenter(villager.getBlockPos()).add(0, 1, 0));
                var im = this.client.interactionManager;
                if (im != null) {
                    im.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                }
                break;
            }
        }
    }

    private void dropFoodForVillagers() {
        Item[] foods = {Items.BREAD, Items.CARROT, Items.POTATO, Items.BEETROOT};
        for (Item food : foods) {
            if (inventory.hasItem(food)) {
                inventory.swapToItem(food);
                var im = this.client.interactionManager;
                if (im != null) {
                    im.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                }
                break;
            }
        }
    }

    private void manageWorkstations() {
        if (!getToggle("manageWorkstations")) { state = 3; return; }
        
        // Place workstations for unemployed villagers
        String prof = getDropdown("preferredProfession");
        
        for (VillagerEntity v : trackedVillagers) {
            if (v.getVillagerData().getProfession().toString().contains("none")) {
                // Place workstation
                Item workstation = getWorkstationForProfession(prof);
                if (workstation != null && inventory.hasItem(workstation)) {
                    inventory.swapToItem(workstation);
                    // Place near villager
                    BlockPos placePos = v.getBlockPos().offset(player.getHorizontalFacing());
                    controller.placeBlock(placePos, net.minecraft.util.math.Direction.UP);
                    return;
                }
            }
        }
        
        state = 3;
    }

    private Item getWorkstationForProfession(String prof) {
        return switch (prof) {
            case "Librarian" -> Items.LECTERN;
            case "Farmer" -> Items.COMPOSTER;
            case "Armorer" -> Items.BLAST_FURNACE;
            case "Toolsmith" -> Items.SMITHING_TABLE;
            case "Weaponsmith" -> Items.GRINDSTONE;
            case "Fletcher" -> Items.FLETCHING_TABLE;
            case "Cartographer" -> Items.CARTOGRAPHY_TABLE;
            case "Cleric" -> Items.BREWING_STAND;
            default -> Items.LECTERN;
        };
    }

    private void collectTrades() {
        if (!getToggle("collectTrades")) { state = 0; return; }
        
        // Trade with villagers for emeralds
        for (VillagerEntity v : trackedVillagers) {
            if (!v.getVillagerData().getProfession().toString().contains("none")) {
                // Interact to open trading
                if (player.squaredDistanceTo(v) < 9) {
                    controller.interactEntity(v);
                    tickCooldown = 40;
                    return;
                }
            }
        }
        
        state = 0; // Loop back
    }
}