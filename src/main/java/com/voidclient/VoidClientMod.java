package com.voidclient;

import com.voidclient.ai.AIDecisionEngine;
import com.voidclient.ai.GoalPlanner;
import com.voidclient.ai.ResourceTracker;
import com.voidclient.ai.EfficiencyAnalyzer;
import com.voidclient.ai.PatternLearner;
import com.voidclient.ai.WorldUnderstanding;
import com.voidclient.ai.ScheduleSystem;
import com.voidclient.ai.PipelineSystem;
import com.voidclient.ai.ErrorRecovery;
import com.voidclient.ai.ModuleStateMachine;
import com.voidclient.ai.LLMManager;
import com.voidclient.ai.SwarmCoordinator;
import com.voidclient.ai.SwarmTaskDistributor;
import com.voidclient.ai.SwarmMemory;
import com.voidclient.ai.SwarmComms;
import com.voidclient.ai.ModelQualityGate;
import com.voidclient.command.VoidCommand;
import com.voidclient.config.VoidConfig;
import com.voidclient.module.ModuleManager;
import com.voidclient.safety.SafetySystem;
import com.voidclient.safety.FallClutch;
import com.voidclient.safety.ConnectionWatch;
import com.voidclient.safety.AntiStuck;
import com.voidclient.core.AlertSystem;
import com.voidclient.core.MacroSystem;
import com.voidclient.core.AutomationEngine;
import com.voidclient.core.HumanLikeMovement;
import com.voidclient.core.HotkeyManager;
import com.voidclient.core.TaskChainEngine;
import com.voidclient.core.ConditionalTriggerEngine;
import com.voidclient.core.PathFinder;
import com.voidclient.core.PlayerController;
import com.voidclient.core.ToolManager;
import com.voidclient.stats.Statistics;
import com.voidclient.notification.NotificationManager;
import com.voidclient.preset.PresetManager;
import com.voidclient.ui.VoidUI;
import com.voidclient.ui.HudOverlay;
import com.voidclient.ui.BrowserOverlay;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.visual.ESPModule;
import com.voidclient.visual.render.ESPRenderer;
import com.voidclient.visual.render.RenderOptimizer;
import com.voidclient.multiplayer.PacketOptimizer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VoidClientMod implements ClientModInitializer {
    public static final String MOD_ID = "voidclient";
    // SILK_LACQUER Wave 0 (TRUTH): read from fabric.mod.json at class-init
    // (injected by processResources from gradle.properties) — never a
    // hand-copied string that rots between releases.
    public static final String VERSION = resolveVersion();
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static String resolveVersion() {
        try {
            return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");
        } catch (Throwable t) {
            return "dev";
        }
    }

    private static VoidClientMod INSTANCE;
    
    private KeyBinding quickStartKey;
    private KeyBinding emergencyStopKey;
    private KeyBinding pauseKey;
    private KeyBinding toggleHudKey;
    private KeyBinding paletteKey;
    private KeyBinding toggleBrowserKey;
    private KeyBinding closeBrowserKey;
    private KeyBinding qualityModeKey;
    private KeyBinding aiChatKey;
    private KeyBinding keybindHelpKey;
    
    private VoidConfig config;
    private ModuleManager moduleManager;
    private SafetySystem safetySystem;
    private AutomationEngine automationEngine;
    
    private boolean enabled = true;
    private long startTime;
    
    @Override
    public void onInitializeClient() {
        INSTANCE = this;
        startTime = System.currentTimeMillis();
        LOGGER.info("Initializing Voidfall v" + VERSION + "...");
        // Brutal genocide: wrap every init in try-catch so one failing system doesn't crash whole mod (Knot error recovery)
        try { config = VoidConfig.load(); } catch (Exception e) { LOGGER.error("Config load failed, using defaults", e); config = VoidConfig.getInstance(); }
        try { VoidRender.setReducedMotion(config.visuals != null && config.visuals.reducedMotion); }
        catch (Exception e) { LOGGER.warn("Visual preferences unavailable; using full motion", e); }
        try { safetySystem = new SafetySystem(); } catch (Exception e) { LOGGER.error("SafetySystem init failed", e); safetySystem = null; }
        try { moduleManager = ModuleManager.getInstance(); } catch (Exception e) { LOGGER.error("ModuleManager failed", e); moduleManager = null; }
        try { automationEngine = AutomationEngine.getInstance(); } catch (Exception e) { LOGGER.error("AutomationEngine failed", e); }
        // Other systems — each guarded
        // GLASS_MARROW Vein 1 (WHISPER): the four file-IO-bound inits
        // (Statistics / PresetManager / MacroSystem / HotkeyManager each
        // read a JSON from disk) run in parallel on a 4-worker pool and join
        // before anything that depends on them. Everything else stays
        // sequential — Fabric init is single-threaded and most singletons
        // here assume ordered construction.
        java.util.concurrent.CountDownLatch ioLatch = new java.util.concurrent.CountDownLatch(4);
        java.util.concurrent.ExecutorService ioPool =
            java.util.concurrent.Executors.newFixedThreadPool(4, r -> {
                Thread t = new Thread(r, "Voidfall-ColdStart-IO");
                t.setDaemon(true);
                return t;
            });
        try {
            ioPool.execute(() -> { try { Statistics.getInstance(); } catch (Exception e) { LOGGER.error("Statistics failed", e); } finally { ioLatch.countDown(); } });
            ioPool.execute(() -> { try { PresetManager.getInstance(); } catch (Exception e) { LOGGER.error("PresetManager failed", e); } finally { ioLatch.countDown(); } });
            ioPool.execute(() -> { try { MacroSystem.getInstance(); } catch (Exception e) { LOGGER.error("MacroSystem failed", e); } finally { ioLatch.countDown(); } });
            ioPool.execute(() -> { try { HotkeyManager.getInstance().loadFromConfig(); } catch (Exception e) { LOGGER.error("HotkeyManager failed", e); } finally { ioLatch.countDown(); } });
        } finally {
            ioPool.shutdown();
        }
        try { ioLatch.await(5, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
        try { com.voidclient.integration.IntegrationManager.getInstance().detectModpacks(); }
        catch (Exception e) { LOGGER.error("IntegrationManager failed", e); }
        try { NotificationManager.getInstance(); } catch (Exception e) { LOGGER.error("NotificationManager failed", e); }
        try { HudOverlay.getInstance(); } catch (Exception e) { LOGGER.error("HudOverlay failed", e); }
        try { ToolManager.getInstance(); } catch (Exception e) { LOGGER.error("ToolManager failed", e); }
        try { HumanLikeMovement.getInstance(); } catch (Exception e) { LOGGER.error("HumanLikeMovement failed", e); }
        try { FallClutch.getInstance(); } catch (Exception e) { LOGGER.error("FallClutch failed", e); }
        try { AlertSystem.getInstance(); } catch (Exception e) { LOGGER.error("AlertSystem failed", e); }
        // OBSIDIAN_HAND Wave 3 (ECHO): audibility preferences (volume + per-type
        // mute flags) live in voidclient/preferences.json and apply on boot.
        try { com.voidclient.ui.sound.SoundPreferences prefs = com.voidclient.ui.sound.SoundPreferences.load();
            prefs.apply();
        } catch (Exception e) { LOGGER.warn("SoundPreferences load failed; using defaults", e); }
        // GLASS_MARROW Vein 3 (HOLLOW): restore the autosaved blueprint undo
        // stack so a mid-build stop/crash doesn't wipe undo history.
        try { com.voidclient.ai.BlueprintPlacer.getInstance().restoreUndoStack(); }
        catch (Exception e) { LOGGER.warn("Blueprint undo restore failed", e); }
        try { HudOverlay.getInstance().loadPositions(); } catch (Exception e) { LOGGER.error("HudOverlay loadPositions failed", e); }
        // Phase 3: AI Systems — each guarded, start() last
        try { AIDecisionEngine.getInstance().start(); } catch (Exception e) { LOGGER.error("AIDecisionEngine failed", e); }
        // P2.3 (ONE BRAIN): export the tier table — the single source the
        // launcher reads (embedded fallback), so both surfaces agree.
        try { ModelQualityGate.exportTiersJson(); } catch (Exception e) { LOGGER.error("tiers.json export failed", e); }
        try { LLMManager.getInstance().initialize(); } catch (Exception e) { LOGGER.error("LLMManager failed", e); }
        try { GoalPlanner.getInstance(); } catch (Exception e) { LOGGER.error("GoalPlanner failed", e); }
        try { ResourceTracker.getInstance(); } catch (Exception e) { LOGGER.error("ResourceTracker failed", e); }
        try { EfficiencyAnalyzer.getInstance(); } catch (Exception e) { LOGGER.error("EfficiencyAnalyzer failed", e); }
        try { PatternLearner.getInstance(); } catch (Exception e) { LOGGER.error("PatternLearner failed", e); }
        try { WorldUnderstanding.getInstance(); } catch (Exception e) { LOGGER.error("WorldUnderstanding failed", e); }
        try { ScheduleSystem.getInstance(); } catch (Exception e) { LOGGER.error("ScheduleSystem failed", e); }
        try { PipelineSystem.getInstance(); } catch (Exception e) { LOGGER.error("PipelineSystem failed", e); }
        try { ErrorRecovery.getInstance(); } catch (Exception e) { LOGGER.error("ErrorRecovery failed", e); }
        try { ModuleStateMachine.getInstance(); } catch (Exception e) { LOGGER.error("ModuleStateMachine failed", e); }
        try { PipelineSystem.getInstance().createMiningPipeline(); } catch (Exception e) { LOGGER.error("Mining pipeline failed", e); }
        try { PipelineSystem.getInstance().createFarmingPipeline(); } catch (Exception e) { LOGGER.error("Farming pipeline failed", e); }
        // Phase 4C: Swarm Coordination
        try { SwarmCoordinator.getInstance().initialize(); } catch (Exception e) { LOGGER.error("SwarmCoordinator failed", e); }
        try { SwarmTaskDistributor.getInstance(); } catch (Exception e) { LOGGER.error("SwarmTaskDistributor failed", e); }
        try { SwarmMemory.getInstance(); } catch (Exception e) { LOGGER.error("SwarmMemory failed", e); }
        try { SwarmComms.getInstance(); } catch (Exception e) { LOGGER.error("SwarmComms failed", e); }
        // Phase 10: Performance 2.0
        try { RenderOptimizer.getInstance(); } catch (Exception e) { LOGGER.error("RenderOptimizer failed", e); }
        try { PacketOptimizer.getInstance(); } catch (Exception e) { LOGGER.error("PacketOptimizer failed", e); }
        try { registerKeybinds(); } catch (Exception e) { LOGGER.error("Keybinds failed", e); }
        try { registerEvents(); } catch (Exception e) { LOGGER.error("Events failed", e); }
        try { registerCommands(); } catch (Exception e) { LOGGER.error("Commands failed", e); }
        try { ConnectionWatch.register(); } catch (Exception e) { LOGGER.error("ConnectionWatch failed", e); }
        try { registerShutdownHook(); } catch (Exception e) { LOGGER.error("ShutdownHook failed", e); }
        LOGGER.info("Voidfall v" + VERSION + " initialized! " + (moduleManager != null ? moduleManager.getModules().size() : 0) + " modules registered");
    }
    
    private void registerKeybinds() {
        quickStartKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.quickstart", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.voidclient"));
        emergencyStopKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.emergencystop", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "category.voidclient"));
        pauseKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.pause", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_P, "category.voidclient"));
        toggleHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.togglehud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.voidclient"));
        paletteKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.palette", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O, "category.voidclient"));
        // Browser hotkeys
        toggleBrowserKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.togglebrowser", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.voidclient"));
        closeBrowserKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.closebrowser", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, "category.voidclient"));
        qualityModeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.qualitymode", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.voidclient"));
        // AI chat overlay
        aiChatKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.aichat", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, "category.voidclient"));
        keybindHelpKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voidclient.keybindhelp", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F1, "category.voidclient"));
    }
    
    private void registerEvents() {
        // World render hook — this is what actually draws ESP boxes/tracers in the world.
        // Without this, ESPRenderer.render() is never called (Sprint 1 fix).
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.world == null) return;

            ESPModule esp = (ESPModule) moduleManager.getModule("ESP");
            if (esp == null || !esp.isEnabled()) return;

            ESPRenderer.getInstance().render(
                null, // DrawContext is HUD-only; world overlays don't use it
                context.matrixStack(),
                context.consumers(),
                context.camera(),
                context.tickCounter().getTickDelta(false)
            );
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) return;

            // OBSIDIAN_HAND Wave 4 (FORK): first-time onboarding tour. Fires
            // exactly once after the player joins a world; .onboarded marker
            // prevents repeat on subsequent launches.
            tryFireOnboarding(client);

            // GLASS_MARROW Vein 6 (RIBBON): tick-time sampling + the periodic
            // heartbeat flush (every 1200 ticks = once a minute). Both no-op
            // unless telemetry was enabled.
            if (com.voidclient.telemetry.Telemetry.isEnabled()) {
                long t0 = System.nanoTime();
                // (the tick body below is what we're sampling, so we record
                // the previous tick's cost — cheaper than two hooks)
                if (lastTickNanos > 0) {
                    com.voidclient.telemetry.Telemetry.recordTickNanos(lastTickNanos);
                }
                lastTickNanos = Math.max(0, System.nanoTime() - t0);
                if (++telemetryHeartbeat >= 1200) {
                    telemetryHeartbeat = 0;
                    com.voidclient.telemetry.Telemetry.flushHeartbeat();
                }
            }

            // BLACK_MILK Feature 3 (COMPASS): first-spawn assistant.
            // Singleplayer/LAN only per the plan's single-player policy.
            try {
                if (com.voidclient.core.SafetyContext.isLocal()) {
                    if (!compassArmedForWorld) {
                        // One auto-arm per world join; the Compass
                        // self-deactivates via timeout or the biome quota.
                        compassArmedForWorld = true;
                        com.voidclient.feature.compass.Compass.activate();
                    }
                    if (com.voidclient.feature.compass.Compass.isActive()) {
                        com.voidclient.feature.compass.Compass.tick(client);
                    }
                } else {
                    compassArmedForWorld = false; // reset for the next world
                }
            } catch (Exception ignored) {}

            // BLACK_MILK Feature 4 (DREAM CATCHER): poll the sleep-state
            // transition — isSleeping() edge detection, no mixin needed.
            // While asleep, ambient world events are journaled by the
            // listeners below; on wake the AI (or the template) narrates.
            try {
                boolean sleeping = client.player.isSleeping();
                if (sleeping && !wasSleepingLastTick) {
                    com.voidclient.feature.dreamcatcher.SleepJournal.noteSleepStart();
                } else if (!sleeping && wasSleepingLastTick && dreamFeatureOn) {
                    com.voidclient.feature.dreamcatcher.DreamGenerator.onWake();
                }
                wasSleepingLastTick = sleeping;
            } catch (Exception ignored) {}

            // DREAM CATCHER ambient journaling: nearby sounds + interactions
            // while asleep (mob noises, chest opens) — sampled cheaply.
            try {
                if (com.voidclient.feature.dreamcatcher.SleepJournal.isAsleep() && dreamFeatureOn) {
                    journalAmbience(client);
                }
            } catch (Exception ignored) {}

            // BLACK_MILK Feature 7 (CARTOGRAPHER): sample loaded chunks
            // around the player once per second. Read-only; capped.
            try {
                com.voidclient.feature.cartographer.Cartographer.tick(client);
            } catch (Exception ignored) {}

            // P6.1: the auto-QA harness — armed via the launcher's
            // qa.autoTestOnLaunch marker, runs selftest + moduletest once
            // on world join and writes the consolidated qa-report.json.
            try {
                var qa = com.voidclient.quality.QaHarness.getInstance();
                qa.onWorldJoin();
                qa.tick();
            } catch (Exception ignored) {}

            // 6.0.0: the Combat Proving Ground's scenario driver
            // (player-invoked only; hard-gated singleplayer+creative+op).
            try { com.voidclient.quality.CombatProvingGround.getInstance().tick(); } catch (Exception ignored) {}

            // BLACK_MILK Feature 10 (HERMIT): the virtual session's
            // simulated survival drain (restored on exit).
            try {
                if (com.voidclient.feature.hermit.HermitManager.isInSession()) {
                    com.voidclient.feature.hermit.HermitManager.drainPerTick(client.player.age);
                }
            } catch (Exception ignored) {}

            // ESP renderer animation timer
            ESPRenderer.getInstance().tick();

            // Keybinds
            while (quickStartKey.wasPressed()) toggleQuickStart();
            while (emergencyStopKey.wasPressed()) emergencyStop();
            while (pauseKey.wasPressed()) togglePause();
            while (toggleHudKey.wasPressed()) HudOverlay.getInstance().toggle();
            while (paletteKey.wasPressed()) togglePalette();
            while (toggleBrowserKey.wasPressed()) handleToggleBrowser();
            while (closeBrowserKey.wasPressed()) handleCloseBrowser();
            while (qualityModeKey.wasPressed()) handleCycleQuality();
            while (aiChatKey.wasPressed()) handleToggleAiChat();
            while (keybindHelpKey.wasPressed()) handleKeybindHelp();
            com.voidclient.visual.render.WaypointManager.getInstance().tick();
            
            // Browser tick
            BrowserOverlay.getInstance().tick();

            // Per-module hotkeys (Phase 1.3)
            HotkeyManager.getInstance().tick(client);
            
            // Tick all core systems in correct order (each system ticks ONCE)
            safetySystem.tick();
            // 5.1.0 VOIDFORGE: CombatGuard — modules turn ON when attacked
            // (the LOW_HEALTH stopAll path is dead).
            try { com.voidclient.core.CombatGuard.getInstance().tick(); } catch (Exception ignored) {}
            PlayerController.getInstance().tick();
            PathFinder.getInstance().tick();
            moduleManager.tick();
            com.voidclient.quality.ModuleSmokeTestRunner.getInstance().tick();
            // AutomationEngine.tick() handles HumanLikeMovement, ToolManager, TaskScheduler, Notifications internally
            automationEngine.tick();
            // New systems
            FallClutch.getInstance().tick();
            MacroSystem.getInstance().tick();
            
            // Phase 2: Task chaining
            TaskChainEngine.getInstance().tick();
            
            // Phase 2: Conditional triggers
            ConditionalTriggerEngine.getInstance().tick();
            
            // Phase 3: AI Systems
            AIDecisionEngine.getInstance().tick();
            GoalPlanner.getInstance();
            ResourceTracker.getInstance().update();
            EfficiencyAnalyzer.getInstance().analyze();
            PatternLearner.getInstance().update();
            WorldUnderstanding.getInstance().tick();
            ScheduleSystem.getInstance();
            PipelineSystem.getInstance();
            ErrorRecovery.getInstance();
            ModuleStateMachine.getInstance();

            // Phase 4D: AI Orchestrator (player-facing chat assistant)
            com.voidclient.ai.AiOrchestrator.getInstance().tick();
            com.voidclient.ai.FollowService.getInstance().tick();
            com.voidclient.ai.FishService.getInstance().tick();
            com.voidclient.ai.BlueprintPlacer.getInstance().tick();
            
            // Phase 4C: Swarm Coordination
            SwarmCoordinator.getInstance().tick();
            SwarmComms.getInstance().tick();
            // Phase 10: Performance 2.0
            PacketOptimizer.getInstance().flush();
            try { com.voidclient.integration.IntegrationManager.getInstance().tick(); }
            catch (Exception e) { LOGGER.debug("Integration tick failed", e); }

            // Phase 1.1/1.5 safety systems
            ConnectionWatch.tick(client);
            AntiStuck.getInstance().tick(client);
            // Phase 2 ULTIMATE engines — zero overhead when disabled (early return)
            try { com.voidclient.bypass.PacketDisabler.get().tick(); } catch (Exception ignored) {}
            try { com.voidclient.movement.TickPerfectMotion.get().tick(client); } catch (Exception ignored) {}
            try { com.voidclient.bypass.ProtocolSpoofer.get().tick(client); } catch (Exception ignored) {}

            // Save stats periodically
            if (System.currentTimeMillis() - lastStatSave > 300000) { // 5 minutes
                Statistics.getInstance().save();
                lastStatSave = System.currentTimeMillis();
            }
        });
    }

    // P1 TRUTH (1.2): registerChatDispatch() deleted — vacuous since the
    // multiplayer chat modules were cut.

    private void registerCommands() {
        VoidCommand.register();
        LOGGER.info("Void Client commands registered");
    }
    
    private void registerShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOGGER.info("Void Client shutting down, saving statistics...");
            Statistics.getInstance().save();
            config.save();
            com.voidclient.integration.IntegrationManager.getInstance().clearCrashRecovery();
            ResourceTracker.getInstance().save();
            ScheduleSystem.getInstance().shutdown();
            WorldUnderstanding.getInstance().shutdown();
            AIDecisionEngine.getInstance().stop();
            LLMManager.getInstance().shutdown();
            SwarmCoordinator.getInstance().stop();
            BrowserOverlay.shutdown();
        }));
    }
    
    private long lastStatSave = System.currentTimeMillis();
    
    private void togglePalette() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.currentScreen instanceof com.voidclient.ui.PaletteScreen) {
            mc.setScreen(null);
        } else {
            mc.setScreen(new com.voidclient.ui.PaletteScreen());
        }
    }

    private void handleToggleBrowser() {
        var browser = BrowserOverlay.getInstance();
        if (browser.isAlive()) {
            browser.open(null);  // raise existing
        } else {
            browser.open(null);  // open with last URL or default
        }
    }

    private void handleCloseBrowser() {
        BrowserOverlay.getInstance().close();
    }

    /** BLACK_MILK 4 (DREAM CATCHER): sample nearby world events while asleep. */
    private void journalAmbience(MinecraftClient client) {
        // Sample every 40 ticks (2s) — cheap, flavor-only fidelity.
        if (++ambienceSampleTick < 40) return;
        ambienceSampleTick = 0;
        try {
            var player = client.player;
            var world = client.world;
            if (player == null || world == null) return;
            // Nearby hostiles = "mob sounds"; open containers = "chest" events
            // (SILK_LACQUER Wave 1 (WIRING): chest-opens were in the plan but
            // never hooked — poll the open screen handler now).
            int hostiles = 0;
            String nearest = null;
            for (var e : world.getEntities()) {
                if (e instanceof net.minecraft.entity.mob.HostileEntity h
                    && e.squaredDistanceTo(player) < 24 * 24) {
                    hostiles++;
                    if (nearest == null) nearest = h.getName().getString();
                }
            }
            if (hostiles > 0) {
                com.voidclient.feature.dreamcatcher.SleepJournal.record("mob_sound",
                    (hostiles == 1 ? "a " + (nearest == null ? "creature" : nearest)
                        : hostiles + " creatures, nearest " + (nearest == null ? "?" : nearest)));
            }
            // Chest-open detection: a non-player-inventory screen handler while
            // asleep means something opened a container nearby. The handler's
            // title names what it was (player-local journal; nothing
            // privacy-sensitive leaves the client).
            if (player.currentScreenHandler != null
                && !(player.currentScreenHandler instanceof net.minecraft.screen.PlayerScreenHandler)) {
                String title;
                try {
                    // 1.21.1 ScreenHandler has no reliable display name on the
                    // client side — name the handler type (e.g. "GenericContainerScreenHandler").
                    title = player.currentScreenHandler.getClass().getSimpleName()
                        .replace("ScreenHandler", "");
                } catch (Throwable t) {
                    title = "a container";
                }
                if (title.isBlank()) title = "a container";
                com.voidclient.feature.dreamcatcher.SleepJournal.record("chest", title);
            }
            // Redstone pulses remain cut (documented): sampling them without a
            // dedicated mixin is speculative; the template summary handles the
            // absent case gracefully.
        } catch (Throwable ignored) {}
    }

    /** /voidfall dream on|off — the flavor toggle. */
    public static void setDreamFeature(boolean on) {
        dreamFeatureOn = on;
    }

    public static boolean isDreamFeatureOn() {
        return dreamFeatureOn;
    }



    /** BLACK_MILK 3 (COMPASS): auto-activate the assistant once per world join. */
    private static volatile boolean compassArmedForWorld = false;

    // BLACK_MILK 4 (DREAM CATCHER): sleep-edge detection + ambient sampling.
    private static boolean wasSleepingLastTick = false;
    private static boolean dreamFeatureOn = true; // /voidfall dream off toggles
    private static int ambienceSampleTick = 0;
    private static java.util.Random ambienceRandom = new java.util.Random();

    // GLASS_MARROW Vein 6 (RIBBON): tick sampler + heartbeat cadence.
    private static long lastTickNanos = 0L;
    private static int telemetryHeartbeat = 0;

    /** OBSIDIAN_HAND Wave 4 (FORK): first-time onboarding fire-once. */
    private static volatile boolean onboardingChecked = false;

    /** Reset the one-shot gate so {@link #tryFireOnboarding} can fire again. */
    public static void resetOnboardingGate() {
        onboardingChecked = false;
    }

    private void tryFireOnboarding(MinecraftClient client) {
        if (onboardingChecked) return;
        if (!com.voidclient.ui.OnboardingScreen.shouldShowOnLaunch()) {
            onboardingChecked = true;
            return;
        }
        onboardingChecked = true;
        client.execute(() -> client.setScreen(new com.voidclient.ui.OnboardingScreen()));
    }

    private void handleCycleQuality() {
        BrowserOverlay.getInstance().cycleQuality();
    }

    private void handleToggleAiChat() {
        var mc = MinecraftClient.getInstance();
        if (mc.currentScreen instanceof com.voidclient.ui.AiChatScreen) {
            mc.setScreen(null);
        } else {
            // GLASS_MARROW Vein 6 (RIBBON): anonymous feature counter.
            com.voidclient.telemetry.Telemetry.count("ai_chat_opened");
            mc.setScreen(new com.voidclient.ui.AiChatScreen());
        }
    }

    private void handleKeybindHelp() {
        var mc = MinecraftClient.getInstance();
        // OBSIDIAN_HAND Wave 4 (FORK): F1 now opens the searchable
        // HelpOverlay (replaces the static KeybindHelpScreen).
        if (mc.currentScreen instanceof com.voidclient.ui.HelpOverlay) {
            mc.setScreen(null);
        } else {
            mc.setScreen(new com.voidclient.ui.HelpOverlay());
        }
    }

    public void toggleQuickStart() {
        var modules = moduleManager.getModules();
        boolean anyEnabled = modules.stream().anyMatch(m -> m.isEnabled());
        
        if (anyEnabled) {
            moduleManager.stopAll();
            NotificationManager.getInstance().info("All modules stopped");
        } else if (!modules.isEmpty()) {
            modules.get(0).enable();
            NotificationManager.getInstance().success("Started: " + modules.get(0).getName());
        }
    }
    
    public void emergencyStop() {
        moduleManager.stopAll();
        automationEngine.stopAllTasks();
        HumanLikeMovement.getInstance().stop();
        PathFinder.getInstance().stopPathing();
        NotificationManager.getInstance().error("EMERGENCY STOP!");
    }
    
    public void togglePause() {
        boolean anyRunning = moduleManager.getModules().stream().anyMatch(m -> m.isEnabled() && !m.isPaused());
        if (anyRunning) {
            moduleManager.pauseAll();
            NotificationManager.getInstance().warning("All modules paused");
        } else {
            moduleManager.resumeAll();
            NotificationManager.getInstance().success("All modules resumed");
        }
    }
    
    public static VoidClientMod getInstance() { return INSTANCE; }
    public VoidConfig getConfig() { return config; }
    public ModuleManager getModuleManager() { return moduleManager; }
    public SafetySystem getSafetySystem() { return safetySystem; }
    public AutomationEngine getAutomationEngine() { return automationEngine; }
    public long getUptime() { return System.currentTimeMillis() - startTime; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
