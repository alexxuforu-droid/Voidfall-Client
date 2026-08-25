package com.voidclient.module;

import com.voidclient.VoidClientMod;
import com.voidclient.module.farming.*;
import com.voidclient.module.combat.*;
import com.voidclient.module.mining.*;
import com.voidclient.module.gathering.*;
import com.voidclient.module.crafting.*;
import com.voidclient.module.travel.*;
import com.voidclient.module.utility.*;
import com.voidclient.module.building.*;
import com.voidclient.module.storage.*;
import com.voidclient.module.safety.*;
import com.voidclient.visual.*;

import java.util.*;
import java.util.stream.Collectors;

public class ModuleManager {
    
    private static ModuleManager instance;
    
    private List<Module> modules;
    private Map<ModuleCategory, List<Module>> modulesByCategory;
    private List<Module> activeModules;
    
    private ModuleManager() {
        modules = new ArrayList<>();
        modulesByCategory = new HashMap<>();
        activeModules = new ArrayList<>();
        
        registerModules();
    }
    
    public static ModuleManager getInstance() {
        if (instance == null) {
            instance = new ModuleManager();
        }
        return instance;
    }
    
    private void registerModules() {
        // Farming
        register(new CropFarmModule());
        register(new TreeFarmModule());
        register(new AnimalFarmModule());
        register(new NetherWartModule());
        register(new MushroomModule());
        register(new SugarCaneModule());
        register(new CactusModule());
        register(new SeaPickleModule());
        register(new CocoaModule());
        register(new MelonPumpkinModule());
        register(new CropRotationModule());
        register(new AutoFertilizeModule());
        register(new WaterSystemModule());
        register(new FarmMonitorModule());
        register(new VillagerBreederModule());
        register(new InfiniteFarmsModule());
        // Sprint 5C — Farming V3
        register(new CropAnalyzerModule());
        register(new PotionDispenserModule());
        register(new RaidFarmModule());
        register(new GoldFarmModule());
        register(new EndermanXPFarmModule());
        register(new KelpFarmModule());
        // PH7 Farming 2.0
        register(new BerryFarmModule());
        register(new MushroomFarmModule());
        register(new FlowerFarmModule());
        register(new NetherWartFarmModule());
        register(new ComposterModule());
        // PH7 Farming 2.0 remaining
        register(new AutoFishModule());
        register(new BeeFarmModule());
        register(new AnimalBreedModule());
        register(new VillagerTradeModule());
        
        // Combat — V3 expanded 16 new modules
        register(new MobGrinderModule());
        register(new SpawnerFarmModule());
        register(new EndermanFarmModule());
        register(new GuardianFarmModule());
        register(new WitherSkelModule());
        register(new SlimeFarmModule());
        register(new BlazeFarmModule());
        register(new WitchFarmModule());
        register(new PiglinBarterModule());
        register(new MobSweepModule());
        register(new CrystalPvPModule());
        // Sprint 5A — PvP suite
        register(new ScaffoldPvPModule());
        register(new ComboSystemModule());
        register(new BowAimbotModule());
        register(new AimAssistModule());
        register(new SurroundModule());
        register(new AutoTrapModule());
        register(new HitSelectModule());
        register(new VelocityModule());
        register(new ReachModule());
        register(new AutoCrystalModule());
        register(new ShieldBreakerModule());
        register(new BowSpamModule());
        register(new PearlPhaseModule());
        register(new SwordSwapModule());
        register(new CriticalsModule());
        register(new AntiCrystalModule());
        
        // Mining — V3 expanded
        register(new AreaMineModule());
        register(new StripMineModule());
        register(new QuarryModule());
        register(new BranchMineModule());
        register(new UnderwaterMineModule());
        register(new NetherMineModule());
        register(new TNTQuarryModule());
        register(new VeinMinerModule());

        register(new NetheriteHunterModule());
        register(new DeepslateMiningModule());
        register(new OreAlertModule());
        register(new MiningRoutePlannerModule());
        register(new AutoTradeModule());
        register(new TunnelBoreModule());
        // PH7 Mining 2.0
        register(new AutoMinerModule());
        register(new OreMinerModule());
        register(new BedrockBreakerModule());
        register(new SandMinerModule());
        register(new ObsidianFarmModule());
        
        // Gathering
        register(new WoodcutModule());
        register(new FishModule());
        register(new ClayModule());
        register(new SandModule());
        register(new MossModule());
        register(new AmethystModule());
        
        // Crafting
        register(new SmeltModule());
        register(new CookModule());
        register(new CraftModule());
        register(new BrewModule());
        register(new AutoBrewerModule());
        register(new EnchantModule());
        register(new AnvilModule());
        register(new SmithingModule());
        register(new LoomModule());
        
        // Travel — V3 expanded
        register(new GotoModule());
        register(new ElytraModule());
        register(new BoatModule());
        register(new PortalModule());
        register(new HorseModule());
        register(new IceBoatModule());
        register(new ElytraRouteModule());
        register(new WaterElevatorModule());
        register(new ScaffoldWalkModule());
        register(new NetherHubModule());
        register(new PearlClipModule());
        register(new SpeedWalkModule());
        register(new AutoShieldModule());
        register(new AutoBowModule());
        register(new AutoTridentModule());
        register(new AutoBucketModule());
        register(new AutoPearlModule());
        // PH7 Travel/Storage 2.0
        register(new ElytraNavModule());
        register(new BoatFlyModule());
        register(new SpiderModule());
        register(new SafeWalkModule());
        register(new AutoArmorModule());
        register(new AutoEatModule());
        
        // Utility - Block placement (simplified)
        register(new AutoPlaceModule());
        
        // Storage
        register(new SortInventoryModule());
        register(new SortChestModule());
        register(new DepositModule());
        register(new WithdrawModule());
        register(new ShulkerLoadModule());
        register(new ShulkerUnloadModule());
        register(new EnderChestManagerModule());
        register(new AutoSorterModule());
        // Sprint 5C — Storage V3
        register(new ItemFilterModule());
        register(new BulkTransportModule());
        register(new StorageMonitorModule());
        // PH7 Storage 2.0
        register(new InventorySortModule());
        register(new AutoDropModule());
        
        // Building
        register(new AutoBuildModule());
        register(new WallModule());
        register(new HouseModule());
        register(new HouseBuilderModule());
        register(new BlueprintBuilderModule());
        register(new StaircaseBuilderModule());
        register(new WallBuilderModule());
        register(new FenceBuilderModule());
        register(new RoadBuilderModule());
        register(new PortalBuilderModule());
        register(new TowerModule());
        register(new BridgeModule());
        // Sprint 5C — Building V3
        register(new TerraformingModule());
        register(new CannonBuilderModule());
        register(new AutoRoofModule());
        // PH7 Building 2.0
        register(new CopyPasteModule());
        register(new FloorPlannerModule());
        register(new RoofBuilderModule());
        register(new StaircaseModule());
        register(new SchematicModule());
        
        // Safety
        register(new EmergencyStopModule());
        register(new AutoTotemModule());
        register(new AutoGappleModule());
        register(new SafeSpotModule());
        // Phase 2 E4 — Silent Aura (tick-perfect, raytrace, silent rot)
        register(new com.voidclient.module.combat.SilentAuraModule());

        // Visual
        register(new ESPModule());
        register(new com.voidclient.module.visual.ZoomModule());
        register(new com.voidclient.module.visual.FullbrightV2Module());
        register(new com.voidclient.module.visual.FreeCamModule());
        register(new StructureRecognitionModule());
        
        VoidClientMod.LOGGER.info("Registered " + modules.size() + " modules");
    }
    
    private void register(Module module) {
        modules.add(module);
        
        modulesByCategory.computeIfAbsent(module.getCategory(), k -> new ArrayList<>()).add(module);
    }
    
    public void tick() {
        for (Module module : modules) {
            if (module.isEnabled() && !module.isPaused()) {
                module.tick();
            }
        }
    }
    
    // Module control
    public void enableModule(String name) {
        Module module = getModule(name);
        if (module != null) {
            module.enable();
            updateActiveModules();
        }
    }
    
    public void disableModule(String name) {
        Module module = getModule(name);
        if (module != null) {
            module.disable();
            updateActiveModules();
        }
    }
    
    public void toggleModule(String name) {
        Module module = getModule(name);
        if (module != null) {
            module.toggle();
            updateActiveModules();
        }
    }
    
    // Stop all
    public void stopAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                module.disable();
            }
        }
        updateActiveModules();
        VoidClientMod.LOGGER.info("All modules stopped");
    }
    
    // Pause/Resume all
    public void togglePause() {
        boolean anyRunning = modules.stream().anyMatch(Module::isEnabled);
        
        if (anyRunning) {
            for (Module module : modules) {
                if (module.isEnabled()) {
                    module.pause();
                }
            }
            VoidClientMod.LOGGER.info("All modules paused");
        } else {
            for (Module module : modules) {
                if (module.isEnabled()) {
                    module.resume();
                }
            }
            VoidClientMod.LOGGER.info("All modules resumed");
        }
    }
    
    public void pauseAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                module.pause();
            }
        }
    }
    
    public void resumeAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                module.resume();
            }
        }
    }
    
    // Getters
    public Module getModule(String name) {
        return modules.stream()
            .filter(m -> m.getName().equalsIgnoreCase(name))
            .findFirst()
            .orElse(null);
    }
    
    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }
    
    public List<Module> getModulesByCategory(ModuleCategory category) {
        return modulesByCategory.getOrDefault(category, new ArrayList<>());
    }
    
    public List<Module> getActiveModules() {
        updateActiveModules();
        return Collections.unmodifiableList(activeModules);
    }
    
    private void updateActiveModules() {
        activeModules = modules.stream()
            .filter(Module::isEnabled)
            .collect(Collectors.toList());
    }
    
    public int getActiveCount() {
        return (int) modules.stream().filter(Module::isEnabled).count();
    }
    
    public int getPausedCount() {
        return (int) modules.stream().filter(m -> m.isEnabled() && m.isPaused()).count();
    }
}
