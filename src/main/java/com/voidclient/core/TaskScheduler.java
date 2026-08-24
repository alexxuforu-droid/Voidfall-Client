package com.voidclient.core;

import com.voidclient.VoidClientMod;

import java.util.*;
import java.util.concurrent.*;

public class TaskScheduler {
    
    private static TaskScheduler instance;
    
    private List<Task> taskQueue;
    private Map<String, Task> scheduledTasks;
    private boolean running;
    private int maxConcurrentTasks;
    
    private TaskScheduler() {
        taskQueue = new ArrayList<>();
        scheduledTasks = new HashMap<>();
        running = true;
        maxConcurrentTasks = 5;
    }
    
    public static TaskScheduler getInstance() {
        if (instance == null) {
            instance = new TaskScheduler();
        }
        return instance;
    }
    
    public void tick() {
        if (!running) return;
        
        // Execute ready tasks
        Iterator<Task> iterator = taskQueue.iterator();
        while (iterator.hasNext()) {
            Task task = iterator.next();
            
            if (task.isReady()) {
                task.execute();
                
                if (task.isComplete()) {
                    iterator.remove();
                    scheduledTasks.remove(task.getId());
                }
            }
        }
    }
    
    // Schedule a task
    public String schedule(Runnable action, int delayTicks) {
        String id = UUID.randomUUID().toString();
        Task task = new Task(id, action, delayTicks);
        taskQueue.add(task);
        scheduledTasks.put(id, task);
        return id;
    }
    
    public String scheduleRepeating(Runnable action, int intervalTicks, int repeatCount) {
        String id = UUID.randomUUID().toString();
        Task task = new Task(id, action, 0, intervalTicks, repeatCount);
        taskQueue.add(task);
        scheduledTasks.put(id, task);
        return id;
    }
    
    public String scheduleRepeating(Runnable action, int intervalTicks) {
        return scheduleRepeating(action, intervalTicks, -1); // Infinite
    }
    
    // Cancel a task
    public boolean cancel(String taskId) {
        Task task = scheduledTasks.remove(taskId);
        if (task != null) {
            task.cancel();
            taskQueue.remove(task);
            return true;
        }
        return false;
    }
    
    // Cancel all tasks
    public void cancelAll() {
        for (Task task : taskQueue) {
            task.cancel();
        }
        taskQueue.clear();
        scheduledTasks.clear();
    }
    
    // Pause/Resume
    public void pause() {
        running = false;
    }
    
    public void resume() {
        running = true;
    }
    
    public boolean isRunning() {
        return running;
    }
    
    // Get task count
    public int getTaskCount() {
        return taskQueue.size();
    }
    
    // Task class
    private static class Task {
        private String id;
        private Runnable action;
        private int delayTicks;
        private int intervalTicks;
        private int repeatCount;
        private int currentTick;
        private int executionsLeft;
        private boolean cancelled;
        
        public Task(String id, Runnable action, int delayTicks) {
            this.id = id;
            this.action = action;
            this.delayTicks = delayTicks;
            this.intervalTicks = 0;
            this.repeatCount = 1;
            this.currentTick = 0;
            this.executionsLeft = 1;
            this.cancelled = false;
        }
        
        public Task(String id, Runnable action, int delayTicks, int intervalTicks, int repeatCount) {
            this.id = id;
            this.action = action;
            this.delayTicks = delayTicks;
            this.intervalTicks = intervalTicks;
            this.repeatCount = repeatCount;
            this.currentTick = 0;
            this.executionsLeft = repeatCount;
            this.cancelled = false;
        }
        
        public void execute() {
            if (cancelled || executionsLeft == 0) return;
            
            currentTick++;
            
            if (currentTick >= delayTicks) {
                try {
                    action.run();
                } catch (Exception e) {
                    VoidClientMod.LOGGER.error("Task execution failed: " + id, e);
                }
                
                executionsLeft--;
                
                if (repeatCount > 0 && executionsLeft > 0) {
                    // Reset for next execution
                    currentTick = 0;
                    delayTicks = intervalTicks;
                }
            }
        }
        
        public boolean isReady() {
            return !cancelled && executionsLeft > 0;
        }
        
        public boolean isComplete() {
            return executionsLeft == 0 || cancelled;
        }
        
        public void cancel() {
            cancelled = true;
        }
        
        public String getId() {
            return id;
        }
    }
}
