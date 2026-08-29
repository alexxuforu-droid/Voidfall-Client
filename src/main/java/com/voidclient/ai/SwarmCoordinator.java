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
        swarmComms.initialize(config != null ? config.swarmCommsDelayTicks : 512);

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

            // Simulate step execution (in real scenario, this would trigger module actions)
            // For swarm simulation, we just log and advance
            VoidClientMod.LOGGER.debug("[SwarmBot #" + id + "] Executing step: " + step.description);

            // Check if step would complete (simulated)
            // In a real implementation, this would check module state, inventory, etc.
            // For now, simulate completion after a delay
            currentStepIndex++;
            if (currentStepIndex >= currentPlan.steps.size()) {
                currentPlan.status = GoalPlanner.GoalPlan.Status.COMPLETED;
                VoidClientMod.LOGGER.info("[SwarmBot #" + id + "] Completed plan: " + currentPlan.name);
                // Share completion knowledge to swarm memory
                SwarmMemory memory = SwarmCoordinator.getInstance().getSwarmMemory();
                if (memory != null) {
                    memory.recordCompletion(id, currentGoal, System.currentTimeMillis());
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