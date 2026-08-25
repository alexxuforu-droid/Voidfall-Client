package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.core.TaskScheduler;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;
import java.time.*;
import java.util.function.Supplier;

/**
 * Schedule System (Phase 3.3): Time-based automation and recurring tasks.
 * - Cron-like scheduling for modules
 * - Time-based activation (day/night, specific hours)
 * - Recurring tasks with intervals
 * - One-time delayed execution
 */
public class ScheduleSystem {

    private static ScheduleSystem instance;

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private final Map<String, ScheduledTask> scheduledTasks = new ConcurrentHashMap<>();
    private final Map<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();

    private ScheduleSystem() {}

    public static ScheduleSystem getInstance() {
        if (instance == null) {
            instance = new ScheduleSystem();
        }
        return instance;
    }

    /** Schedule a recurring module activation */
    public String scheduleRecurring(String name, String moduleName, Map<String, Object> settings, 
                                    long initialDelay, long period, TimeUnit unit) {
        String id = name + "_" + UUID.randomUUID().toString().substring(0, 8);
        
        Runnable runnable = () -> {
            Module module = ModuleManager.getInstance().getModule(moduleName);
            if (module != null && !module.isEnabled()) {
                // Apply settings
                for (var entry : settings.entrySet()) {
                    var setting = module.getSetting(entry.getKey());
                    if (setting != null) {
                        try {
                            if (entry.getValue() instanceof Boolean b) setting.setToggle(b);
                            else if (entry.getValue() instanceof Number n) setting.setNumber(n.intValue());
                            else if (entry.getValue() instanceof String s) {
                                String[] opts = setting.getDropdownOptions();
                                for (int i = 0; i < opts.length; i++) {
                                    if (opts[i].equalsIgnoreCase(s)) { setting.setDropdownIndex(i); break; }
                                }
                            }
                        } catch (Exception ignored) {}
                    }
                }
                module.enable();
                VoidClientMod.LOGGER.info("Scheduled task '" + name + "' activated: " + moduleName);
            }
        };
        
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(runnable, initialDelay, period, unit);
        
        ScheduledTask scheduledTask = new ScheduledTask(id, name, moduleName, settings, 
            ScheduledTask.Type.RECURRING, initialDelay, period, unit);
        scheduledTasks.put(id, scheduledTask);
        futures.put(id, future);
        
        VoidClientMod.LOGGER.info("Scheduled recurring task: " + name + " (" + moduleName + ") every " + period + " " + unit);
        return id;
    }

    /** Schedule a one-time module activation */
    public String scheduleOnce(String name, String moduleName, Map<String, Object> settings, 
                               long delay, TimeUnit unit) {
        String id = name + "_" + UUID.randomUUID().toString().substring(0, 8);
        
        Runnable task = () -> {
            Module module = ModuleManager.getInstance().getModule(moduleName);
            if (module != null && !module.isEnabled()) {
                for (var entry : settings.entrySet()) {
                    var setting = module.getSetting(entry.getKey());
                    if (setting != null) {
                        try {
                            if (entry.getValue() instanceof Boolean b) setting.setToggle(b);
                            else if (entry.getValue() instanceof Number n) setting.setNumber(n.intValue());
                            else if (entry.getValue() instanceof String s) {
                                String[] opts = setting.getDropdownOptions();
                                for (int i = 0; i < opts.length; i++) {
                                    if (opts[i].equalsIgnoreCase(s)) { setting.setDropdownIndex(i); break; }
                                }
                            }
                        } catch (Exception ignored) {}
                    }
                }
                module.enable();
                VoidClientMod.LOGGER.info("Scheduled task '" + name + "' activated: " + moduleName);
            }
            
            // Clean up after execution
            futures.remove(id);
            scheduledTasks.remove(id);
        };
        
        ScheduledFuture<?> future = scheduler.schedule(task, delay, unit);
        
        ScheduledTask st = new ScheduledTask(id, name, moduleName, settings,
            ScheduledTask.Type.ONCE, delay, 0, unit);
        scheduledTasks.put(id, st);
        futures.put(id, future);
        
        VoidClientMod.LOGGER.info("Scheduled one-time task: " + name + " (" + moduleName + ") in " + delay + " " + unit);
        return id;
    }

    /** Schedule at specific time of day (cron-like) — uses REAL WORLD TIME */
    public String scheduleAtTime(String name, String moduleName, Map<String, Object> settings,
                                 int hour, int minute, TimeZone timezone) {
        String id = name + "_" + UUID.randomUUID().toString().substring(0, 8);
        
        Runnable checkAndRun = () -> {
            ZonedDateTime now = ZonedDateTime.now(timezone.toZoneId());
            if (now.getHour() == hour && now.getMinute() == minute) {
                Module module = ModuleManager.getInstance().getModule(moduleName);
                if (module != null && !module.isEnabled()) {
                    for (var entry : settings.entrySet()) {
                        var setting = module.getSetting(entry.getKey());
                        if (setting != null) {
                            try {
                                if (entry.getValue() instanceof Boolean b) setting.setToggle(b);
                                else if (entry.getValue() instanceof Number n) setting.setNumber(n.intValue());
                                else if (entry.getValue() instanceof String s) {
                                    String[] opts = setting.getDropdownOptions();
                                    for (int i = 0; i < opts.length; i++) {
                                        if (opts[i].equalsIgnoreCase(s)) { setting.setDropdownIndex(i); break; }
                                    }
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                    module.enable();
                    VoidClientMod.LOGGER.info("Time-scheduled task '" + name + "' activated: " + moduleName);
                }
            }
        };
        
        // Check every minute
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(checkAndRun, 0, 1, TimeUnit.MINUTES);
        
        ScheduledTask task = new ScheduledTask(id, name, moduleName, settings,
            ScheduledTask.Type.CRON, 0, 1, TimeUnit.MINUTES);
        task.cronExpression = String.format("%d %d * * *", minute, hour);
        scheduledTasks.put(id, task);
        futures.put(id, future);
        
        return id;
    }
    
    /** Schedule at specific MINECRAFT WORLD TIME (ticks 0-24000, where 6000=noon, 18000=midnight) */
    public String scheduleAtWorldTime(String name, String moduleName, Map<String, Object> settings,
                                      int worldTimeTicks) {
        String id = name + "_" + UUID.randomUUID().toString().substring(0, 8);
        
        Runnable checkAndRun = () -> {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var world = mc.world;
            if (world == null) return;
            
            long worldTime = world.getTimeOfDay() % 24000;
            // Allow small tolerance (20 ticks = 1 second)
            if (Math.abs(worldTime - worldTimeTicks) <= 20) {
                Module module = ModuleManager.getInstance().getModule(moduleName);
                if (module != null && !module.isEnabled()) {
                    for (var entry : settings.entrySet()) {
                        var setting = module.getSetting(entry.getKey());
                        if (setting != null) {
                            try {
                                if (entry.getValue() instanceof Boolean b) setting.setToggle(b);
                                else if (entry.getValue() instanceof Number n) setting.setNumber(n.intValue());
                                else if (entry.getValue() instanceof String s) {
                                    String[] opts = setting.getDropdownOptions();
                                    for (int i = 0; i < opts.length; i++) {
                                        if (opts[i].equalsIgnoreCase(s)) { setting.setDropdownIndex(i); break; }
                                    }
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                    module.enable();
                    VoidClientMod.LOGGER.info("World-time scheduled task '" + name + "' activated: " + moduleName);
                }
            }
        };
        
        // Check every game tick (20 times/second)
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(checkAndRun, 0, 50, TimeUnit.MILLISECONDS);
        
        ScheduledTask task = new ScheduledTask(id, name, moduleName, settings,
            ScheduledTask.Type.CRON, 0, 50, TimeUnit.MILLISECONDS);
        task.cronExpression = String.format("world_time:%d", worldTimeTicks);
        scheduledTasks.put(id, task);
        futures.put(id, future);
        
        return id;
    }

    /** Schedule based on game condition */
    public String scheduleWhen(String name, String moduleName, Map<String, Object> settings,
                               Supplier<Boolean> condition, long checkInterval, TimeUnit unit) {
        String id = name + "_" + UUID.randomUUID().toString().substring(0, 8);
        
        Runnable checkAndRun = () -> {
            if (condition.get()) {
                Module module = ModuleManager.getInstance().getModule(moduleName);
                if (module != null && !module.isEnabled()) {
                    for (var entry : settings.entrySet()) {
                        var setting = module.getSetting(entry.getKey());
                        if (setting != null) {
                            try {
                                if (entry.getValue() instanceof Boolean b) setting.setToggle(b);
                                else if (entry.getValue() instanceof Number n) setting.setNumber(n.intValue());
                                else if (entry.getValue() instanceof String s) {
                                    String[] opts = setting.getDropdownOptions();
                                    for (int i = 0; i < opts.length; i++) {
                                        if (opts[i].equalsIgnoreCase(s)) { setting.setDropdownIndex(i); break; }
                                    }
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                    module.enable();
                    VoidClientMod.LOGGER.info("Condition-scheduled task '" + name + "' activated: " + moduleName);
                    
                    // Cancel after activation
                    cancelTask(id);
                }
            }
        };
        
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(checkAndRun, 0, checkInterval, unit);
        
        ScheduledTask task = new ScheduledTask(id, name, moduleName, settings,
            ScheduledTask.Type.CONDITIONAL, 0, checkInterval, unit);
        scheduledTasks.put(id, task);
        futures.put(id, future);
        
        return id;
    }

    /** Cancel a scheduled task */
    public boolean cancelTask(String id) {
        ScheduledFuture<?> future = futures.remove(id);
        scheduledTasks.remove(id);
        if (future != null) {
            future.cancel(false);
            VoidClientMod.LOGGER.info("Cancelled scheduled task: " + id);
            return true;
        }
        return false;
    }

    /** Cancel all tasks for a module */
    public void cancelModuleTasks(String moduleName) {
        scheduledTasks.entrySet().removeIf(entry -> {
            if (entry.getValue().moduleName.equals(moduleName)) {
                cancelTask(entry.getKey());
                return true;
            }
            return false;
        });
    }

    /** Get all scheduled tasks */
    public List<ScheduledTask> getAllTasks() {
        return new ArrayList<>(scheduledTasks.values());
    }

    /** Shutdown scheduler */
    public void shutdown() {
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
        }
    }

    // --- Data Classes ---

    public static class ScheduledTask {
        public enum Type { RECURRING, ONCE, CRON, CONDITIONAL }
        
        public final String id;
        public final String name;
        public final String moduleName;
        public final Map<String, Object> settings;
        public final Type type;
        public final long initialDelay;
        public final long period;
        public final TimeUnit unit;
        public String cronExpression;
        public final long createdTime = System.currentTimeMillis();
        public long lastRun = 0;
        public int runCount = 0;
        public boolean active = true;

        public ScheduledTask(String id, String name, String moduleName, 
                            Map<String, Object> settings, Type type,
                            long initialDelay, long period, TimeUnit unit) {
            this.id = id;
            this.name = name;
            this.moduleName = moduleName;
            this.settings = settings;
            this.type = type;
            this.initialDelay = initialDelay;
            this.period = period;
            this.unit = unit;
        }
    }

    /** Predefined schedule presets */
    public static class Presets {
        public static String dailyFarm(ScheduleSystem sys, String moduleName) {
            return sys.scheduleRecurring("Daily Farm", moduleName, Map.of(), 0, 1, TimeUnit.DAYS);
        }
        
        public static String nightMining(ScheduleSystem sys, String moduleName) {
            return sys.scheduleAtTime("Night Mining", moduleName, Map.of(), 19, 0, TimeZone.getDefault());
        }
        
        public static String dayFarming(ScheduleSystem sys, String moduleName) {
            return sys.scheduleAtTime("Day Farming", moduleName, Map.of(), 7, 0, TimeZone.getDefault());
        }
        
        public static String hourlyDeposit(ScheduleSystem sys, String moduleName) {
            return sys.scheduleRecurring("Hourly Deposit", moduleName, Map.of(), 0, 1, TimeUnit.HOURS);
        }
    }
}