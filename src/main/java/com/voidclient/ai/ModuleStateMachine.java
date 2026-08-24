package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.stream.Collectors;

/**
 * State Machine (Phase 3.3): Each module has a proper state machine with recovery paths.
 * - Formal state definitions
 * - Valid transitions
 * - Entry/exit actions
 * - Guards and conditions
 */
public class ModuleStateMachine {

    private static ModuleStateMachine instance;

    private final Map<String, StateMachine> stateMachines = new ConcurrentHashMap<>();

    private ModuleStateMachine() {
        buildDefaultStateMachines();
    }

    public static ModuleStateMachine getInstance() {
        if (instance == null) {
            instance = new ModuleStateMachine();
        }
        return instance;
    }

    private void buildDefaultStateMachines() {
        // Generic module state machine
        StateMachine generic = new StateMachine("generic")
            .addState("DISABLED", StateType.INITIAL)
            .addState("ENABLING", StateType.TRANSIENT)
            .addState("ENABLED", StateType.ACTIVE)
            .addState("PAUSED", StateType.PAUSED)
            .addState("DISABLING", StateType.TRANSIENT)
            .addState("ERROR", StateType.ERROR)
            .addState("RECOVERING", StateType.RECOVERY)
            
            .addTransition("DISABLED", "ENABLING", "enable", null)
            .addTransition("ENABLING", "ENABLED", "onEnableSuccess", ctx -> true)
            .addTransition("ENABLING", "ERROR", "onEnableFailed", ctx -> true)
            
            .addTransition("ENABLED", "PAUSED", "pause", null)
            .addTransition("ENABLED", "DISABLING", "disable", null)
            .addTransition("ENABLED", "ERROR", "onError", ctx -> true)
            
            .addTransition("PAUSED", "ENABLED", "resume", null)
            .addTransition("PAUSED", "DISABLING", "disable", null)
            
            .addTransition("DISABLING", "DISABLED", "onDisableComplete", null)
            
            .addTransition("ERROR", "RECOVERING", "startRecovery", null)
            .addTransition("ERROR", "DISABLING", "giveUp", null)
            
            .addTransition("RECOVERING", "ENABLING", "recoverySuccess", null)
            .addTransition("RECOVERING", "ERROR", "recoveryFailed", null);

        stateMachines.put("generic", generic);

        // Mining module state machine
        StateMachine mining = new StateMachine("mining")
            .addState("IDLE", StateType.INITIAL)
            .addState("SCANNING", StateType.ACTIVE)
            .addState("MOVING_TO_TARGET", StateType.ACTIVE)
            .addState("MINING", StateType.ACTIVE)
            .addState("DEPOSITING", StateType.ACTIVE)
            .addState("WAITING_FOR_RESOURCES", StateType.PAUSED)
            .addState("ERROR", StateType.ERROR)
            
            .addTransition("IDLE", "SCANNING", "startMining", ctx -> hasTarget(ctx))
            .addTransition("SCANNING", "MOVING_TO_TARGET", "targetFound", ctx -> hasPath(ctx))
            .addTransition("SCANNING", "IDLE", "noTargets", ctx -> !hasTargets(ctx))
            .addTransition("MOVING_TO_TARGET", "MINING", "reachedTarget", ctx -> atTarget(ctx))
            .addTransition("MOVING_TO_TARGET", "SCANNING", "pathBlocked", ctx -> pathBlocked(ctx))
            .addTransition("MINING", "DEPOSITING", "inventoryFull", ctx -> inventoryFull(ctx))
            .addTransition("MINING", "SCANNING", "blockMined", ctx -> blockMined(ctx))
            .addTransition("MINING", "SCANNING", "toolBroken", ctx -> toolBroken(ctx))
            .addTransition("DEPOSITING", "SCANNING", "depositComplete", ctx -> depositDone(ctx))
            .addTransition("DEPOSITING", "WAITING_FOR_RESOURCES", "noStorage", ctx -> noStorageSpace(ctx))
            .addTransition("WAITING_FOR_RESOURCES", "SCANNING", "storageAvailable", ctx -> storageAvailable(ctx));

        stateMachines.put("mining", mining);

        // Combat state machine
        StateMachine combat = new StateMachine("combat")
            .addState("IDLE", StateType.INITIAL)
            .addState("SCANNING_TARGETS", StateType.ACTIVE)
            .addState("ENGAGING", StateType.ACTIVE)
            .addState("ATTACKING", StateType.ACTIVE)
            .addState("RETREATING", StateType.ACTIVE)
            .addState("HEALING", StateType.ACTIVE)
            .addState("LOOTING", StateType.ACTIVE)
            .addState("ERROR", StateType.ERROR)
            
            .addTransition("IDLE", "SCANNING_TARGETS", "startCombat", ctx -> true)
            .addTransition("SCANNING_TARGETS", "ENGAGING", "targetAcquired", ctx -> hasTarget(ctx))
            .addTransition("SCANNING_TARGETS", "IDLE", "noTargets", ctx -> !hasTargets(ctx))
            .addTransition("ENGAGING", "ATTACKING", "inRange", ctx -> inRange(ctx))
            .addTransition("ENGAGING", "SCANNING_TARGETS", "targetLost", ctx -> !hasTarget(ctx))
            .addTransition("ATTACKING", "RETREATING", "lowHealth", ctx -> lowHealth(ctx))
            .addTransition("ATTACKING", "LOOTING", "targetDead", ctx -> targetDead(ctx))
            .addTransition("ATTACKING", "SCANNING_TARGETS", "targetLost", ctx -> !hasTarget(ctx))
            .addTransition("RETREATING", "HEALING", "safeDistance", ctx -> safeDistance(ctx))
            .addTransition("HEALING", "SCANNING_TARGETS", "healed", ctx -> healed(ctx))
            .addTransition("LOOTING", "SCANNING_TARGETS", "lootComplete", ctx -> lootDone(ctx));

        stateMachines.put("combat", combat);

        // Farming state machine
        StateMachine farming = new StateMachine("farming")
            .addState("IDLE", StateType.INITIAL)
            .addState("SCANNING_CROPS", StateType.ACTIVE)
            .addState("HARVESTING", StateType.ACTIVE)
            .addState("REPLANTING", StateType.ACTIVE)
            .addState("WAITING_GROWTH", StateType.PAUSED)
            .addState("DEPOSITING", StateType.ACTIVE)
            .addState("ERROR", StateType.ERROR)
            
            .addTransition("IDLE", "SCANNING_CROPS", "startFarming", ctx -> true)
            .addTransition("SCANNING_CROPS", "HARVESTING", "cropsReady", ctx -> cropsReady(ctx))
            .addTransition("SCANNING_CROPS", "WAITING_GROWTH", "nothingReady", ctx -> !cropsReady(ctx))
            .addTransition("HARVESTING", "REPLANTING", "harvestDone", ctx -> harvestDone(ctx))
            .addTransition("REPLANTING", "WAITING_GROWTH", "replantDone", ctx -> replantDone(ctx))
            .addTransition("WAITING_GROWTH", "SCANNING_CROPS", "growthComplete", ctx -> growthTimeElapsed(ctx))
            .addTransition("HARVESTING", "DEPOSITING", "inventoryFull", ctx -> inventoryFull(ctx));

        stateMachines.put("farming", farming);

        // Building state machine — S6 per-category builder support
        StateMachine building = new StateMachine("building")
            .addState("IDLE", StateType.INITIAL)
            .addState("SCANNING_AREA", StateType.ACTIVE)
            .addState("GATHERING_MATERIALS", StateType.ACTIVE)
            .addState("PLACING_BLOCKS", StateType.ACTIVE)
            .addState("WAITING_RESOURCES", StateType.PAUSED)
            .addState("FINISHING", StateType.ACTIVE)
            .addState("ERROR", StateType.ERROR)
            .addTransition("IDLE", "SCANNING_AREA", "startBuilding", ctx -> true)
            .addTransition("SCANNING_AREA", "GATHERING_MATERIALS", "needsMaterials", ctx -> !hasTarget(ctx))
            .addTransition("SCANNING_AREA", "PLACING_BLOCKS", "areaReady", ctx -> hasTarget(ctx))
            .addTransition("GATHERING_MATERIALS", "PLACING_BLOCKS", "materialsReady", ctx -> hasTarget(ctx))
            .addTransition("PLACING_BLOCKS", "FINISHING", "structureComplete", ctx -> atTarget(ctx))
            .addTransition("PLACING_BLOCKS", "WAITING_RESOURCES", "outOfBlocks", ctx -> inventoryFull(ctx) || !hasTarget(ctx))
            .addTransition("WAITING_RESOURCES", "GATHERING_MATERIALS", "resourcesGathered", ctx -> hasTarget(ctx))
            .addTransition("FINISHING", "IDLE", "finished", ctx -> true);
        stateMachines.put("building", building);
    }

    public StateMachine getStateMachine(String name) {
        return stateMachines.get(name);
    }

    public StateMachine getStateMachineForModule(String moduleName) {
        String type = categorizeModule(moduleName);
        StateMachine sm = stateMachines.get(type);
        return sm != null ? sm : stateMachines.get("generic");
    }

    private String categorizeModule(String moduleName) {
        String lower = moduleName.toLowerCase();
        if (lower.contains("mine") || lower.contains("quarry") || lower.contains("vein")) return "mining";
        if (lower.contains("combat") || lower.contains("fight") || lower.contains("pvp")) return "combat";
        if (lower.contains("farm") || lower.contains("brew") || lower.contains("crop")) return "farming";
        if (lower.contains("build") || lower.contains("house") || lower.contains("wall")) return "building";
        return "generic";
    }

    public void transition(Module module, String event, Map<String, Object> context) {
        StateMachine sm = getStateMachineForModule(module.getName());
        String currentState = module.getState();
        
        if (sm != null && currentState != null) {
            String nextState = sm.getNextState(currentState, event, context);
            if (nextState != null) {
                module.setState(nextState);
                VoidClientMod.LOGGER.debug("Module " + module.getName() + ": " + currentState + " -> " + nextState + " (" + event + ")");
            }
        }
    }

    // --- Context Helpers ---

    private static boolean hasTarget(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("hasTarget")); }
    private static boolean hasPath(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("hasPath")); }
    private static boolean hasTargets(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("hasTargets")); }
    private static boolean atTarget(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("atTarget")); }
    private static boolean pathBlocked(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("pathBlocked")); }
    private static boolean inventoryFull(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("inventoryFull")); }
    private static boolean blockMined(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("blockMined")); }
    private static boolean toolBroken(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("toolBroken")); }
    private static boolean depositDone(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("depositDone")); }
    private static boolean noStorageSpace(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("noStorageSpace")); }
    private static boolean storageAvailable(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("storageAvailable")); }
    private static boolean inRange(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("inRange")); }
    private static boolean lowHealth(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("lowHealth")); }
    private static boolean targetDead(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("targetDead")); }
    private static boolean safeDistance(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("safeDistance")); }
    private static boolean healed(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("healed")); }
    private static boolean lootDone(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("lootDone")); }
    private static boolean cropsReady(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("cropsReady")); }
    private static boolean harvestDone(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("harvestDone")); }
    private static boolean replantDone(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("replantDone")); }
    private static boolean growthTimeElapsed(Map<String, Object> ctx) { return Boolean.TRUE.equals(ctx.get("growthTimeElapsed")); }

    // --- State Machine Classes ---

    public static class StateMachine {
        public final String name;
        private final Map<String, State> states = new HashMap<>();
        private final Map<String, List<Transition>> transitions = new HashMap<>();

        public StateMachine(String name) {
            this.name = name;
        }

        public StateMachine addState(String name, StateType type) {
            states.put(name, new State(name, type));
            return this;
        }

        public StateMachine addTransition(String from, String to, String event, Predicate<Map<String, Object>> guard) {
            transitions.computeIfAbsent(from, k -> new ArrayList<>())
                .add(new Transition(from, to, event, guard));
            return this;
        }

        public String getNextState(String currentState, String event, Map<String, Object> context) {
            List<Transition> possible = transitions.get(currentState);
            if (possible == null) return null;

            for (Transition t : possible) {
                if (t.event.equals(event) && (t.guard == null || t.guard.test(context))) {
                    return t.to;
                }
            }
            return null;
        }

        public Map<String, State> getStates() { return Collections.unmodifiableMap(states); }

        public State getState(String name) {
            return states.get(name);
        }

        public Set<String> getValidEvents(String state) {
            List<Transition> transitions = this.transitions.get(state);
            if (transitions == null) return Collections.emptySet();
            return transitions.stream().map(t -> t.event).collect(Collectors.toSet());
        }
    }

    public enum StateType { INITIAL, ACTIVE, PAUSED, TRANSIENT, ERROR, RECOVERY }

    public static class State {
        public final String name;
        public final StateType type;
        public Runnable onEnter;
        public Runnable onExit;

        public State(String name, StateType type) {
            this.name = name;
            this.type = type;
        }

        public State onEnter(Runnable action) { this.onEnter = action; return this; }
        public State onExit(Runnable action) { this.onExit = action; return this; }
    }

    public static class Transition {
        public final String from;
        public final String to;
        public final String event;
        public final Predicate<Map<String, Object>> guard;

        public Transition(String from, String to, String event, Predicate<Map<String, Object>> guard) {
            this.from = from;
            this.to = to;
            this.event = event;
            this.guard = guard;
        }
    }
}