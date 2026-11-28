package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.core.ModuleNameResolver;
import com.voidclient.core.TaskScheduler;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;

/**
 * Goal Planner (Phase 3.1): Decomposes high-level goals into executable module chains.
 * Examples: "get diamond gear" -> Mine -> Smelt -> Craft
 *           "build base" -> Gather materials -> Build walls -> Build roof
 *           "go to nether" -> Gather obsidian -> Build portal -> Light -> Enter
 */
public class GoalPlanner {

    private static GoalPlanner instance;

    private final Map<String, GoalTemplate> templates = new HashMap<>();
    private final Map<String, GoalPlan> activePlans = new ConcurrentHashMap<>();

    private GoalPlanner() {
        registerDefaultTemplates();
    }

    public static GoalPlanner getInstance() {
        if (instance == null) {
            instance = new GoalPlanner();
        }
        return instance;
    }

    private void registerDefaultTemplates() {
        // Goal: Get Diamond Gear
        templates.put("diamond_gear", new GoalTemplate("Get Diamond Gear",
            "Mine diamonds, smelt, craft full diamond armor and tools",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "diamond_ore", "count", 24), "Mine 24 diamond ore"),
                new GoalStep("SmeltModule", Map.of("input", "diamond_ore"), "Smelt diamonds"),
                new GoalStep("CraftModule", Map.of("recipe", "diamond_pickaxe"), "Craft diamond pickaxe"),
                new GoalStep("CraftModule", Map.of("recipe", "diamond_sword"), "Craft diamond sword"),
                new GoalStep("CraftModule", Map.of("recipe", "diamond_helmet"), "Craft diamond helmet"),
                new GoalStep("CraftModule", Map.of("recipe", "diamond_chestplate"), "Craft diamond chestplate"),
                new GoalStep("CraftModule", Map.of("recipe", "diamond_leggings"), "Craft diamond leggings"),
                new GoalStep("CraftModule", Map.of("recipe", "diamond_boots"), "Craft diamond boots")
            )));

        // Goal: Get Netherite Gear
        templates.put("netherite_gear", new GoalTemplate("Get Netherite Gear",
            "Upgrade diamond gear to netherite",
            Arrays.asList(
                new GoalStep("NetherMineModule", Map.of("target", "ancient_debris", "count", 16), "Mine ancient debris"),
                new GoalStep("SmeltModule", Map.of("input", "ancient_debris"), "Smelt netherite scrap"),
                new GoalStep("CraftModule", Map.of("recipe", "netherite_ingot"), "Craft netherite ingots (4 scrap + 4 gold)"),
                new GoalStep("SmithingModule", Map.of("base", "diamond_pickaxe", "addition", "netherite_ingot"), "Upgrade pickaxe"),
                new GoalStep("SmithingModule", Map.of("base", "diamond_sword", "addition", "netherite_ingot"), "Upgrade sword"),
                new GoalStep("SmithingModule", Map.of("base", "diamond_helmet", "addition", "netherite_ingot"), "Upgrade helmet"),
                new GoalStep("SmithingModule", Map.of("base", "diamond_chestplate", "addition", "netherite_ingot"), "Upgrade chestplate"),
                new GoalStep("SmithingModule", Map.of("base", "diamond_leggings", "addition", "netherite_ingot"), "Upgrade leggings"),
                new GoalStep("SmithingModule", Map.of("base", "diamond_boots", "addition", "netherite_ingot"), "Upgrade boots")
            )));

        // Goal: Build Base
        templates.put("build_base", new GoalTemplate("Build Base",
            "Gather materials and build a starter base",
            Arrays.asList(
                new GoalStep("TreeFarmModule", Map.of("count", 200), "Gather 200 logs"),
                new GoalStep("CraftModule", Map.of("recipe", "planks", "count", 800), "Craft planks"),
                new GoalStep("CraftModule", Map.of("recipe", "cobblestone", "count", 500), "Craft cobblestone"),
                new GoalStep("HouseBuilderModule", Map.of("template", "Cottage", "material", "Cobblestone"), "Build cottage"),
                new GoalStep("HouseBuilderModule", Map.of("template", "Wall", "length", 20, "height", 5), "Build perimeter wall"),
                new GoalStep("AutoSorterModule", Map.of("chestCount", 9), "Build storage system")
            )));

        // Goal: Go to Nether
        templates.put("go_nether", new GoalTemplate("Go to Nether",
            "Build and light nether portal",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "obsidian", "count", 14), "Mine 14 obsidian"),
                new GoalStep("PortalBuilderModule", Map.of("type", "Nether Portal"), "Build portal frame"),
                new GoalStep("AutoSorterModule", Map.of("action", "deposit_excess"), "Deposit excess items"),
                new GoalStep("AutoSorterModule", Map.of("action", "withdraw_essentials"), "Withdraw flint & steel, food")
            )));

        // Sprint 3.22 — Expanded library (8 more, total 12)
        templates.put("iron_gear", new GoalTemplate("Iron Gear",
            "Mine iron, smelt and craft full iron armor + tools",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "iron_ore", "count", 48), "Mine iron ore"),
                new GoalStep("SmeltModule", Map.of("input", "iron_ore"), "Smelt iron"),
                new GoalStep("CraftModule", Map.of("recipe", "iron_pickaxe"), "Craft iron pickaxe"),
                new GoalStep("CraftModule", Map.of("recipe", "iron_sword"), "Craft iron sword"),
                new GoalStep("CraftModule", Map.of("recipe", "iron_helmet"), "Helmet"), new GoalStep("CraftModule", Map.of("recipe", "iron_chestplate"), "Chestplate"),
                new GoalStep("CraftModule", Map.of("recipe", "iron_leggings"), "Leggings"), new GoalStep("CraftModule", Map.of("recipe", "iron_boots"), "Boots")
            )));
        templates.put("food_stockpile", new GoalTemplate("Food Stockpile",
            "Hunt/farm and cook food",
            Arrays.asList(
                new GoalStep("CropFarmModule", Map.of("crop", "wheat", "size", "10x10"), "Farm wheat"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_food"), "Collect food"),
                new GoalStep("SmeltModule", Map.of("input", "food"), "Cook food")
            )));
        templates.put("enchant_setup", new GoalTemplate("Enchant Setup",
            "Obsidan + enchanting table + bookshelves",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "obsidian", "count", 10), "Mine obsidian"),
                new GoalStep("AreaMineModule", Map.of("target", "diamond", "count", 4), "Mine diamonds"),
                new GoalStep("CraftModule", Map.of("recipe", "enchanting_table"), "Craft enchanting table"),
                new GoalStep("CraftModule", Map.of("recipe", "bookshelf", "count", 15), "Craft bookshelves"),
                new GoalStep("HouseBuilderModule", Map.of("template", "EnchantRoom"), "Build enchant room")
            )));
        templates.put("potion_brewing", new GoalTemplate("Potion Brewing",
            "Blaze rods + nether wart + brew",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "blaze_rod", "count", 8), "Gather blaze rods"),
                new GoalStep("CropFarmModule", Map.of("crop", "nether_wart"), "Farm nether wart"),
                new GoalStep("CraftModule", Map.of("recipe", "brewing_stand"), "Craft brewing stand"),
                new GoalStep("AutoBrewerModule", Map.of("recipe", "healing"), "Brew potions")
            )));
        templates.put("beacon_construction", new GoalTemplate("Beacon",
            "Wither skulls -> wither -> beacon + pyramid",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "wither_skeleton_skull", "count", 3), "Skulls"),
                new GoalStep("CombatModule", Map.of("target", "wither"), "Fight wither"),
                new GoalStep("CraftModule", Map.of("recipe", "beacon"), "Craft beacon"),
                new GoalStep("HouseBuilderModule", Map.of("template", "BeaconPyramid"), "Build pyramid")
            )));
        templates.put("elytra_acquisition", new GoalTemplate("Elytra",
            "End cities + shulkers",
            Arrays.asList(
                new GoalStep("PortalBuilderModule", Map.of("type", "End Portal"), "Go to End"),
                new GoalStep("AreaMineModule", Map.of("target", "shulker_shell", "count", 4), "Kill shulkers"),
                new GoalStep("AutoSorterModule", Map.of("action", "loot_elytra"), "Loot elytra")
            )));
        templates.put("villager_trading_hall", new GoalTemplate("Trading Hall",
            "Villager trading optimization",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "villager", "count", 6), "Gather villagers"),
                new GoalStep("HouseBuilderModule", Map.of("template", "TradingHall"), "Build stalls"),
                new GoalStep("AutoSorterModule", Map.of("action", "assign_professions"), "Assign professions")
            )));
        templates.put("xp_farm_setup", new GoalTemplate("XP Farm",
            "Spawner farm + kill chamber",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "spawner", "count", 1), "Find spawner"),
                new GoalStep("HouseBuilderModule", Map.of("template", "KillChamber"), "Build chamber"),
                new GoalStep("AutoSorterModule", Map.of("action", "grind_xp"), "Grind XP")
            )));

        // ==================== V3 EXPANSION — 30 additional templates (42 total) ====================

        // Early Game (6 more)
        templates.put("wood_collection", new GoalTemplate("Wood Collection",
            "Gather logs efficiently",
            Arrays.asList(
                new GoalStep("TreeFarmModule", Map.of("target", "oak_log", "count", 64), "Chop 64 oak logs"),
                new GoalStep("CraftModule", Map.of("recipe", "oak_planks", "count", 16), "Craft planks"),
                new GoalStep("CraftModule", Map.of("recipe", "stick", "count", 8), "Craft sticks")
            )));
        templates.put("stone_age", new GoalTemplate("Stone Age",
            "Upgrade to stone tools",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "cobblestone", "count", 32), "Mine cobblestone"),
                new GoalStep("CraftModule", Map.of("recipe", "stone_pickaxe"), "Craft stone pickaxe"),
                new GoalStep("CraftModule", Map.of("recipe", "stone_axe"), "Craft stone axe"),
                new GoalStep("CraftModule", Map.of("recipe", "furnace"), "Craft furnace")
            )));
        templates.put("shelter", new GoalTemplate("Starter Shelter",
            "Build 7x7 starter house",
            Arrays.asList(
                new GoalStep("TreeFarmModule", Map.of("target", "oak_log", "count", 80), "Gather wood"),
                new GoalStep("AreaMineModule", Map.of("target", "cobblestone", "count", 100), "Mine cobble"),
                new GoalStep("CraftModule", Map.of("recipe", "oak_planks", "count", 20), "Craft planks"),
                new GoalStep("HouseBuilderModule", Map.of("template", "StarterHouse", "size", "7x7"), "Build shelter"),
                new GoalStep("CraftModule", Map.of("recipe", "torch", "count", 16), "Craft torches")
            )));
        templates.put("torch_supply", new GoalTemplate("Torch Supply",
            "Coal + sticks for lighting",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "coal", "count", 16), "Mine coal"),
                new GoalStep("TreeFarmModule", Map.of("target", "oak_log", "count", 8), "Gather logs for sticks"),
                new GoalStep("CraftModule", Map.of("recipe", "torch", "count", 64), "Craft 64 torches")
            )));
        templates.put("iron_farm_prep", new GoalTemplate("Iron Farm Prep",
            "Gather villagers + materials for iron farm",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "villager", "count", 3), "Find villagers"),
                new GoalStep("AreaMineModule", Map.of("target", "iron_ingot", "count", 20), "Gather iron for hoppers"),
                new GoalStep("CraftModule", Map.of("recipe", "hoppers", "count", 4), "Craft hoppers"),
                new GoalStep("HouseBuilderModule", Map.of("template", "IronFarmCell"), "Build farm cell"),
                new GoalStep("AutoSorterModule", Map.of("action", "breed_villagers"), "Breed villagers"),
                new GoalStep("AutoSorterModule", Map.of("action", "activate_farm"), "Activate farm")
            )));
        templates.put("basic_enchant", new GoalTemplate("Basic Enchant",
            "Level 30 enchanting setup mini",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "lapis_lazuli", "count", 16), "Mine lapis"),
                new GoalStep("CraftModule", Map.of("recipe", "bookshelf", "count", 15), "Craft bookshelves"),
                new GoalStep("AreaMineModule", Map.of("target", "experience", "count", 30), "Grind to level 30"),
                new GoalStep("CraftModule", Map.of("recipe", "enchanting_table"), "Place enchanting table")
            )));

        // Mid Game expansions (5 more)
        templates.put("nether_ready", new GoalTemplate("Nether Ready",
            "Full prep before nether entry",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "iron_pickaxe"), "Ensure iron pick"),
                new GoalStep("CraftModule", Map.of("recipe", "shield"), "Craft shield"),
                new GoalStep("AreaMineModule", Map.of("target", "obsidian", "count", 14), "Mine obsidian"),
                new GoalStep("CraftModule", Map.of("recipe", "flint_and_steel"), "Craft flint & steel"),
                new GoalStep("CraftModule", Map.of("recipe", "golden_apple"), "Apples for safety"),
                new GoalStep("PortalBuilderModule", Map.of("type", "Nether Portal"), "Build portal"),
                new GoalStep("AutoSorterModule", Map.of("action", "stock_food"), "Stock food")
            )));
        templates.put("fortress_hunt", new GoalTemplate("Fortress Hunt",
            "Find nether fortress and blaze",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "nether_bricks", "count", 1), "Locate fortress"),
                new GoalStep("AreaMineModule", Map.of("target", "blaze_rod", "count", 12), "Kill blazes"),
                new GoalStep("AreaMineModule", Map.of("target", "nether_wart", "count", 16), "Collect nether wart"),
                new GoalStep("CraftModule", Map.of("recipe", "brewing_stand"), "Craft brewing stand")
            )));
        templates.put("blaze_farm", new GoalTemplate("Blaze Farm",
            "Automate blaze rod collection",
            Arrays.asList(
                new GoalStep("HouseBuilderModule", Map.of("template", "BlazeChamber"), "Build blaze chamber"),
                new GoalStep("AutoSorterModule", Map.of("action", "trap_blaze_spawner"), "Trap spawner"),
                new GoalStep("AutoSorterModule", Map.of("action", "grind_blaze"), "Farm blaze rods")
            )));
        templates.put("netherite_scrap", new GoalTemplate("Netherite Scrap",
            "Bed mining for ancient debris",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "bed", "count", 32), "Craft beds"),
                new GoalStep("NetherMineModule", Map.of("target", "ancient_debris", "count", 16), "Bed-mine debris"),
                new GoalStep("SmeltModule", Map.of("input", "ancient_debris"), "Smelt scrap"),
                new GoalStep("CraftModule", Map.of("recipe", "netherite_ingot", "count", 4), "Craft ingots")
            )));
        templates.put("elytra_prep", new GoalTemplate("Elytra Prep",
            "Pre-end gear for elytra run",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "diamond_chestplate"), "Diamond chestplate"),
                new GoalStep("CraftModule", Map.of("recipe", "bow"), "Bow + arrows"),
                new GoalStep("AreaMineModule", Map.of("target", "ender_pearl", "count", 16), "Gather pearls"),
                new GoalStep("AreaMineModule", Map.of("target", "blaze_rod", "count", 8), "Blaze rods"),
                new GoalStep("CraftModule", Map.of("recipe", "ender_eye", "count", 12), "Craft eyes")
            )));

        // Late Game (10)
        templates.put("beacon_pyramid", new GoalTemplate("Beacon Pyramid",
            "Full beacon + iron pyramid 164 blocks",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "iron_block", "count", 164), "Mine iron for pyramid"),
                new GoalStep("CraftModule", Map.of("recipe", "beacon"), "Craft beacon"),
                new GoalStep("HouseBuilderModule", Map.of("template", "BeaconPyramid", "tier", 4), "Build pyramid"),
                new GoalStep("AutoSorterModule", Map.of("action", "place_beacon"), "Place beacon")
            )));
        templates.put("end_raid", new GoalTemplate("End Raid",
            "Kill dragon + loot end city",
            Arrays.asList(
                new GoalStep("PortalBuilderModule", Map.of("type", "End Portal"), "Enter end"),
                new GoalStep("CombatModule", Map.of("target", "ender_dragon"), "Kill dragon"),
                new GoalStep("AreaMineModule", Map.of("target", "shulker_shell", "count", 8), "Loot shells"),
                new GoalStep("AreaMineModule", Map.of("target", "elytra", "count", 1), "Loot elytra"),
                new GoalStep("CraftModule", Map.of("recipe", "shulker_box", "count", 4), "Craft shulkers")
            )));
        templates.put("shulker_farm", new GoalTemplate("Shulker Farm",
            "End shulker duplication farm",
            Arrays.asList(
                new GoalStep("HouseBuilderModule", Map.of("template", "ShulkerFarm"), "Build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "breed_shulkers"), "Duplicate shulkers"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_shells"), "Collect shells")
            )));
        templates.put("iron_farm_full", new GoalTemplate("Iron Farm Full",
            "Full iron farm with 20 villagers",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "villager", "count", 20), "Gather villagers"),
                new GoalStep("HouseBuilderModule", Map.of("template", "IronFarmFull"), "Build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "assign_jobs"), "Assign jobs"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_iron"), "Collect iron")
            )));
        templates.put("gold_farm_nether", new GoalTemplate("Gold Farm Nether",
            "Nether portal gold farm",
            Arrays.asList(
                new GoalStep("HouseBuilderModule", Map.of("template", "GoldFarmPortal"), "Build portal farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "aggro_piglins"), "Aggro piglins"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_gold"), "Collect gold + XP")
            )));
        templates.put("guardian_farm", new GoalTemplate("Guardian Farm",
            "Ocean monument guardian farm",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "guardian", "count", 1), "Locate monument"),
                new GoalStep("HouseBuilderModule", Map.of("template", "GuardianFarmDrain"), "Drain + build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_prismarine"), "Collect drops")
            )));
        templates.put("villager_breeder", new GoalTemplate("Villager Breeder",
            "Infinite villager breeder",
            Arrays.asList(
                new GoalStep("HouseBuilderModule", Map.of("template", "BreederCells"), "Build breeder"),
                new GoalStep("CropFarmModule", Map.of("crop", "carrot", "size", "8x8"), "Food supply"),
                new GoalStep("AutoSorterModule", Map.of("action", "auto_breed"), "Auto breed")
            )));
        templates.put("auto_brewer", new GoalTemplate("Auto Brewer",
            "Full auto brewing hall",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "brewing_stand", "count", 4), "Craft stands"),
                new GoalStep("AreaMineModule", Map.of("target", "nether_wart", "count", 64), "Nether wart stock"),
                new GoalStep("AreaMineModule", Map.of("target", "blaze_rod", "count", 16), "Blaze powder"),
                new GoalStep("HouseBuilderModule", Map.of("template", "Brewery"), "Build brewery")
            )));

        // Mega Builds (8)
        templates.put("auto_smelter_array", new GoalTemplate("Auto Smelter Array",
            "12-furnace auto smelter",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "furnace", "count", 12), "Craft furnaces"),
                new GoalStep("CraftModule", Map.of("recipe", "hoppers", "count", 24), "Craft hoppers"),
                new GoalStep("CraftModule", Map.of("recipe", "chest", "count", 6), "Craft chests"),
                new GoalStep("HouseBuilderModule", Map.of("template", "SmelterArray"), "Build array"),
                new GoalStep("AutoSorterModule", Map.of("action", "wire_redstone"), "Wire hoppers")
            )));
        templates.put("nether_highway", new GoalTemplate("Nether Highway",
            "1000-block nether ice highway",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "obsidian", "count", 20), "Portal obsidian"),
                new GoalStep("AreaMineModule", Map.of("target", "packed_ice", "count", 500), "Mine ice"),
                new GoalStep("HouseBuilderModule", Map.of("template", "NetherHighway", "length", 1000), "Build highway"),
                new GoalStep("CraftModule", Map.of("recipe", "powered_rail", "count", 64), "Optional rails")
            )));
        templates.put("storage_system", new GoalTemplate("Storage System",
            "Auto-sorted warehouse",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "chest", "count", 40), "Craft chests"),
                new GoalStep("CraftModule", Map.of("recipe", "hoppers", "count", 20), "Craft hoppers"),
                new GoalStep("CraftModule", Map.of("recipe", "item_frame", "count", 20), "Item frames"),
                new GoalStep("HouseBuilderModule", Map.of("template", "Warehouse"), "Build warehouse")
            )));
        templates.put("raid_farm", new GoalTemplate("Raid Farm",
            "Stacking raid farm",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "villager", "count", 4), "Villagers"),
                new GoalStep("HouseBuilderModule", Map.of("template", "RaidFarm"), "Build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "trigger_raid"), "Trigger raids"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_totems"), "Collect totems/emeralds")
            )));
        templates.put("conduit_frame", new GoalTemplate("Conduit Frame",
            "Full conduit with prismarine frame",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "prismarine", "count", 64), "Prismarine"),
                new GoalStep("AreaMineModule", Map.of("target", "nautilus_shell", "count", 8), "Nautilus"),
                new GoalStep("AreaMineModule", Map.of("target", "heart_of_the_sea", "count", 1), "Heart"),
                new GoalStep("CraftModule", Map.of("recipe", "conduit"), "Craft conduit"),
                new GoalStep("HouseBuilderModule", Map.of("template", "ConduitFrame"), "Build frame")
            )));
        templates.put("ender_chest_network", new GoalTemplate("Ender Chest Network",
            "Ender chest shulker loader network",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "ender_pearl", "count", 16), "Pearls"),
                new GoalStep("AreaMineModule", Map.of("target", "blaze_rod", "count", 8), "Blaze"),
                new GoalStep("CraftModule", Map.of("recipe", "ender_chest", "count", 4), "Craft ender chests"),
                new GoalStep("HouseBuilderModule", Map.of("template", "EnderNetwork"), "Build network")
            )));
        templates.put("auto_crafter_hall", new GoalTemplate("Auto Crafter Hall",
            "8 crafter auto-crafting hall",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "crafter", "count", 8), "Craft crafters"),
                new GoalStep("CraftModule", Map.of("recipe", "hoppers", "count", 16), "Hoppers"),
                new GoalStep("HouseBuilderModule", Map.of("template", "CrafterHall"), "Build hall"),
                new GoalStep("AutoSorterModule", Map.of("action", "program_recipes"), "Program recipes")
            )));
        templates.put("mega_beacon_network", new GoalTemplate("Mega Beacon Network",
            "4 beacons with full pyramids",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "wither_skeleton_skull", "count", 12), "Wither skulls"),
                new GoalStep("CombatModule", Map.of("target", "wither", "count", 4), "Kill withers"),
                new GoalStep("CraftModule", Map.of("recipe", "beacon", "count", 4), "Craft beacons"),
                new GoalStep("HouseBuilderModule", Map.of("template", "BeaconNetwork"), "Build pyramids")
            )));

        // Specialized (6)
        templates.put("redstone_trap", new GoalTemplate("Redstone Trap",
            "Piston trap for mobs/players",
            Arrays.asList(
                new GoalStep("CraftModule", Map.of("recipe", "piston", "count", 8), "Pistons"),
                new GoalStep("CraftModule", Map.of("recipe", "observer", "count", 4), "Observers"),
                new GoalStep("CraftModule", Map.of("recipe", "tnt", "count", 8), "TNT"),
                new GoalStep("HouseBuilderModule", Map.of("template", "RedstoneTrap"), "Build trap")
            )));
        templates.put("slime_farm", new GoalTemplate("Slime Farm",
            "Slime chunk farm",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "slime_chunk", "count", 1), "Find slime chunk"),
                new GoalStep("HouseBuilderModule", Map.of("template", "SlimeFarm"), "Build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_slime"), "Collect slime")
            )));
        templates.put("witch_farm", new GoalTemplate("Witch Farm",
            "Witch hut perimeter farm",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "witch", "count", 1), "Locate hut"),
                new GoalStep("HouseBuilderModule", Map.of("template", "WitchFarm"), "Build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_witch_drops"), "Collect drops")
            )));
        templates.put("witherskeleton_farm", new GoalTemplate("Wither Skeleton Farm",
            "Fortress wither skeleton farm",
            Arrays.asList(
                new GoalStep("HouseBuilderModule", Map.of("template", "WitherSkullFarm"), "Build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "grind_wither_skeletons"), "Grind skulls")
            )));
        templates.put("trial_chamber_farm", new GoalTemplate("Trial Chamber Farm",
            "Breeze/wind charge farm",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "trial_spawner", "count", 1), "Find chamber"),
                new GoalStep("HouseBuilderModule", Map.of("template", "TrialFarm"), "Build farm"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_trial_keys"), "Collect keys")
            )));
        templates.put("ancient_city_loot", new GoalTemplate("Ancient City Loot",
            "Swift sneak + wardens",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "ancient_city", "count", 1), "Find city"),
                new GoalStep("CraftModule", Map.of("recipe", "wool", "count", 64), "Wool for sneaking"),
                new GoalStep("AutoSorterModule", Map.of("action", "loot_city"), "Loot chests + swift sneak")
            )));

        // ==================== POLISH — 8 additional templates (50 total) ====================
        templates.put("max_enchants", new GoalTemplate("Max Enchants",
            "Full level 30 enchants on diamond gear",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "lapis_lazuli", "count", 64), "Mine lapis"),
                new GoalStep("AreaMineModule", Map.of("target", "experience", "count", 30), "Grind XP 30"),
                new GoalStep("CraftModule", Map.of("recipe", "bookshelf", "count", 15), "Bookshelves"),
                new GoalStep("CraftModule", Map.of("recipe", "anvil", "count", 2), "Anvils for combining"),
                new GoalStep("AutoSorterModule", Map.of("action", "enchant_all"), "Enchant all gear"),
                new GoalStep("AutoSorterModule", Map.of("action", "combine_books"), "Combine via anvil")
            )));
        templates.put("perfect_villager_hall", new GoalTemplate("Perfect Villager Hall",
            "12 villagers with max trades + zombification discounts",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "villager", "count", 12), "Gather villagers"),
                new GoalStep("HouseBuilderModule", Map.of("template", "VillagerHall12"), "Build hall"),
                new GoalStep("AutoSorterModule", Map.of("action", "zombify_cure"), "Discount via zombification"),
                new GoalStep("AutoSorterModule", Map.of("action", "reroll_trades"), "Reroll to mending/protection"),
                new GoalStep("CraftModule", Map.of("recipe", "lectern", "count", 12), "Workstations")
            )));
        templates.put("netherite_beacon_pyramid", new GoalTemplate("Netherite Beacon Pyramid",
            "Full netherite beacon (5904 ingots) — ultimate grind",
            Arrays.asList(
                new GoalStep("NetherMineModule", Map.of("target", "ancient_debris", "count", 5904), "Mine debris for pyramid"),
                new GoalStep("SmeltModule", Map.of("input", "ancient_debris"), "Smelt scrap"),
                new GoalStep("CraftModule", Map.of("recipe", "netherite_block", "count", 164), "Craft blocks"),
                new GoalStep("HouseBuilderModule", Map.of("template", "NetheritePyramid"), "Build pyramid"),
                new GoalStep("CraftModule", Map.of("recipe", "beacon"), "Place beacon")
            )));
        templates.put("dragon_egg_farm", new GoalTemplate("Dragon Egg Collection",
            "Respawn dragon + collect egg",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "ender_pearl", "count", 16), "Pearls"),
                new GoalStep("AreaMineModule", Map.of("target", "ghast_tear", "count", 4), "Ghast tears for crystals"),
                new GoalStep("CraftModule", Map.of("recipe", "end_crystal", "count", 4), "Crystals"),
                new GoalStep("PortalBuilderModule", Map.of("type", "End Portal"), "Respawn dragon"),
                new GoalStep("CombatModule", Map.of("target", "ender_dragon"), "Kill again"),
                new GoalStep("AutoSorterModule", Map.of("action", "collect_egg"), "Collect egg via piston")
            )));
        templates.put("all_advancements", new GoalTemplate("All Advancements",
            "Hunt all 110 advancements",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "advancement", "count", 110), "Track advancements"),
                new GoalStep("AutoSorterModule", Map.of("action", "advancement_hunt"), "Hunt missing"),
                new GoalStep("HouseBuilderModule", Map.of("template", "AdvancementHall"), "Display")
            )));
        templates.put("copper_automation", new GoalTemplate("Copper Automation",
            "Full copper farm + wax + oxidation control",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "copper_ingot", "count", 64), "Mine copper Y=48"),
                new GoalStep("CraftModule", Map.of("recipe", "cut_copper", "count", 16), "Cut copper"),
                new GoalStep("CraftModule", Map.of("recipe", "copper_bulb", "count", 8), "Copper bulbs"),
                new GoalStep("HouseBuilderModule", Map.of("template", "CopperHall"), "Build hall"),
                new GoalStep("AutoSorterModule", Map.of("action", "wax_copper"), "Wax to preserve")
            )));
        templates.put("trial_vault_farm", new GoalTemplate("Trial Vault Farm",
            "Ominous trial spawner vault farming",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "trial_spawner", "count", 4), "Find vaults"),
                new GoalStep("CraftModule", Map.of("recipe", "wind_charge", "count", 64), "Wind charges"),
                new GoalStep("AutoSorterModule", Map.of("action", "farm_trial_keys"), "Farm ominous keys"),
                new GoalStep("AutoSorterModule", Map.of("action", "open_vaults"), "Open vaults for heavy core")
            )));
        templates.put("deep_dark_expedition", new GoalTemplate("Deep Dark Expedition",
            "Ancient city + warden + swift sneak 3",
            Arrays.asList(
                new GoalStep("AreaMineModule", Map.of("target", "sculk_sensor", "count", 4), "Sculk sensors"),
                new GoalStep("CraftModule", Map.of("recipe", "wool", "count", 128), "Wool for silence"),
                new GoalStep("AreaMineModule", Map.of("target", "ancient_city", "count", 1), "Navigate to city"),
                new GoalStep("AutoSorterModule", Map.of("action", "wardens_avoid"), "Avoid wardens"),
                new GoalStep("AutoSorterModule", Map.of("action", "loot_swift_sneak"), "Loot swift sneak 3")
            )));
    }

    // ==================== POLISH — VALIDATION & PROGRESS API ====================

    /** Validate all templates: every moduleName exists, settings keys are plausible */
    public List<String> validateTemplates() {
        List<String> errors = new ArrayList<>();
        for (var entry : templates.entrySet()) {
            String id = entry.getKey();
            GoalTemplate t = entry.getValue();
            if (t.steps.isEmpty()) errors.add(id + ": empty steps");
            for (int i = 0; i < t.steps.size(); i++) {
                GoalStep s = t.steps.get(i);
                if (s.moduleName == null || s.moduleName.isBlank()) errors.add(id + " step " + i + ": blank moduleName");
                if (s.settings == null) errors.add(id + " step " + i + ": null settings");
                // P1 TRUTH: every step name must resolve to a real module or
                // service-action — this is now a hard error, not a warn.
                if (!ModuleNameResolver.isResolvable(s.moduleName)) {
                    errors.add(id + " step " + i + ": unresolvable module name '" + s.moduleName + "'");
                }
            }
        }
        return errors;
    }

    public Set<String> getTemplateIds() { return Collections.unmodifiableSet(templates.keySet()); }

    public GoalTemplate getTemplate(String id) { return templates.get(normalize(id)); }

    private String normalize(String id) {
        if (id == null) return "";
        String s = id.toLowerCase().trim().replace(" ", "_");
        if (s.contains(":")) s = s.substring(s.indexOf(':')+1);
        return s;
    }

    /** Progress across all active + queued plans (for HUD) */
    public double getOverallProgress() {
        if (activePlans.isEmpty() && pendingQueue.isEmpty()) return 0;
        int totalSteps = 0, completed = 0;
        for (GoalPlan p : activePlans.values()) { totalSteps += p.steps.size(); completed += p.currentStep; }
        for (GoalPlan p : pendingQueue) { totalSteps += p.steps.size(); }
        return totalSteps == 0 ? 1.0 : (double) completed / totalSteps;
    }

    public int getActivePlanCount() { return activePlans.size(); }
    public int getQueuedPlanCount() { return pendingQueue.size(); }
    public Collection<GoalPlan> getActivePlans() { return Collections.unmodifiableCollection(activePlans.values()); }

    // Sprint 3.23 — Goal chaining support
    private final Queue<GoalPlan> pendingQueue = new ArrayDeque<>();

    public void queueSequential(List<String> goalIds) {
        for (String id : goalIds) {
            GoalPlan p = plan(id);
            if (p != null) pendingQueue.offer(p);
        }
        if (!pendingQueue.isEmpty() && activePlans.isEmpty()) {
            execute(pendingQueue.poll());
        }
    }

    public void queueConditional(String firstGoal, java.util.function.Supplier<Boolean> condition, String secondGoal) {
        GoalPlan first = plan(firstGoal);
        if (first == null) return;
        // Wrap completion to check condition
        String secondId = secondGoal;
        // Store conditional for later — executed when first completes (checked in advancePlan)
        pendingCondition = condition;
        pendingConditionalGoal = secondId;
        execute(first);
    }

    private java.util.function.Supplier<Boolean> pendingCondition = null;
    private String pendingConditionalGoal = null;

    private void checkChained() {
        if (!pendingQueue.isEmpty() && activePlans.isEmpty()) {
            execute(pendingQueue.poll());
            return;
        }
        if (pendingConditionalGoal != null && pendingCondition != null) {
            try {
                if (pendingCondition.get()) {
                    GoalPlan next = plan(pendingConditionalGoal);
                    if (next != null) execute(next);
                }
            } catch (Exception ignored) {}
            pendingConditionalGoal = null; pendingCondition = null;
        }
    }

    public void queueParallel(List<String> goalIds) {
        for (String id : goalIds) {
            GoalPlan p = plan(id);
            if (p != null) execute(p);
        }
    }

    /** Plan a goal from description or template name */
    public GoalPlan plan(String goalDescription) {
        // Try to match template
        String normalized = goalDescription.toLowerCase().replace(" ", "_");
        GoalTemplate template = templates.get(normalized);
        
        if (template == null) {
            // Try fuzzy match
            for (String key : templates.keySet()) {
                if (normalized.contains(key) || key.contains(normalized)) {
                    template = templates.get(key);
                    break;
                }
            }
        }
        
        if (template == null) {
            // Create dynamic plan from description
            return createDynamicPlan(goalDescription);
        }
        
        return new GoalPlan(template);
    }

    private GoalPlan createDynamicPlan(String description) {
        // Simple keyword-based planning
        List<GoalStep> steps = new ArrayList<>();
        String desc = description.toLowerCase();
        
        if (desc.contains("diamond") || desc.contains("gear")) {
            steps.add(new GoalStep("AreaMineModule", Map.of("target", "diamond_ore", "count", 24), "Mine diamonds"));
            steps.add(new GoalStep("SmeltModule", Map.of("input", "diamond_ore"), "Smelt"));
            steps.add(new GoalStep("CraftModule", Map.of("recipe", "full_diamond_gear"), "Craft gear"));
        }
        if (desc.contains("nether")) {
            steps.add(new GoalStep("AreaMineModule", Map.of("target", "obsidian", "count", 14), "Mine obsidian"));
            steps.add(new GoalStep("PortalBuilderModule", Map.of("type", "Nether Portal"), "Build portal"));
        }
        if (desc.contains("base") || desc.contains("house")) {
            steps.add(new GoalStep("TreeFarmModule", Map.of("count", 200), "Gather wood"));
            steps.add(new GoalStep("HouseBuilderModule", Map.of("template", "Cottage"), "Build house"));
        }
        if (desc.contains("farm")) {
            steps.add(new GoalStep("CropFarmModule", Map.of("crop", "wheat", "size", "10x10"), "Build wheat farm"));
        }
        
        if (steps.isEmpty()) {
            steps.add(new GoalStep("AutoSorterModule", Map.of(), "Organize inventory"));
        }
        
        return new GoalPlan("Dynamic: " + description, "Auto-generated plan", steps);
    }

    /** Execute a goal plan */
    public void execute(GoalPlan plan) {
        if (plan == null || plan.steps.isEmpty()) return;
        
        activePlans.put(plan.id, plan);
        plan.status = GoalPlan.Status.RUNNING;
        VoidClientMod.LOGGER.info("Executing goal plan: " + plan.name);
        
        // Start first step
        advancePlan(plan);
    }

    /** Advance to next step in plan */
    public void advancePlan(GoalPlan plan) {
        if (plan.currentStep >= plan.steps.size()) {
            plan.status = GoalPlan.Status.COMPLETED;
            VoidClientMod.LOGGER.info("Goal plan completed: " + plan.name);
            activePlans.remove(plan.id);
            checkChained();
            return;
        }
        
        GoalStep step = plan.steps.get(plan.currentStep);
        VoidClientMod.LOGGER.info("Executing step " + (plan.currentStep + 1) + "/" + plan.steps.size() + ": " + step.description);

        // P1 TRUTH: resolve through the single ModuleNameResolver — a step
        // maps to a real module OR a service-action. Phantom names can no
        // longer silently skip (the resolver makes every template step do
        // something real or the guard test fails).
        ModuleNameResolver.Resolved resolved = ModuleNameResolver.resolve(step.moduleName);
        if (!resolved.exists()) {
            VoidClientMod.LOGGER.warn("Step name unresolvable (no module, no action): " + step.moduleName);
            plan.currentStep++;
            advancePlan(plan);
            return;
        }
        Module module = resolved.module; // null for service-action steps
        
        // Sprint 3.18: Inventory check before step — insert sub-goals for missing prerequisites
        if (!ensurePrerequisites(plan, step)) {
            // Sub-goals inserted; re-enter advancePlan to handle the newly inserted step
            advancePlan(plan);
            return;
        }

        // Service-action steps execute immediately through the service
        // layer (CrafterService / InventoryManager / ArmorService / …) —
        // no module to enable; completion is checked by output count.
        if (module == null) {
            boolean ok = executeServiceStep(step, resolved.action);
            if (!ok) {
                VoidClientMod.LOGGER.warn("Service step failed: " + step.description);
            }
            scheduleStepCompletion(plan, step);
            return;
        }

        // Apply step settings
        for (var entry : step.settings.entrySet()) {
            var setting = module.getSetting(entry.getKey());
            if (setting != null) {
                try {
                    if (entry.getValue() instanceof Boolean b) setting.setToggle(b);
                    else if (entry.getValue() instanceof Number n) setting.setNumber(n.intValue());
                    else if (entry.getValue() instanceof String s) {
                        String[] options = setting.getDropdownOptions();
                        for (int i = 0; i < options.length; i++) {
                            if (options[i].equalsIgnoreCase(s)) { setting.setDropdownIndex(i); break; }
                        }
                    }
                } catch (Exception e) {
                    VoidClientMod.LOGGER.warn("Failed to apply setting " + entry.getKey(), e);
                }
            }
        }
        
        // Enable module
        module.enable();
        
        // Schedule check for completion
        scheduleStepCompletion(plan, step);
    }

    private void scheduleStepCompletion(GoalPlan plan, GoalStep step) {
        long stepStart = System.currentTimeMillis();
        int timeoutTicks = estimateStepDuration(step);
        long timeoutMs = timeoutTicks * 50L;

        // Poll every 5s (100 ticks) for real completion, with timeout as fallback
        Runnable checker = new Runnable() {
            @Override public void run() {
                if (plan.status != GoalPlan.Status.RUNNING) return;
                if (plan.getCurrentStep() != step) return; // already advanced

                if (isStepComplete(step)) {
                    VoidClientMod.LOGGER.info("Step completed (real check): " + step.description);
                    Module m = ModuleNameResolver.resolveModule(step.moduleName);
                    if (m != null && m.isEnabled()) m.disable();
                    plan.currentStep++;
                    advancePlan(plan);
                    return;
                }

                if (System.currentTimeMillis() - stepStart >= timeoutMs) {
                    FailureType ft = classifyFailure(step);
                    VoidClientMod.LOGGER.warn("Step timed out [" + ft + "]: " + step.description);
                    try {
                        ErrorRecovery.getInstance().recordFailure(step.moduleName, ft.name(), step.description, null);
                        if (ft == FailureType.OUT_OF_RESOURCES) {
                            // Sprint 3.21: insert corrective sub-goal (re-resolve prerequisites)
                            String key = step.settings.containsKey("target") ? String.valueOf(step.settings.get("target"))
                                       : step.settings.containsKey("recipe") ? String.valueOf(step.settings.get("recipe")) : null;
                            if (key != null) {
                                var corr = PrerequisiteResolver.getInstance().resolve(key, 1);
                                if (!corr.steps.isEmpty() && plan.currentStep < plan.steps.size()) {
                                    VoidClientMod.LOGGER.info("Inserting corrective sub-goals for " + ft + ": " + corr.missing);
                                    for (int i = corr.steps.size()-1; i >=0; i--) plan.steps.add(plan.currentStep+1, corr.steps.get(i));
                                }
                            }
                        } else {
                            var mod = ModuleNameResolver.resolveModule(step.moduleName);
                            if (mod != null) ErrorRecovery.getInstance().attemptRecovery(step.moduleName, mod);
                        }
                    } catch (Exception ex) { VoidClientMod.LOGGER.warn("Failure handling failed", ex); }
                    Module m = ModuleNameResolver.resolveModule(step.moduleName);
                    if (m != null && m.isEnabled()) m.disable();
                    plan.currentStep++;
                    advancePlan(plan);
                    return;
                }

                // Re-check in 5 seconds
                TaskScheduler.getInstance().schedule(this, 100);
            }
        };
        TaskScheduler.getInstance().schedule(checker, 100);
    }

    /**
     * P3.5: the shared service-action executor for the honest swarm —
     * same real service calls as executeServiceStep (SMELT needs the
     * step-settings mapping, so swarm steps delegate here).
     */
    public boolean executeServiceStepForSwarm(GoalStep step) {
        ModuleNameResolver.Resolved resolved = ModuleNameResolver.resolve(step.moduleName);
        if (!resolved.isAction()) return false;
        return executeServiceStep(step, resolved.action);
    }

    /**
     * P3.3: execute a service-action step through the real service
     * layer. Each action calls the same implementation the orchestrator's
     * 32-action dispatch uses — no simulation, no fake progress.
     * Returns true when the service reports progress or the action is
     * inherently idempotent (sort passes, equip passes).
     */
    private boolean executeServiceStep(GoalStep step, com.voidclient.core.ModuleNameResolver.ServiceAction action) {
        try {
            switch (action) {
                case EAT -> {
                    var inv = com.voidclient.core.InventoryManager.getInstance();
                    if (inv.hasFood() && inv.swapToFood()) {
                        net.minecraft.client.MinecraftClient.getInstance().options.useKey.setPressed(true);
                        // P1 TRUTH: press needs a release or eating never stops.
                        TaskScheduler.getInstance().schedule(() ->
                            net.minecraft.client.MinecraftClient.getInstance().options.useKey.setPressed(false), 40);
                        return true;
                    }
                    return false;
                }
                case SMELT -> {
                    // P3.3: the REAL smelt path — CrafterService.smelt
                    // consumes raw input + fuel and yields the ingot.
                    String input = step.settings.containsKey("input")
                        ? String.valueOf(step.settings.get("input")) : null;
                    String smeltInput = smeltInputFor(input);
                    if (smeltInput != null) {
                        int count = step.settings.containsKey("count")
                            ? ((Number) step.settings.get("count")).intValue() : 8;
                        return CrafterService.getInstance().smelt(smeltInput, count) > 0;
                    }
                    return false;
                }
                case DEPOSIT, SORT -> {
                    var inv = com.voidclient.core.InventoryManager.getInstance();
                    inv.sortInventory();
                    if (inv.getFreeSlots() < 4) inv.dropJunkItems();
                    return true;
                }
                case EQUIP_ARMOR -> {
                    return ArmorService.equipBestArmor() > 0;
                }
                case FISH -> {
                    return FishService.getInstance().startFishing();
                }
                case COMBAT -> {
                    // The combat service-action enables the real combat
                    // module at the anti-detection cap (same as ENGAGE_TARGET).
                    var m = ModuleManager.getInstance().getModule("Kill Aura");
                    if (m != null && !m.isEnabled()) {
                        m.setPowerLevel(m.getEffectivePowerLevel());
                        m.enable();
                        return true;
                    }
                    return m != null && m.isEnabled();
                }
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("Service step threw: " + e.getMessage());
            return false;
        }
        return false;
    }

    /** Map a smelt step's input to a real smeltable input id (P3.3). */
    private String smeltInputFor(String input) {
        if (input == null) return null;
        String s = input.toLowerCase(java.util.Locale.ROOT);
        if (s.contains("raw_iron") || s.equals("iron")) return "raw_iron";
        if (s.contains("raw_gold") || s.equals("gold")) return "raw_gold";
        if (s.contains("raw_copper") || s.equals("copper")) return "raw_copper";
        if (s.contains("iron_ore")) return "iron_ore";
        if (s.contains("gold_ore")) return "gold_ore";
        if (s.contains("copper_ore")) return "copper_ore";
        if (s.contains("sand") || s.contains("glass")) return "sand";
        if (s.contains("cobblestone")) return "cobblestone";
        if (s.contains("ancient_debris") || s.contains("netherite")) return "ancient_debris";
        if (s.contains("beef")) return "beef";
        if (s.contains("chicken")) return "chicken";
        if (s.contains("porkchop") || s.contains("pork")) return "porkchop";
        if (s.contains("mutton")) return "mutton";
        if (s.contains("diamond")) return null; // diamond ore drops diamonds directly
        return null;
    }

    private boolean isStepComplete(GoalStep step) {
        try {
            String module = step.moduleName;
            Map<String, Object> s = step.settings;

            // Mining / farming with target + count — check inventory has enough
            if (s.containsKey("target") && s.containsKey("count")) {
                String target = String.valueOf(s.get("target")).toLowerCase();
                int need = ((Number) s.get("count")).intValue();
                net.minecraft.item.Item item = resolveItem(target);
                if (item != null) {
                    int have = com.voidclient.core.InventoryManager.getInstance().getItemCount(item);
                    if (have >= need) return true;
                }
                // Also check count of generic blocks like obsidian counted as item
                // Fallback: if module disabled externally, consider done
                var m = ModuleNameResolver.resolveModule(module);
                if (m != null && !m.isEnabled()) return true;
                // Service-action steps complete when the inventory target
                // is met or immediately for pass-style actions (SORT).
                if (m == null && ModuleNameResolver.resolve(module).isAction()) {
                    var action = ModuleNameResolver.resolve(module).action;
                    if (action == com.voidclient.core.ModuleNameResolver.ServiceAction.SORT
                        || action == com.voidclient.core.ModuleNameResolver.ServiceAction.DEPOSIT) return true;
                }
                return false;
            }

            // Craft / smelt / smithing with recipe — check output exists
            if (s.containsKey("recipe") || s.containsKey("base")) {
                String recipe = s.containsKey("recipe") ? String.valueOf(s.get("recipe")) : String.valueOf(s.get("base"));
                net.minecraft.item.Item item = resolveItem(recipe);
                if (item != null) {
                    int have = com.voidclient.core.InventoryManager.getInstance().getItemCount(item);
                    if (have >= 1) return true;
                }
                var m = ModuleNameResolver.resolveModule(module);
                if (m != null && !m.isEnabled()) return true;
                return false;
            }

            // Building steps — check module finished (disabled itself)
            if (module.toLowerCase().contains("build") || module.toLowerCase().contains("house") || module.toLowerCase().contains("portal")) {
                var m = ModuleNameResolver.resolveModule(module);
                return m == null || !m.isEnabled();
            }

            // Generic: if module turned off, step is done
            var m = ModuleNameResolver.resolveModule(module);
            if (m != null && !m.isEnabled()) return true;

        } catch (Exception ignored) {}
        return false;
    }

    private net.minecraft.item.Item resolveItem(String id) {
        try {
            // id like "diamond_ore" or "diamond_pickaxe" — try as item id
            String norm = id.toLowerCase().replace(" ", "_");
            // Try minecraft:item first
            var itemId = net.minecraft.util.Identifier.of("minecraft", norm.replace("_ore", "").replace("minecraft:", ""));
            var reg = net.minecraft.registry.Registries.ITEM;
            if (reg.containsId(itemId)) return reg.get(itemId);
            // Try raw id
            if (norm.contains("diamond")) {
                if (norm.contains("ore")) return net.minecraft.item.Items.DIAMOND;
                if (norm.contains("pickaxe")) return net.minecraft.item.Items.DIAMOND_PICKAXE;
                if (norm.contains("sword")) return net.minecraft.item.Items.DIAMOND_SWORD;
                if (norm.contains("helmet")) return net.minecraft.item.Items.DIAMOND_HELMET;
                if (norm.contains("chestplate")) return net.minecraft.item.Items.DIAMOND_CHESTPLATE;
                if (norm.contains("leggings")) return net.minecraft.item.Items.DIAMOND_LEGGINGS;
                if (norm.contains("boots")) return net.minecraft.item.Items.DIAMOND_BOOTS;
            }
            if (norm.contains("ancient_debris")) return net.minecraft.item.Items.ANCIENT_DEBRIS;
            if (norm.contains("obsidian")) return net.minecraft.item.Items.OBSIDIAN;
            if (norm.contains("netherite_ingot")) return net.minecraft.item.Items.NETHERITE_INGOT;
            if (norm.contains("iron_ingot")) return net.minecraft.item.Items.IRON_INGOT;
            if (norm.contains("log")) return net.minecraft.item.Items.OAK_LOG;
            if (norm.contains("planks")) return net.minecraft.item.Items.OAK_PLANKS;
        } catch (Exception ignored) {}
        return null;
    }

    private boolean ensurePrerequisites(GoalPlan plan, GoalStep step) {
        try {
            // Only for crafting/smithing steps that have a recipe target
            String recipe = null;
            int count = 1;
            if (step.settings.containsKey("recipe")) recipe = String.valueOf(step.settings.get("recipe"));
            else if (step.settings.containsKey("base")) recipe = String.valueOf(step.settings.get("base"));
            if (recipe == null) return true;

            if (step.settings.containsKey("count") && step.settings.get("count") instanceof Number n) count = n.intValue();

            var resolved = PrerequisiteResolver.getInstance().resolve(recipe, count);
            if (resolved.missing.isEmpty()) return true;

            // If the only missing is the target itself (nothing to craft yet), don't inject
            if (resolved.missing.size() == 1 && resolved.missing.containsKey(recipe.toLowerCase().replace(":", "_").replace("minecraft:", ""))) {
                return true;
            }

            // Don't inject if these sub-goals would duplicate current plan steps
            if (resolved.steps.isEmpty()) return true;

            // Inject prerequisite steps right before current step (avoid infinite loop by marking)
            // Use a simple guard: if we already injected for this step id, skip
            String marker = recipe + "@" + plan.currentStep;
            if (plan.injectedMarkers.contains(marker)) return true;
            plan.injectedMarkers.add(marker);

            VoidClientMod.LOGGER.info("Injecting " + resolved.steps.size() + " prerequisite steps for " + recipe + ": " + resolved.missing);
            // Insert in reverse so first prerequisite executes next
            for (int i = resolved.steps.size() - 1; i >= 0; i--) {
                plan.steps.add(plan.currentStep, resolved.steps.get(i));
            }
            return false; // caller should re-advance to new head
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("ensurePrerequisites failed", e);
            return true;
        }
    }

    private int estimateStepDuration(GoalStep step) {
        // Estimate in ticks (20 ticks = 1 second)
        String module = step.moduleName.toLowerCase();
        if (module.contains("mine") || module.contains("farm")) return 20 * 60 * 5; // 5 minutes
        if (module.contains("craft") || module.contains("smelt")) return 20 * 30; // 30 seconds
        if (module.contains("build") || module.contains("house")) return 20 * 60 * 2; // 2 minutes
        if (module.contains("portal")) return 20 * 30; // 30 seconds
        return 20 * 60; // 1 minute default
    }

    // Sprint 3.20 — Failure classification
    public enum FailureType { OUT_OF_RESOURCES, PATH_BLOCKED, PLAYER_DIED, MODULE_CRASHED, TIMEOUT, WRONG_LOCATION, UNKNOWN }
    private FailureType classifyFailure(GoalStep step) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.player == null || !mc.player.isAlive()) return FailureType.PLAYER_DIED;
            if (step.settings.containsKey("target") || step.settings.containsKey("recipe")) {
                String key = String.valueOf(step.settings.getOrDefault("target", step.settings.get("recipe"))).toLowerCase();
                var item = resolveItem(key);
                if (item != null && com.voidclient.core.InventoryManager.getInstance().getItemCount(item) == 0
                    && step.moduleName.toLowerCase().contains("craft")) return FailureType.OUT_OF_RESOURCES;
            }
            var mod = ModuleNameResolver.resolveModule(step.moduleName);
            if (mod != null && !mod.isEnabled()) return FailureType.MODULE_CRASHED;
            if (mc.world != null && !mc.world.isChunkLoaded(mc.player.getBlockPos())) return FailureType.WRONG_LOCATION;
        } catch (Exception ignored) {}
        return FailureType.TIMEOUT;
    }

    // --- Data Classes ---

    public static class GoalTemplate {
        public final String name;
        public final String description;
        public final List<GoalStep> steps;

        public GoalTemplate(String name, String description, List<GoalStep> steps) {
            this.name = name;
            this.description = description;
            this.steps = steps;
        }
    }

    public static class GoalPlan {
        public final String id = UUID.randomUUID().toString().substring(0, 8);
        public final String name;
        public final String description;
        public final List<GoalStep> steps;
        public int currentStep = 0;
        public Status status = Status.PENDING;
        public long startTime = System.currentTimeMillis();
        public final Set<String> injectedMarkers = new HashSet<>();

        public GoalPlan(GoalTemplate template) {
            this.name = template.name;
            this.description = template.description;
            this.steps = new ArrayList<>(template.steps);
        }

        public GoalPlan(String name, String description, List<GoalStep> steps) {
            this.name = name;
            this.description = description;
            this.steps = steps;
        }

        public enum Status { PENDING, RUNNING, COMPLETED, FAILED, PAUSED }

        public double getProgress() {
            if (steps.isEmpty()) return 1.0;
            return (double) currentStep / steps.size();
        }

        public GoalStep getCurrentStep() {
            if (currentStep < steps.size()) return steps.get(currentStep);
            return null;
        }
    }

    public static class GoalStep {
        public final String moduleName;
        public final Map<String, Object> settings;
        public final String description;

        public GoalStep(String moduleName, Map<String, Object> settings, String description) {
            this.moduleName = moduleName;
            this.settings = settings;
            this.description = description;
        }
    }
}