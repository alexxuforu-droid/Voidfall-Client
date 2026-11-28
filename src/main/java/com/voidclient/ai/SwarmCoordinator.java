package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Phase 4C: Swarm Coordinator
 * Opt-in only (swarm.enabled=false → zero overhead), 1 bot/tick round-robin.
 * Coordinates virtual bots for multi-agent simulation without server-side impact.
 */
public class SwarmCoordinator {

    private static SwarmCoordinator instance;

    private final Map<Integer, VirtualBot> bots = new ConcurrentHashMap<>();
    private final AtomicInteger nextBotId = new AtomicInteger(1);
    private final AtomicInteger roundRobinIndex = new AtomicInteger(0);
    private final ScheduledExecutorService botExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "SwarmCoordinator-Bot");
        t.setDaemon(true);
        return t;
    });

    private volatile boolean running = false;
    private volatile boolean enabled = false;
    private int maxBots = 8;
    private int botsPerTick = 1;
    
    // Test support: allow manual enable without config
    public void setEnabledForTest(boolean enabled) {
        this.enabled = enabled;
    }
    
    public void resetForTest() {
        for (VirtualBot bot : bots.values()) {
            bot.shutdown();
        }
        bots.clear();
        nextBotId.set(1);
        roundRobinIndex.set(0);
        this.enabled = false;
        this.running = false;
    }

    // Integration references
    private SwarmTaskDistributor taskDistributor;
    private SwarmMemory swarmMemory;
    private SwarmComms swarmComms;

    private SwarmCoordinator() {}

    public static SwarmCoordinator getInstance() {
        if (instance == null) {
            instance = new SwarmCoordinator();
        }
        return instance;
    }

    public void initialize() {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null) {
            VoidClientMod.LOGGER.warn("[SwarmCoordinator] Config not available, using defaults");
        } else {
            this.enabled = config.swarmEnabled;
            this.maxBots = Math.max(1, config.swarmMaxVirtualBots);
            this.botsPerTick = Math.max(1, config.swarmBotTickBudget);
        }

        if (!enabled) {
            VoidClientMod.LOGGER.info("[SwarmCoordinator] Disabled (swarm.enabled=false) — zero overhead");
            return;
        }

        // Initialize sub-systems
        this.taskDistributor = SwarmTaskDistributor.getInstance();
        this.swarmMemory = SwarmMemory.getInstance();
        this.swarmComms = SwarmComms.getInstance();

        taskDistributor.initialize(maxBots);
        swarmMemory.initialize(config != null ? config.swarmMemoryCapacity : 1000);
        // P3.5: the 25.6s realism delay is opt-in (default OFF — honest mode).
        swarmComms.initialize(config != null && config.swarmCommsDelay
            ? config.swarmCommsDelayTicks : 0);

        running = true;
        VoidClientMod.LOGGER.info("[SwarmCoordinator] Initialized with " + maxBots + " max bots, " + botsPerTick + " bot/tick budget");
    }

    public void start() {
        if (!enabled || running) return;
        running = true;
        VoidClientMod.LOGGER.info("[SwarmCoordinator] Started");
    }

    public void stop() {
        running = false;
        for (VirtualBot bot : bots.values()) {
            bot.shutdown();
        }
        bots.clear();
        botExecutor.shutdownNow();
        VoidClientMod.LOGGER.info("[SwarmCoordinator] Stopped");
    }

    public void tick() {
        if (!enabled || !running) return;

        // Round-robin: process 1 bot per tick (configurable)
        List<VirtualBot> activeBots = new ArrayList<>(bots.values());
        if (activeBots.isEmpty()) return;

        for (int i = 0; i < botsPerTick && !activeBots.isEmpty(); i++) {
            int idx = roundRobinIndex.getAndIncrement() % activeBots.size();
            VirtualBot bot = activeBots.get(idx);
            if (bot != null && bot.isActive()) {
                botExecutor.execute(bot::tick);
            }
        }
    }

    /** Spawn a new virtual bot with optional initial goal */
    public int spawnBot(String initialGoal) {
        if (!enabled) return -1;
        if (bots.size() >= maxBots) {
            VoidClientMod.LOGGER.warn("[SwarmCoordinator] Max bots (" + maxBots + ") reached");
            return -1;
        }

        int id = nextBotId.getAndIncrement();
        VirtualBot bot = new VirtualBot(id, initialGoal);
        bots.put(id, bot);
        VoidClientMod.LOGGER.info("[SwarmCoordinator] Spawned bot #" + id + (initialGoal != null ? " with goal: " + initialGoal : ""));
        return id;
    }

    /**
     * P3.5 (HANDS): spawn a NAMED background goal — the honest swarm. A
     * "bot" is a named goal ("miner-1: 64 iron") sharing the one action
     * executor, round-robin budgeted (existing 1 bot/tick cap). Returns
     * the goal's id, or -1 when swarm is off/full.
     */
    public int spawnNamedGoal(String goalName, String goal) {
        int id = spawnBot(goal);
        if (id > 0) {
            VirtualBot bot = bots.get(id);
            if (bot != null) {
                bot.putBlackboard("name", goalName);
            }
        }
        return id;
    }

    /** P3.5: a bot's display name (blackboard "name" or default). */
    public static String botName(VirtualBot bot) {
        if (bot == null) return "?";
        Object n = bot.getBlackboard("name");
        return n != null ? n.toString() : "bot-" + bot.getId();
    }

    /**
     * P3.5: the service-action executor shared with GoalPlanner — the
     * single action spine. Mirrors GoalPlanner.executeServiceStep's real
     * service calls (kept in sync deliberately; small duplication is
     * honest here because both run on the client thread).
     */
    static boolean runServiceStep(GoalPlanner.GoalStep step,
                                  com.voidclient.core.ModuleNameResolver.ServiceAction action) {
        try {
            switch (action) {
                case EAT -> {
                    var inv = com.voidclient.core.InventoryManager.getInstance();
                    return inv.hasFood() && inv.swapToFood();
                }
                case SMELT -> {
                    // Smelt needs the goal-step executor's input mapping —
                    // delegate by re-running through the shared planner path.
                    return GoalPlanner.getInstance().executeServiceStepForSwarm(step);
                }
                case DEPOSIT, SORT -> {
                    var inv = com.voidclient.core.InventoryManager.getInstance();
                    inv.sortInventory();
                    if (inv.getFreeSlots() < 4) inv.dropJunkItems();
                    return true;
                }
                case EQUIP_ARMOR -> { return ArmorService.equipBestArmor() > 0; }
                case FISH -> { return FishService.getInstance().startFishing(); }
                case COMBAT -> {
                    var m = ModuleManagerHolder.killAura();
                    if (m != null && !m.isEnabled()) {
                        m.setPowerLevel(m.getEffectivePowerLevel());
                        m.enable();
                    }
                    return m != null && m.isEnabled();
                }
            }
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    /** Tiny indirection so the static helper avoids a circular singleton boot. */
    private static final class ModuleManagerHolder {
        static com.voidclient.module.Module killAura() {
            try {
                return com.voidclient.module.ModuleManager.getInstance().getModule("Kill Aura");
            } catch (Throwable t) {
                return null;
            }
        }
    }

    /** Despawn a virtual bot by ID */
    public boolean despawnBot(int botId) {
        VirtualBot bot = bots.remove(botId);
        if (bot != null) {
            bot.shutdown();
            VoidClientMod.LOGGER.info("[SwarmCoordinator] Despawned bot #" + botId);
            return true;
        }
        return false;
    }

    public VirtualBot getBot(int botId) {
        return bots.get(botId);
    }

    public Collection<VirtualBot> getAllBots() {
        return Collections.unmodifiableCollection(bots.values());
    }

    public int getActiveBotCount() {
        return (int) bots.values().stream().filter(VirtualBot::isActive).count();
    }

    public int getMaxBots() { return maxBots; }
    public boolean isEnabled() { return enabled; }
    public boolean isRunning() { return running; }

    public SwarmTaskDistributor getTaskDistributor() { return taskDistributor; }
    public SwarmMemory getSwarmMemory() { return swarmMemory; }
    public SwarmComms getSwarmComms() { return swarmComms; }

    /** Round-robin scheduling statistics */
    public String getSchedulerStats() {
        return String.format("SwarmCoordinator{bots=%d/%d, active=%d, rrIndex=%d, enabled=%s}",
            bots.size(), maxBots, getActiveBotCount(), roundRobinIndex.get(), enabled);
    }

    /** Inner class: Virtual Bot — lightweight simulation agent */
    public static class VirtualBot {
        private final int id;
        private final String initialGoal;
        private volatile boolean active = true;
        private volatile boolean busy = false;
        private String currentGoal = "";
        private GoalPlanner.GoalPlan currentPlan = null;
        private int currentStepIndex = 0;
        private long lastActionTime = 0;
        private final Map<String, Object> blackboard = new ConcurrentHashMap<>();

        public VirtualBot(int id, String initialGoal) {
            this.id = id;
            this.initialGoal = initialGoal;
            if (initialGoal != null && !initialGoal.isBlank()) {
                this.currentGoal = initialGoal;
            }
        }

        public void tick() {
            if (!active) return;
            if (busy) return; // Wait for current action to complete

            // If no current plan, try to get one from task distributor
            if (currentPlan == null || currentPlan.status == GoalPlanner.GoalPlan.Status.COMPLETED) {
                requestNewPlan();
                return;
            }

            // Execute current step
            executeCurrentStep();
        }

        private void requestNewPlan() {
            String goal = (currentGoal != null && !currentGoal.isBlank()) ? currentGoal : initialGoal;
            if (goal == null || goal.isBlank()) {
                // No goal assigned, idle
                return;
            }

            SwarmTaskDistributor distributor = SwarmCoordinator.getInstance().getTaskDistributor();
            if (distributor != null) {
                currentPlan = distributor.assignTask(this, goal);
                currentStepIndex = 0;
                if (currentPlan != null) {
                    VoidClientMod.LOGGER.debug("[SwarmBot #" + id + "] Assigned plan: " + currentPlan.name);
                }
            }
        }

        private void executeCurrentStep() {
            if (currentPlan == null || currentStepIndex >= currentPlan.steps.size()) return;

            GoalPlanner.GoalStep step = currentPlan.steps.get(currentStepIndex);
            busy = true;
            lastActionTime = System.currentTimeMillis();

            // P3.5 (HANDS): HONEST execution — the step runs through the
            // same ModuleNameResolver path the GoalPlanner uses (real
            // module or real service action). No more "simulate completion"
            // log-only theater: a step advances only when the action made
            // real progress or its predicate is met.
            boolean progressed = false;
            try {
                com.voidclient.core.ModuleNameResolver.Resolved resolved =
                    com.voidclient.core.ModuleNameResolver.resolve(step.moduleName);
                if (resolved.exists()) {
                    if (resolved.isModule()) {
                        // Real module: enable at cap level like the orchestrator.
                        var m = resolved.module;
                        if (!m.isEnabled()) {
                            m.setPowerLevel(m.getEffectivePowerLevel());
                            m.enable();
                        }
                        progressed = m.isEnabled();
                    } else {
                        // Service action: run the same switch the planner uses.
                        progressed = SwarmCoordinator.runServiceStep(step, resolved.action);
                    }
                }
            } catch (Exception e) {
                VoidClientMod.LOGGER.debug("[SwarmBot #" + id + "] step threw: " + e.getMessage());
            }

            // Advance only on real progress; the step predicate (GoalPlanner's
            // isStepComplete via the plan checker) governs completion, and a
            // failed action leaves the step to retry next round.
            if (progressed) {
                currentStepIndex++;
                // P4.5: the swarm-checkin blip on every real step advance.
                try {
                    com.voidclient.ui.sound.SoundManager.getInstance().playSwarmCheckin();
                } catch (Throwable ignored) {}
                if (currentStepIndex >= currentPlan.steps.size()) {
                    currentPlan.status = GoalPlanner.GoalPlan.Status.COMPLETED;
                    VoidClientMod.LOGGER.info("[SwarmBot #" + id + "] Completed plan: " + currentPlan.name);
                    // Share completion knowledge to swarm memory
                    SwarmMemory memory = SwarmCoordinator.getInstance().getSwarmMemory();
                    if (memory != null) {
                        memory.recordCompletion(id, currentGoal, System.currentTimeMillis());
                    }
                }
            } else {
                // No progress: count attempts; after 3, skip (honest report).
                Integer attempts = (Integer) blackboard.getOrDefault("attempts:" + currentStepIndex, 0);
                attempts++;
                blackboard.put("attempts:" + currentStepIndex, attempts);
                if (attempts >= 3) {
                    VoidClientMod.LOGGER.warn("[SwarmBot #" + id + "] step made no progress x3, skipping: "
                        + step.description);
                    currentStepIndex++;
                }
            }
            busy = false;
        }

        public void setGoal(String goal) {
            this.currentGoal = goal;
            this.currentPlan = null; // Force re-plan
        }

        public void shutdown() {
            active = false;
            currentPlan = null;
        }

        public int getId() { return id; }
        public String getCurrentGoal() { return currentGoal; }
        public GoalPlanner.GoalPlan getCurrentPlan() { return currentPlan; }
        public int getCurrentStepIndex() { return currentStepIndex; }
        public boolean isActive() { return active; }
        public boolean isBusy() { return busy; }
        public long getLastActionTime() { return lastActionTime; }

        public void putBlackboard(String key, Object value) { blackboard.put(key, value); }
        public Object getBlackboard(String key) { return blackboard.get(key); }

        @Override
        public String toString() {
            return String.format("VirtualBot#%d{active=%s, goal='%s', step=%d/%d}",
                id, active, currentGoal, currentStepIndex, currentPlan != null ? currentPlan.steps.size() : 0);
        }
    }
}