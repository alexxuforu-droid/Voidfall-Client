package com.voidclient.ai;

import com.voidclient.VoidClientMod;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Phase 4C: Swarm Task Distributor
 * Uses GoalPlanner.queueParallel() with ResourceDependencyGraph conflict check
 * to distribute goals across virtual bots without resource conflicts.
 */
public class SwarmTaskDistributor {

    private static SwarmTaskDistributor instance;

    private final Map<Integer, SwarmCoordinator.VirtualBot> botRegistry = new ConcurrentHashMap<>();
    private final Map<String, Set<Integer>> resourceReservations = new ConcurrentHashMap<>(); // resource -> bot IDs
    private final AtomicInteger taskCounter = new AtomicInteger(0);
    private final Queue<TaskRequest> pendingTasks = new ConcurrentLinkedQueue<>();
    private final ResourceDependencyGraph resourceGraph = ResourceDependencyGraph.getInstance();
    private final GoalPlanner goalPlanner = GoalPlanner.getInstance();

    private int maxBots = 8;
    private volatile boolean initialized = false;

    private SwarmTaskDistributor() {}

    public static SwarmTaskDistributor getInstance() {
        if (instance == null) {
            instance = new SwarmTaskDistributor();
        }
        return instance;
    }

    public void initialize(int maxBots) {
        this.maxBots = maxBots;
        resourceGraph.init(); // Ensure graph is built
        initialized = true;
        VoidClientMod.LOGGER.info("[SwarmTaskDistributor] Initialized with maxBots=" + maxBots);
    }

    public void registerBot(SwarmCoordinator.VirtualBot bot) {
        botRegistry.put(bot.getId(), bot);
    }

    public void unregisterBot(int botId) {
        botRegistry.remove(botId);
        releaseAllReservations(botId);
    }

    /** Assign a task to a specific bot, checking for resource conflicts */
    public GoalPlanner.GoalPlan assignTask(SwarmCoordinator.VirtualBot bot, String goalDescription) {
        if (!initialized) return null;

        // Check if bot can take on more tasks
        if (bot.isBusy()) {
            VoidClientMod.LOGGER.debug("[SwarmTaskDistributor] Bot #" + bot.getId() + " is busy, queueing task");
            pendingTasks.offer(new TaskRequest(bot.getId(), goalDescription, System.currentTimeMillis()));
            return null;
        }

        // Create plan
        GoalPlanner.GoalPlan plan = goalPlanner.plan(goalDescription);
        if (plan == null || plan.steps.isEmpty()) {
            VoidClientMod.LOGGER.warn("[SwarmTaskDistributor] Failed to create plan for: " + goalDescription);
            return null;
        }

        // Check resource conflicts with other bots
        if (hasResourceConflict(bot.getId(), plan)) {
            VoidClientMod.LOGGER.debug("[SwarmTaskDistributor] Resource conflict for bot #" + bot.getId() + " on goal: " + goalDescription);
            pendingTasks.offer(new TaskRequest(bot.getId(), goalDescription, System.currentTimeMillis()));
            return null;
        }

        // Reserve resources for this bot
        reserveResources(bot.getId(), plan);

        String assignmentId = "swarm_" + bot.getId() + "_" + taskCounter.incrementAndGet();
        plan.status = GoalPlanner.GoalPlan.Status.RUNNING;
        VoidClientMod.LOGGER.info("[SwarmTaskDistributor] Assigned '" + goalDescription + "' to bot #" + bot.getId() + " (plan: " + plan.id + ", assignment: " + assignmentId + ")");
        return plan;
    }

    /** Distribute multiple goals in parallel across available bots (GoalPlanner.queueParallel equivalent) */
    public Map<Integer, GoalPlanner.GoalPlan> distributeParallel(List<String> goals) {
        Map<Integer, GoalPlanner.GoalPlan> assignments = new LinkedHashMap<>();
        List<SwarmCoordinator.VirtualBot> availableBots = new ArrayList<>(botRegistry.values());
        
        // Filter to idle bots
        List<SwarmCoordinator.VirtualBot> idleBots = availableBots.stream()
            .filter(b -> !b.isBusy())
            .toList();

        if (idleBots.isEmpty()) {
            VoidClientMod.LOGGER.warn("[SwarmTaskDistributor] No idle bots available for parallel distribution");
            // Queue all goals
            for (String goal : goals) {
                pendingTasks.offer(new TaskRequest(-1, goal, System.currentTimeMillis()));
            }
            return assignments;
        }

        // Assign goals round-robin to idle bots
        int botIndex = 0;
        for (String goal : goals) {
            if (botIndex >= idleBots.size()) botIndex = 0;
            
            SwarmCoordinator.VirtualBot bot = idleBots.get(botIndex);
            GoalPlanner.GoalPlan plan = assignTask(bot, goal);
            if (plan != null) {
                assignments.put(bot.getId(), plan);
            }
            botIndex++;
        }

        return assignments;
    }

    /** Check if a plan's resource requirements conflict with other bots' reservations */
    private boolean hasResourceConflict(int botId, GoalPlanner.GoalPlan plan) {
        // Collect all resources needed by this plan
        Set<String> planResources = new HashSet<>();
        for (GoalPlanner.GoalStep step : plan.steps) {
            collectResourcesFromStep(step, planResources);
        }

        // Check against other bots' reservations
        for (Map.Entry<String, Set<Integer>> entry : resourceReservations.entrySet()) {
            String resource = entry.getKey();
            Set<Integer> reservedBy = entry.getValue();
            
            if (planResources.contains(resource)) {
                // Check if any OTHER bot has this reserved
                for (int otherBotId : reservedBy) {
                    if (otherBotId != botId) {
                        return true; // Conflict!
                    }
                }
            }
        }
        return false;
    }

    private void collectResourcesFromStep(GoalPlanner.GoalStep step, Set<String> resources) {
        Map<String, Object> settings = step.settings;
        for (String key : settings.keySet()) {
            Object value = settings.get(key);
            if (value instanceof String s) {
                String norm = normalizeResource(s);
                if (!norm.isEmpty()) resources.add(norm);
            } else if (value instanceof Number) {
                // Count-based, add the target/resource key
                resources.add(key);
            }
        }
    }

    private String normalizeResource(String input) {
        if (input == null) return "";
        String s = input.toLowerCase().trim();
        // Remove common prefixes
        if (s.startsWith("minecraft:")) s = s.substring(10);
        if (s.startsWith("#")) s = s.substring(1);
        return s;
    }

    private void reserveResources(int botId, GoalPlanner.GoalPlan plan) {
        Set<String> planResources = new HashSet<>();
        for (GoalPlanner.GoalStep step : plan.steps) {
            collectResourcesFromStep(step, planResources);
        }

        for (String resource : planResources) {
            resourceReservations.computeIfAbsent(resource, k -> ConcurrentHashMap.newKeySet()).add(botId);
        }
    }

    private void releaseAllReservations(int botId) {
        for (Set<Integer> botSet : resourceReservations.values()) {
            botSet.remove(botId);
        }
        // Clean up empty entries
        resourceReservations.entrySet().removeIf(e -> e.getValue().isEmpty());
    }

    /** Release resources when a plan completes */
    public void releaseResources(int botId, GoalPlanner.GoalPlan plan) {
        Set<String> planResources = new HashSet<>();
        for (GoalPlanner.GoalStep step : plan.steps) {
            collectResourcesFromStep(step, planResources);
        }
        for (String resource : planResources) {
            Set<Integer> bots = resourceReservations.get(resource);
            if (bots != null) {
                bots.remove(botId);
                if (bots.isEmpty()) resourceReservations.remove(resource);
            }
        }
        // Process pending queue
        processPendingQueue();
    }

    private void processPendingQueue() {
        List<TaskRequest> stillPending = new ArrayList<>();
        while (!pendingTasks.isEmpty()) {
            TaskRequest req = pendingTasks.poll();
            SwarmCoordinator.VirtualBot bot = botRegistry.get(req.botId);
            if (bot != null && !bot.isBusy()) {
                GoalPlanner.GoalPlan plan = assignTask(bot, req.goal);
                if (plan == null) {
                    stillPending.add(req); // Still conflicted
                }
            } else {
                stillPending.add(req);
            }
        }
        pendingTasks.addAll(stillPending);
    }

    /** Get resource conflict report for debugging */
    public String getConflictReport() {
        StringBuilder sb = new StringBuilder("Resource Reservations:\n");
        for (Map.Entry<String, Set<Integer>> entry : resourceReservations.entrySet()) {
            sb.append("  ").append(entry.getKey()).append(" -> bots: ").append(entry.getValue()).append("\n");
        }
        sb.append("Pending tasks: ").append(pendingTasks.size());
        return sb.toString();
    }

    public int getPendingTaskCount() { return pendingTasks.size(); }
    public int getRegisteredBotCount() { return botRegistry.size(); }
    public boolean isInitialized() { return initialized; }
    
    public void resetForTest() {
        botRegistry.clear();
        resourceReservations.clear();
        pendingTasks.clear();
        taskCounter.set(0);
        initialized = false;
    }

    private static class TaskRequest {
        final int botId;
        final String goal;
        final long timestamp;

        TaskRequest(int botId, String goal, long timestamp) {
            this.botId = botId;
            this.goal = goal;
            this.timestamp = timestamp;
        }
    }
}