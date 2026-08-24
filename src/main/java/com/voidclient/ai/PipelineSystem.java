package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.TaskScheduler;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/**
 * Pipeline System (Phase 3.3): Continuous automation pipelines.
 * - Mine -> Smelt -> Craft -> Store pipelines
 * - Multi-stage workflows with branching
 * - Error recovery and retry logic
 * - State machine per pipeline
 */
public class PipelineSystem {

    private static PipelineSystem instance;

    private final Map<String, Pipeline> pipelines = new ConcurrentHashMap<>();
    private final Map<String, PipelineExecution> activeExecutions = new ConcurrentHashMap<>();
    private final TaskScheduler taskScheduler = TaskScheduler.getInstance();

    private PipelineSystem() {}

    public static PipelineSystem getInstance() {
        if (instance == null) {
            instance = new PipelineSystem();
        }
        return instance;
    }

    /** Create a new pipeline */
    public Pipeline createPipeline(String id, String name, List<PipelineStage> stages) {
        Pipeline pipeline = new Pipeline(id, name, stages);
        pipelines.put(id, pipeline);
        VoidClientMod.LOGGER.info("Created pipeline: " + name + " (" + id + ") with " + stages.size() + " stages");
        return pipeline;
    }

    /** Start a pipeline execution */
    public String startPipeline(String pipelineId) {
        Pipeline pipeline = pipelines.get(pipelineId);
        if (pipeline == null) {
            VoidClientMod.LOGGER.warn("Pipeline not found: " + pipelineId);
            return null;
        }

        String executionId = pipelineId + "_" + UUID.randomUUID().toString().substring(0, 8);
        PipelineExecution execution = new PipelineExecution(executionId, pipeline);
        activeExecutions.put(executionId, execution);
        
        // Start first stage
        advanceExecution(execution);
        
        VoidClientMod.LOGGER.info("Started pipeline execution: " + pipeline.name + " (" + executionId + ")");
        return executionId;
    }

    /** Advance to next stage in pipeline */
    private void advanceExecution(PipelineExecution execution) {
        Pipeline pipeline = execution.pipeline;
        
        if (execution.currentStage >= pipeline.stages.size()) {
            // Pipeline complete
            execution.status = PipelineExecution.Status.COMPLETED;
            execution.endTime = System.currentTimeMillis();
            activeExecutions.remove(execution.id);
            VoidClientMod.LOGGER.info("Pipeline completed: " + pipeline.name + " (" + execution.id + ")");
            return;
        }

        PipelineStage stage = pipeline.stages.get(execution.currentStage);
        execution.status = PipelineExecution.Status.RUNNING;
        execution.currentStageName = stage.name;
        
        VoidClientMod.LOGGER.info("Pipeline " + execution.id + ": Starting stage " + (execution.currentStage + 1) + "/" + pipeline.stages.size() + " - " + stage.name);

        // Enable module for this stage
        Module module = ModuleManager.getInstance().getModule(stage.moduleName);
        if (module == null) {
            VoidClientMod.LOGGER.warn("Pipeline " + execution.id + ": Module not found: " + stage.moduleName);
            execution.currentStage++;
            advanceExecution(execution);
            return;
        }

        // Apply stage settings
        for (var entry : stage.settings.entrySet()) {
            var setting = module.getSetting(entry.getKey());
            if (setting != null) {
                try {
                    Object val = entry.getValue();
                    if (val instanceof Boolean b) setting.setToggle(b);
                    else if (val instanceof Number n) setting.setNumber(n.intValue());
                    else if (val instanceof String s) {
                        String[] opts = setting.getDropdownOptions();
                        for (int i = 0; i < opts.length; i++) {
                            if (opts[i].equalsIgnoreCase(s)) { setting.setDropdownIndex(i); break; }
                        }
                    }
                } catch (Exception ignored) {}
            }
        }

        // Check pre-conditions
        if (stage.preCondition != null && !stage.preCondition.get()) {
            execution.status = PipelineExecution.Status.WAITING;
            // Schedule re-check
            TaskScheduler.getInstance().schedule(() -> advanceExecution(execution), 5000);
            return;
        }

        module.enable();
        execution.stageStartTime = System.currentTimeMillis();

        // Schedule completion check
        scheduleStageCompletion(execution, stage);
    }

    private void scheduleStageCompletion(PipelineExecution execution, PipelineStage stage) {
        int timeout = estimateStageTimeout(stage);
        
        TaskScheduler.getInstance().schedule(() -> {
            PipelineExecution exec = activeExecutions.get(execution.id);
            if (exec == null || exec.status != PipelineExecution.Status.RUNNING) return;
            
            // Check completion condition
            boolean complete = false;
            if (stage.completionCondition != null) {
                complete = stage.completionCondition.get();
            } else {
                // Default: check if module is still running
                Module module = ModuleManager.getInstance().getModule(stage.moduleName);
                complete = module == null || !module.isEnabled();
            }
            
            if (complete) {
                Module module = ModuleManager.getInstance().getModule(stage.moduleName);
                if (module != null) module.disable();
                exec.currentStage++;
                advanceExecution(exec);
            } else {
                // Retry with backoff
                long elapsed = System.currentTimeMillis() - exec.stageStartTime;
                if (elapsed > stage.maxDuration) {
                    // Timeout - handle based on retry policy
                    handleStageTimeout(exec, stage);
                } else {
                    // Re-check later
                    TaskScheduler.getInstance().schedule(() -> scheduleStageCompletion(exec, stage), 5000);
                }
            }
        }, timeout);
    }

    private void handleStageTimeout(PipelineExecution execution, PipelineStage stage) {
        if (stage.retryCount < stage.maxRetries) {
            stage.retryCount++;
            VoidClientMod.LOGGER.warn("Pipeline " + execution.id + ": Stage " + stage.name + " timed out, retry " + stage.retryCount + "/" + stage.maxRetries);
            
            // Re-enable module for retry
            Module module = ModuleManager.getInstance().getModule(stage.moduleName);
            if (module != null) {
                module.enable();
                execution.stageStartTime = System.currentTimeMillis();
                scheduleStageCompletion(execution, stage);
            }
        } else {
            // Max retries exceeded
            if (stage.critical) {
                execution.status = PipelineExecution.Status.FAILED;
                execution.errorMessage = "Stage " + stage.name + " failed after " + stage.maxRetries + " retries";
                activeExecutions.remove(execution.id);
                VoidClientMod.LOGGER.error("Pipeline failed: " + execution.pipeline.name + " - " + execution.errorMessage);
            } else {
                // Skip non-critical stage
                execution.currentStage++;
                advanceExecution(execution);
            }
        }
    }

    private int estimateStageTimeout(PipelineStage stage) {
        // Return timeout in milliseconds
        String module = stage.moduleName.toLowerCase();
        if (module.contains("mine") || module.contains("farm")) return 5 * 60 * 1000; // 5 min
        if (module.contains("craft") || module.contains("smelt")) return 60 * 1000; // 1 min
        if (module.contains("build")) return 2 * 60 * 1000; // 2 min
        return 60 * 1000; // 1 min default
    }

    // --- Pipeline Templates ---

    /** Create standard mining pipeline: Mine -> Smelt -> Craft -> Store */
    public Pipeline createMiningPipeline() {
        return createPipeline("mining_pipeline", "Mining Pipeline", List.of(
            new PipelineStage("Mine Ores", "AreaMineModule", 
                Map.of("target", "diamond_ore", "count", 64),
                () -> true, // pre-condition
                () -> { // completion
                    var m = ModuleManager.getInstance().getModule("AreaMineModule");
                    return m == null || !m.isEnabled();
                }, true, 3, 5 * 60 * 1000),
            
            new PipelineStage("Smelt Ores", "SmeltModule",
                Map.of("input", "raw_iron"),
                () -> ResourceTracker.getInstance().getNetGain("minecraft:raw_iron") >= 10,
                () -> { var m = ModuleManager.getInstance().getModule("SmeltModule"); return m == null || !m.isEnabled(); },
                false, 2, 60 * 1000),

            new PipelineStage("Craft Tools", "CraftModule",
                Map.of("recipe", "iron_pickaxe"),
                () -> ResourceTracker.getInstance().getNetGain("minecraft:iron_ingot") >= 10,
                () -> { var m = ModuleManager.getInstance().getModule("CraftModule"); return m == null || !m.isEnabled(); },
                false, 1, 30 * 1000),

            new PipelineStage("Store Items", "DepositModule",
                Map.of(),
                () -> InventoryManager.getInstance().getFreeSlots() < 10,
                () -> { var m = ModuleManager.getInstance().getModule("DepositModule"); return m == null || !m.isEnabled() || InventoryManager.getInstance().getFreeSlots() > 20; },
                false, 1, 30 * 1000)
        ));
    }

    /** Create farming pipeline: Farm -> Process -> Store */
    public Pipeline createFarmingPipeline() {
        return createPipeline("farming_pipeline", "Farming Pipeline", List.of(
            new PipelineStage("Harvest Crops", "CropFarmModule",
                Map.of("crop", "wheat", "size", "20x20"),
                () -> InventoryManager.getInstance().getFreeSlots() > 2,
                () -> { var m = ModuleManager.getInstance().getModule("CropFarmModule"); return m == null || !m.isEnabled(); },
                true, 3, 10 * 60 * 1000),

            new PipelineStage("Auto-Brew", "AutoBrewerModule",
                Map.of("recipe", "healing"),
                () -> ResourceTracker.getInstance().getNetGain("minecraft:glass_bottle") > 20,
                () -> { var m = ModuleManager.getInstance().getModule("AutoBrewerModule"); return m == null || !m.isEnabled(); },
                false, 2, 5 * 60 * 1000),

            new PipelineStage("Store Products", "DepositModule",
                Map.of(),
                () -> InventoryManager.getInstance().getFreeSlots() < 10,
                () -> { var m = ModuleManager.getInstance().getModule("DepositModule"); return m == null || !m.isEnabled() || InventoryManager.getInstance().getFreeSlots() > 20; },
                false, 1, 30 * 1000)
        ));
    }

    // --- Getters ---

    public Map<String, Pipeline> getPipelines() {
        return Collections.unmodifiableMap(pipelines);
    }

    public Map<String, PipelineExecution> getActiveExecutions() {
        return Collections.unmodifiableMap(activeExecutions);
    }

    public PipelineExecution getExecution(String id) {
        return activeExecutions.get(id);
    }

    public void stopExecution(String executionId) {
        PipelineExecution exec = activeExecutions.remove(executionId);
        if (exec != null) {
            exec.status = PipelineExecution.Status.CANCELLED;
            // Disable current module
            PipelineStage stage = exec.pipeline.stages.get(exec.currentStage);
            Module module = ModuleManager.getInstance().getModule(stage.moduleName);
            if (module != null) module.disable();
        }
    }

    // --- Data Classes ---

    public static class Pipeline {
        public final String id;
        public final String name;
        public final List<PipelineStage> stages;
        public boolean enabled = true;

        public Pipeline(String id, String name, List<PipelineStage> stages) {
            this.id = id;
            this.name = name;
            this.stages = stages;
        }
    }

    public static class PipelineStage {
        public final String name;
        public final String moduleName;
        public final Map<String, Object> settings;
        public final Supplier<Boolean> preCondition;
        public final Supplier<Boolean> completionCondition;
        public final boolean critical;
        public final int maxRetries;
        public final int maxDuration; // ms
        public int retryCount = 0;

        public PipelineStage(String name, String moduleName, Map<String, Object> settings,
                            Supplier<Boolean> preCondition, Supplier<Boolean> completionCondition,
                            boolean critical, int maxRetries, int maxDuration) {
            this.name = name;
            this.moduleName = moduleName;
            this.settings = settings;
            this.preCondition = preCondition;
            this.completionCondition = completionCondition;
            this.critical = critical;
            this.maxRetries = maxRetries;
            this.maxDuration = maxDuration;
        }
    }

    public static class PipelineExecution {
        public enum Status { PENDING, RUNNING, WAITING, COMPLETED, FAILED, CANCELLED }
        
        public final String id;
        public final Pipeline pipeline;
        public int currentStage = 0;
        public String currentStageName = "";
        public Status status = Status.PENDING;
        public long startTime = System.currentTimeMillis();
        public long endTime = 0;
        public long stageStartTime = 0;
        public String errorMessage = "";
        
        public PipelineExecution(String id, Pipeline pipeline) {
            this.id = id;
            this.pipeline = pipeline;
        }

        public double getProgress() {
            if (pipeline.stages.isEmpty()) return 1.0;
            return (double) currentStage / pipeline.stages.size();
        }
    }
}