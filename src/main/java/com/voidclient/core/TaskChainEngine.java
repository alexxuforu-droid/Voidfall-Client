package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.function.Predicate;

/**
 * Task chaining system (Phase 2.1): allows modules to chain together
 * Mine → Smelt → Craft → Build with automatic transitions.
 */
public class TaskChainEngine {

    private static TaskChainEngine instance;

    private final List<TaskChain> activeChains = new ArrayList<>();
    private final Map<String, TaskChainTemplate> templates = new HashMap<>();

    private TaskChainEngine() {
        registerDefaultTemplates();
    }

    public static TaskChainEngine getInstance() {
        if (instance == null) {
            instance = new TaskChainEngine();
        }
        return instance;
    }

    public void tick() {
        Iterator<TaskChain> it = activeChains.iterator();
        while (it.hasNext()) {
            TaskChain chain = it.next();
            chain.tick();
            if (chain.isComplete()) {
                it.remove();
                VoidClientMod.LOGGER.info("Task chain completed: " + chain.getName());
            }
        }
    }

    /** Start a chain from a template by name */
    public TaskChain startChain(String templateName) {
        TaskChainTemplate template = templates.get(templateName);
        if (template == null) {
            VoidClientMod.LOGGER.warn("Unknown task chain template: " + templateName);
            return null;
        }
        TaskChain chain = template.create();
        activeChains.add(chain);
        chain.start();
        return chain;
    }

    /** Start a custom chain from a list of steps */
    public TaskChain startCustomChain(String name, List<ChainStep> steps) {
        TaskChain chain = new TaskChain(name, steps);
        activeChains.add(chain);
        chain.start();
        return chain;
    }

    public void stopAll() {
        for (TaskChain chain : activeChains) {
            chain.stop();
        }
        activeChains.clear();
    }

    public List<TaskChain> getActiveChains() {
        return Collections.unmodifiableList(activeChains);
    }

    public void registerTemplate(TaskChainTemplate template) {
        templates.put(template.getName(), template);
    }

    private void registerDefaultTemplates() {
        // Mine → Smelt → Craft → Store — real predicates (not just inventoryFull / c->true)
        registerTemplate(new TaskChainTemplate("mine-smelt-craft-store", "Mine → Smelt → Craft → Store",
            List.of(
                new ChainStep("AreaMineModule", Map.of(), c -> checkInventoryFull(0.8f) || isModuleDone("AreaMineModule")),
                new ChainStep("SmeltModule", Map.of(), c -> InventoryManager.getInstance().getFreeSlots() > 8 || isModuleDone("SmeltModule")),
                new ChainStep("CraftModule", Map.of(), c -> InventoryManager.getInstance().getFreeSlots() > 5 || isModuleDone("CraftModule")),
                new ChainStep("DepositModule", Map.of(), c -> InventoryManager.getInstance().getFreeSlots() > 20 || isModuleDone("DepositModule"))
            )));

        // Farm → Craft → Store
        registerTemplate(new TaskChainTemplate("farm-craft-store", "Farm → Craft → Store",
            List.of(
                new ChainStep("CropFarmModule", Map.of(), c -> checkInventoryFull(0.85f) || isModuleDone("CropFarmModule")),
                new ChainStep("CraftModule", Map.of(), c -> InventoryManager.getInstance().getFreeSlots() > 5 || isModuleDone("CraftModule")),
                new ChainStep("DepositModule", Map.of(), c -> InventoryManager.getInstance().getFreeSlots() > 20 || isModuleDone("DepositModule"))
            )));

        // Woodcut → Craft → Store
        registerTemplate(new TaskChainTemplate("woodcut-craft-store", "Woodcut → Craft → Store",
            List.of(
                new ChainStep("WoodcutModule", Map.of(), c -> checkInventoryFull(0.85f) || isModuleDone("WoodcutModule")),
                new ChainStep("CraftModule", Map.of(), c -> InventoryManager.getInstance().getFreeSlots() > 5 || isModuleDone("CraftModule")),
                new ChainStep("DepositModule", Map.of(), c -> InventoryManager.getInstance().getFreeSlots() > 20 || isModuleDone("DepositModule"))
            )));
    }

    private static boolean isModuleDone(String name) {
        var m = ModuleManager.getInstance().getModule(name);
        return m != null && !m.isEnabled();
    }

    private static boolean checkInventoryFull(float threshold) {
        var inv = com.voidclient.core.InventoryManager.getInstance();
        return inv.getFreeSlots() <= (int) (36 * (1 - threshold));
    }

    /** A reusable chain template */
    public static class TaskChainTemplate {
        private final String name;
        private final String description;
        private final List<ChainStep> steps;

        public TaskChainTemplate(String name, String description, List<ChainStep> steps) {
            this.name = name;
            this.description = description;
            this.steps = steps;
        }

        public String getName() { return name; }
        public String getDescription() { return description; }
        public List<ChainStep> getSteps() { return steps; }

        public TaskChain create() {
            return new TaskChain(name, new ArrayList<>(steps));
        }
    }

    /** Single step in a chain: module name + settings + transition condition */
    public static class ChainStep {
        public final String moduleName;
        public final Map<String, Object> settings;
        public final Predicate<TaskChain> transitionCondition;

        public ChainStep(String moduleName, Map<String, Object> settings, Predicate<TaskChain> transitionCondition) {
            this.moduleName = moduleName;
            this.settings = settings;
            this.transitionCondition = transitionCondition;
        }
    }

    /** Active executing chain */
    public static class TaskChain {
        private final String name;
        private final List<ChainStep> steps;
        private int currentStepIndex = 0;
        private boolean running = false;
        private boolean completed = false;
        private Module currentModule = null;

        public TaskChain(String name, List<ChainStep> steps) {
            this.name = name;
            this.steps = steps;
        }

        public void start() {
            running = true;
            advanceToNextStep();
        }

        public void tick() {
            if (!running || completed || currentModule == null) return;

            if (!currentModule.isEnabled()) {
                // Module stopped unexpectedly, try to restart or advance
                if (!advanceToNextStep()) {
                    stop();
                }
                return;
            }

            // Check transition condition — increment index BEFORE advancing so we don't re-enable same module
            if (currentStepIndex < steps.size() && steps.get(currentStepIndex).transitionCondition.test(this)) {
                VoidClientMod.LOGGER.info("Chain '" + name + "': transitioning from " + currentModule.getName());
                currentModule.disable();
                currentModule = null;
                currentStepIndex++;
                advanceToNextStep();
            }
        }

        private boolean advanceToNextStep() {
            while (currentStepIndex < steps.size()) {
                ChainStep step = steps.get(currentStepIndex);
                Module module = ModuleManager.getInstance().getModule(step.moduleName);
                if (module == null) {
                    VoidClientMod.LOGGER.warn("Chain '" + name + "': module not found: " + step.moduleName);
                    currentStepIndex++;
                    continue;
                }

                // Apply step settings
                for (Map.Entry<String, Object> entry : step.settings.entrySet()) {
                    var setting = module.getSetting(entry.getKey());
                    if (setting != null) {
                        try {
                            if (entry.getValue() instanceof Boolean b) setting.setToggle(b);
                            else if (entry.getValue() instanceof Number n) setting.setNumber(n.intValue());
                            else if (entry.getValue() instanceof String s) {
                                // dropdown
                                for (int i = 0; i < setting.getDropdownOptions().length; i++) {
                                    if (setting.getDropdownOptions()[i].equals(s)) {
                                        setting.setDropdownIndex(i);
                                        break;
                                    }
                                }
                            }
                        } catch (Exception e) {
                            VoidClientMod.LOGGER.warn("Failed to apply setting " + entry.getKey(), e);
                        }
                    }
                }

                module.enable();
                currentModule = module;
                VoidClientMod.LOGGER.info("Chain '" + name + "': started step " + (currentStepIndex + 1) + "/" + steps.size() + " - " + module.getName());
                return true;
            }

            // No more steps
            completed = true;
            running = false;
            return false;
        }

        public void stop() {
            if (currentModule != null) {
                currentModule.disable();
                currentModule = null;
            }
            running = false;
            completed = true;
        }

        public boolean isComplete() { return completed; }
        public boolean isRunning() { return running; }
        public String getName() { return name; }
        public int getCurrentStep() { return currentStepIndex + 1; }
        public int getTotalSteps() { return steps.size(); }
        public String getCurrentModuleName() { return currentModule != null ? currentModule.getName() : "none"; }
    }
}