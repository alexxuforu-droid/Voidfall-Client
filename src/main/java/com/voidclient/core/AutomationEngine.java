package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.notification.NotificationManager;
import com.voidclient.stats.Statistics;
import com.voidclient.safety.SafetySystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import java.util.ArrayList;
import java.util.List;

public class AutomationEngine {
    
    private static AutomationEngine instance;
    
    private List<AutomationTask> taskQueue;
    private AutomationTask currentTask;
    private boolean running;
    private int tickCounter;
    
    private AutomationEngine() {
        taskQueue = new ArrayList<>();
        currentTask = null;
        running = true;
        tickCounter = 0;
    }
    
    public static AutomationEngine getInstance() {
        if (instance == null) {
            instance = new AutomationEngine();
        }
        return instance;
    }
    
    public void tick() {
        if (!running) return;
        
        tickCounter++;
        
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        
        // Check safety first
        SafetySystem safety = VoidClientMod.getInstance().getSafetySystem();
        if (safety.getCurrentHazardLevel() == SafetySystem.HazardLevel.CRITICAL) {
            // Pause all tasks during critical hazard
            pauseAllTasks();
            return;
        }
        
        // Execute current task
        if (currentTask != null) {
            boolean completed = currentTask.execute(player);
            
            if (completed) {
                currentTask = null;
                
                // Get next task
                if (!taskQueue.isEmpty()) {
                    currentTask = taskQueue.remove(0);
                }
            }
        } else if (!taskQueue.isEmpty()) {
            currentTask = taskQueue.remove(0);
        }
        
        // Update human-like movement
        HumanLikeMovement.getInstance().tick();
        
        // Update tool manager
        ToolManager.getInstance().tick();
        
        // Update task scheduler
        TaskScheduler.getInstance().tick();
        
        // Update notifications
        NotificationManager.getInstance().tick();
        
        // Save statistics periodically
        if (tickCounter % 6000 == 0) { // Every 5 minutes
            Statistics.getInstance().save();
        }
    }
    
    // Task management
    public void addTask(AutomationTask task) {
        taskQueue.add(task);
        VoidClientMod.LOGGER.info("Task added: " + task.getName());
    }
    
    public void addTaskFirst(AutomationTask task) {
        taskQueue.add(0, task);
    }
    
    /** Chain multiple tasks together */
    public void chainTasks(AutomationTask... tasks) {
        for (AutomationTask task : tasks) {
            taskQueue.add(task);
        }
        VoidClientMod.LOGGER.info("Chained " + tasks.length + " tasks");
    }
    
    /** Add repeatable task */
    public void addRepeatTask(AutomationTask task, int times) {
        for (int i = 0; i < times; i++) {
            taskQueue.add(task);
        }
    }
    
    public void clearTasks() {
        taskQueue.clear();
        currentTask = null;
    }
    
    public void pauseAllTasks() {
        if (currentTask != null) {
            currentTask.pause();
        }
    }
    
    public void resumeAllTasks() {
        if (currentTask != null) {
            currentTask.resume();
        }
    }
    
    public void stopAllTasks() {
        clearTasks();
        HumanLikeMovement.getInstance().stop();
    }
    
    // Status
    public boolean isRunning() {
        return running;
    }
    
    public void setRunning(boolean running) {
        this.running = running;
    }
    
    public int getQueueSize() {
        return taskQueue.size();
    }
    
    public AutomationTask getCurrentTask() {
        return currentTask;
    }
    
    // Task class
    public static abstract class AutomationTask {
        private String name;
        private boolean paused;
        private boolean completed;
        
        public AutomationTask(String name) {
            this.name = name;
            this.paused = false;
            this.completed = false;
        }
        
        public abstract boolean execute(ClientPlayerEntity player);
        
        public void pause() {
            paused = true;
        }
        
        public void resume() {
            paused = false;
        }
        
        public void complete() {
            completed = true;
        }
        
        public String getName() {
            return name;
        }
        
        public boolean isPaused() {
            return paused;
        }
        
        public boolean isCompleted() {
            return completed;
        }
    }
    
    // Move task
    public static class MoveTask extends AutomationTask {
        private double targetX, targetY, targetZ;
        private double tolerance;
        
        public MoveTask(double x, double y, double z, double tolerance) {
            super("Move to " + (int)x + "," + (int)y + "," + (int)z);
            this.targetX = x;
            this.targetY = y;
            this.targetZ = z;
            this.tolerance = tolerance;
        }
        
        @Override
        public boolean execute(ClientPlayerEntity player) {
            if (isPaused()) return false;
            
            double distance = player.squaredDistanceTo(targetX, targetY, targetZ);
            
            if (distance < tolerance * tolerance) {
                HumanLikeMovement.getInstance().stop();
                complete();
                return true;
            }
            
            HumanLikeMovement.getInstance().moveTo(targetX, targetY, targetZ);
            return false;
        }
    }
    
    // Break block task
    public static class BreakBlockTask extends AutomationTask {
        private net.minecraft.util.math.BlockPos targetPos;
        private int breakTime;
        private int currentTick;
        
        public BreakBlockTask(net.minecraft.util.math.BlockPos pos) {
            super("Break block at " + pos.getX() + "," + pos.getY() + "," + pos.getZ());
            this.targetPos = pos;
            this.breakTime = 20; // Default 1 second
            this.currentTick = 0;
        }
        
        @Override
        public boolean execute(ClientPlayerEntity player) {
            if (isPaused()) return false;
            
            // Look at block
            HumanLikeMovement.getInstance().lookAt(
                targetPos.getX() + 0.5,
                targetPos.getY() + 0.5,
                targetPos.getZ() + 0.5
            );
            
            // Break block
            PlayerController controller = PlayerController.getInstance();
            boolean breaking = controller.breakBlock(targetPos);
            
            if (breaking) {
                currentTick++;
                
                if (currentTick >= breakTime) {
                    Statistics.getInstance().addBlocksMined(1);
                    complete();
                    return true;
                }
            }
            
            return false;
        }
    }
    
    // Place block task
    public static class PlaceBlockTask extends AutomationTask {
        private net.minecraft.util.math.BlockPos targetPos;
        private net.minecraft.util.math.Direction face;
        
        public PlaceBlockTask(net.minecraft.util.math.BlockPos pos, net.minecraft.util.math.Direction face) {
            super("Place block at " + pos.getX() + "," + pos.getY() + "," + pos.getZ());
            this.targetPos = pos;
            this.face = face;
        }
        
        @Override
        public boolean execute(ClientPlayerEntity player) {
            if (isPaused()) return false;
            
            // Look at block
            HumanLikeMovement.getInstance().lookAt(
                targetPos.getX() + 0.5,
                targetPos.getY() + 0.5,
                targetPos.getZ() + 0.5
            );
            
            // Place block
            PlayerController controller = PlayerController.getInstance();
            boolean placed = controller.placeBlock(targetPos, face);
            
            if (placed) {
                Statistics.getInstance().addBlocksPlaced(1);
                complete();
                return true;
            }
            
            return false;
        }
    }
    
    // Interact block task
    public static class InteractBlockTask extends AutomationTask {
        private net.minecraft.util.math.BlockPos targetPos;
        
        public InteractBlockTask(net.minecraft.util.math.BlockPos pos) {
            super("Interact with block at " + pos.getX() + "," + pos.getY() + "," + pos.getZ());
            this.targetPos = pos;
        }
        
        @Override
        public boolean execute(ClientPlayerEntity player) {
            if (isPaused()) return false;
            
            // Look at block
            HumanLikeMovement.getInstance().lookAt(
                targetPos.getX() + 0.5,
                targetPos.getY() + 0.5,
                targetPos.getZ() + 0.5
            );
            
            // Interact
            PlayerController controller = PlayerController.getInstance();
            boolean interacted = controller.interactBlock(targetPos);
            
            if (interacted) {
                complete();
                return true;
            }
            
            return false;
        }
    }
    
    // Attack entity task
    public static class AttackEntityTask extends AutomationTask {
        private net.minecraft.entity.Entity targetEntity;
        
        public AttackEntityTask(net.minecraft.entity.Entity entity) {
            super("Attack " + entity.getName().getString());
            this.targetEntity = entity;
        }
        
        @Override
        public boolean execute(ClientPlayerEntity player) {
            if (isPaused()) return false;
            
            if (!targetEntity.isAlive()) {
                complete();
                return true;
            }
            
            // Look at entity
            HumanLikeMovement.getInstance().lookAt(
                targetEntity.getX(),
                targetEntity.getY() + targetEntity.getHeight() / 2,
                targetEntity.getZ()
            );
            
            // Attack
            PlayerController controller = PlayerController.getInstance();
            boolean attacked = controller.attackEntity(targetEntity);
            
            if (attacked) {
                Statistics.getInstance().addMobsKilled(1);
                complete();
                return true;
            }
            
            return false;
        }
    }
    
    // Delay task
    public static class DelayTask extends AutomationTask {
        private int delayTicks;
        private int currentTick;
        
        public DelayTask(int ticks) {
            super("Wait " + ticks + " ticks");
            this.delayTicks = ticks;
            this.currentTick = 0;
        }
        
        @Override
        public boolean execute(ClientPlayerEntity player) {
            if (isPaused()) return false;
            
            currentTick++;
            
            if (currentTick >= delayTicks) {
                complete();
                return true;
            }
            
            return false;
        }
    }
    
    // Compound task (sequence of tasks)
    public static class CompoundTask extends AutomationTask {
        private List<AutomationTask> tasks;
        private int currentTaskIndex;
        
        public CompoundTask(String name, List<AutomationTask> tasks) {
            super(name);
            this.tasks = tasks;
            this.currentTaskIndex = 0;
        }
        
        @Override
        public boolean execute(ClientPlayerEntity player) {
            if (isPaused()) return false;
            
            if (currentTaskIndex >= tasks.size()) {
                complete();
                return true;
            }
            
            AutomationTask currentSubTask = tasks.get(currentTaskIndex);
            boolean subTaskComplete = currentSubTask.execute(player);
            
            if (subTaskComplete) {
                currentTaskIndex++;
            }
            
            return false;
        }
    }
}
