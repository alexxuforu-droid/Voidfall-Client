package com.voidclient.multiplayer;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/**
 * Anti-Detection System (Phase 4.1): Make automation indistinguishable from human play.
 * - Movement randomization (timing, paths, micro-movements)
 * - Click pattern analysis (human-like intervals, occasional misses)
 * - Chat integration (auto-send messages, respond to mentions)
 * - AFK simulation (micro-movements, look around)
 * - Session management (breaks, duration limits)
 * - Statistical mimicry (match human items/min, blocks/min)
 */
public class AntiDetectionSystem {

    private static AntiDetectionSystem instance;

    // Movement randomization
    private final MovementRandomizer movementRandomizer = new MovementRandomizer();
    private final ClickPatternAnalyzer clickPatternAnalyzer = new ClickPatternAnalyzer();
    private final AFKSimulator afkSimulator = new AFKSimulator();
    private final SessionManager sessionManager = new SessionManager();
    private final StatisticalMimicry statisticalMimicry = new StatisticalMimicry();
    private final ChatIntegrator chatIntegrator = new ChatIntegrator();

    private boolean enabled = false;
    private int tickCounter = 0;

    private AntiDetectionSystem() {}

    public static AntiDetectionSystem getInstance() {
        if (instance == null) {
            instance = new AntiDetectionSystem();
        }
        return instance;
    }

    public void enable() {
        enabled = true;
        sessionManager.startSession();
        VoidClientMod.LOGGER.info("Anti-Detection System enabled");
    }

    public void disable() {
        enabled = false;
        sessionManager.endSession();
        VoidClientMod.LOGGER.info("Anti-Detection System disabled");
    }

    public void tick() {
        if (!enabled) return;
        tickCounter++;
        movementRandomizer.tick();
        clickPatternAnalyzer.tick();
        afkSimulator.tick();
        sessionManager.tick();
        statisticalMimicry.tick();
        chatIntegrator.tick();
        packetRateLimiter.tick();
        applyAntiCheatProfile();
    }

    private void applyAntiCheatProfile() {
        AntiCheatProfile profile = ServerDetector.getInstance().getActiveProfile();
        if (profile != null) {
            movementRandomizer.setProfile(profile);
            clickPatternAnalyzer.setProfile(profile);
            afkSimulator.setProfile(profile);
            sessionManager.setProfile(profile);
            statisticalMimicry.setProfile(profile);
            chatIntegrator.setProfile(profile);
        }
    }

    // --- Configuration ---

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (enabled) enable();
        else disable();
    }

    public boolean isEnabled() { return enabled; }

    // --- Getters for sub-systems ---

    public MovementRandomizer getMovementRandomizer() { return movementRandomizer; }
    public ClickPatternAnalyzer getClickPatternAnalyzer() { return clickPatternAnalyzer; }
    public AFKSimulator getAFKSimulator() { return afkSimulator; }
    public SessionManager getSessionManager() { return sessionManager; }
    public StatisticalMimicry getStatisticalMimicry() { return statisticalMimicry; }
    public ChatIntegrator getChatIntegrator() { return chatIntegrator; }

    // --- Sub-systems ---

    /**
     * Movement Randomizer: Gaussian variance, variable sprint, direction changes, lerp
     */
    public static class MovementRandomizer {
        private AntiCheatProfile profile = AntiCheatProfile.VANILLA;
        private final Random random = new Random();
        private int microMovementCounter = 0;
        private boolean isMoving = false;
        private int sprintTicks = 0;
        private int sprintDuration = 60; // 3-7s burst
        private double distanceSinceTurn = 0;
        private net.minecraft.util.math.Vec3d lastPos = net.minecraft.util.math.Vec3d.ZERO;

        public void setProfile(AntiCheatProfile profile) { this.profile = profile; }

        public void tick() {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var player = mc.player;
            if (player == null) return;
            if (!isMoving && profile.enableMicroMovements) {
                microMovementCounter++;
                if (microMovementCounter >= profile.microMovementInterval) {
                    microMovementCounter = 0;
                    // Gaussian micro look
                    player.setYaw(player.getYaw() + (float)(random.nextGaussian() * profile.microMovementAmount * 0.5));
                    player.setPitch(net.minecraft.util.math.MathHelper.clamp(player.getPitch() + (float)(random.nextGaussian() * profile.microMovementAmount * 0.5), -90, 90));
                }
            }
            boolean moving = player.input.movementForward != 0 || player.input.movementSideways != 0;
            double traveled = player.getPos().distanceTo(lastPos);
            distanceSinceTurn += traveled;
            lastPos = player.getPos();
            if (moving) {
                isMoving = true;
                // Variable sprint 3-7s bursts
                sprintTicks++;
                if (sprintTicks >= sprintDuration) {
                    // Toggle sprint
                    boolean shouldSprint = random.nextDouble() < 0.7;
                    player.setSprinting(shouldSprint);
                    sprintTicks = 0;
                    sprintDuration = 60 + random.nextInt(80); // 3-7s
                }
                if (profile.randomizeJumpTiming && player.isOnGround() && random.nextDouble() < profile.jumpChance) {
                    player.input.jumping = true;
                }
                // Direction changes during long walks: 2% per 100 blocks
                if (distanceSinceTurn > 100 && random.nextDouble() < 0.02) {
                    // Lerp turn 10-20 degrees
                    float turn = (random.nextFloat() - 0.5f) * 20;
                    float targetYaw = player.getYaw() + turn;
                    // Human-like lerp
                    float delta = net.minecraft.util.math.MathHelper.wrapDegrees(targetYaw - player.getYaw());
                    player.setYaw(player.getYaw() + delta * 0.15f);
                    distanceSinceTurn = 0;
                }
                // Acceleration/deceleration curve via lerp on velocity
                net.minecraft.util.math.Vec3d vel = player.getVelocity();
                double speed = Math.sqrt(vel.x*vel.x + vel.z*vel.z);
                if (speed > 0.1) {
                    double targetSpeed = 0.28 * (player.isSprinting() ? 1.3 : 1.0);
                    double lerp = 0.08;
                    double newSpeed = net.minecraft.util.math.MathHelper.lerp(lerp, speed, targetSpeed);
                    double factor = newSpeed / speed;
                    player.setVelocity(vel.x * factor, vel.y, vel.z * factor);
                }
            } else {
                isMoving = false;
                sprintTicks = 0;
            }
        }

        public boolean isEnableMicroMovements() { return profile.enableMicroMovements; }
        public boolean isRandomizeJumpTiming() { return profile.randomizeJumpTiming; }

        public void randomizeMovement(double[] movement) {
            if (!profile.enabled) return;
            // Gaussian not uniform
            movement[0] += random.nextGaussian() * profile.movementVariance * 0.5;
            movement[1] += random.nextGaussian() * profile.movementVariance * 0.5;
        }
    }

    /**
     * Click Pattern Analyzer: Human-like click timing and patterns
     */
    public static class ClickPatternAnalyzer {
        private AntiCheatProfile profile = AntiCheatProfile.VANILLA;
        private final Random random = new Random();
        private final Deque<Long> clickTimes = new ArrayDeque<>(100);
        private long lastClick = 0;
        private int consecutiveClicks = 0;
        private boolean lastClickMissed = false;

        public void setProfile(AntiCheatProfile profile) {
            this.profile = profile;
        }

        public void tick() {
            long now = System.currentTimeMillis();
            while (!clickTimes.isEmpty() && now - clickTimes.peekFirst() > 60000) {
                clickTimes.pollFirst();
            }
        }

        /** Get human-like delay before next click (ms) */
        public long getClickDelay() {
            if (!profile.enabled) return 0;
            
            long baseDelay = profile.baseClickDelay;
            long variance = (long) (profile.clickVariance * (random.nextDouble() - 0.5));
            long delay = baseDelay + variance;
            
            // Occasional "missed" clicks (human error)
            if (random.nextDouble() < profile.missChance) {
                lastClickMissed = true;
                return delay + (long) (profile.missDelay * (1 + random.nextDouble()));
            }
            lastClickMissed = false;
            
            // Fatigue: slower clicks after many consecutive
            if (consecutiveClicks > 10) {
                delay += (consecutiveClicks - 10) * profile.fatigueIncrease;
            }
            
            return Math.max(1, delay);
        }

        public void recordClick(boolean missed) {
            long now = System.currentTimeMillis();
            clickTimes.addLast(now);
            lastClick = now;
            if (missed) {
                consecutiveClicks = 0;
            } else {
                consecutiveClicks++;
            }
        }

        /** Get current clicks per minute */
        public double getClicksPerMinute() {
            long now = System.currentTimeMillis();
            long cutoff = now - 60000;
            return clickTimes.stream().filter(t -> t > cutoff).count();
        }
    }

    /**
     * AFK Simulator: Makes idle time look natural — Gaussian timing, entity tracking, strafe
     */
    public static class AFKSimulator {
        private AntiCheatProfile profile = AntiCheatProfile.VANILLA;
        private final Random random = new Random();
        private long lastActivity = System.currentTimeMillis();
        private boolean isAFK = false;
        private int afkPhase = 0;

        public void setProfile(AntiCheatProfile profile) { this.profile = profile; }

        public void tick() {
            if (!profile.enableAFKSimulation) return;
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var player = mc.player;
            if (player == null) return;
            long now = System.currentTimeMillis();
            long idleTime = now - lastActivity;
            boolean hasInput = mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed() ||
                              mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed() ||
                              mc.options.jumpKey.isPressed() || mc.options.sneakKey.isPressed();
            if (hasInput) { lastActivity = now; isAFK = false; afkPhase = 0; return; }
            if (idleTime > profile.afkThreshold && !isAFK) { isAFK = true; afkPhase = 1; VoidClientMod.LOGGER.debug("AFK simulation started"); }
            if (!isAFK) return;
            // Gaussian timing for realism
            double gauss = random.nextGaussian() * 0.5 + 1.0; // 0.5-1.5x
            switch (afkPhase) {
                case 1 -> {
                    if (random.nextDouble() < 0.02 * gauss) {
                        // Occasionally look at nearby entity (EntityTracker) for realism
                        try {
                            var entities = mc.world.getEntitiesByClass(net.minecraft.entity.Entity.class, player.getBoundingBox().expand(8), e -> e != player && e.isAlive());
                            if (!entities.isEmpty() && random.nextDouble() < 0.3) {
                                var nearest = entities.get(random.nextInt(entities.size()));
                                net.minecraft.util.math.Vec3d target = nearest.getEyePos();
                                net.minecraft.util.math.Vec3d eyes = player.getEyePos();
                                net.minecraft.util.math.Vec3d dir = target.subtract(eyes).normalize();
                                float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
                                float pitch = (float)Math.toDegrees(Math.atan2(-dir.y, Math.sqrt(dir.x*dir.x+dir.z*dir.z)));
                                // Lerp with smoothstep
                                float t = 0.15f;
                                player.setYaw(player.getYaw() + net.minecraft.util.math.MathHelper.wrapDegrees(yaw - player.getYaw()) * t);
                                player.setPitch(net.minecraft.util.math.MathHelper.clamp(player.getPitch() + (pitch - player.getPitch()) * t, -90, 90));
                            } else {
                                player.setYaw(player.getYaw() + (float)(random.nextGaussian() * 8));
                                player.setPitch(net.minecraft.util.math.MathHelper.clamp(player.getPitch() + (float)(random.nextGaussian() * 5), -90, 90));
                            }
                        } catch (Exception ignored) {
                            player.setYaw(player.getYaw() + (random.nextFloat() - 0.5f) * 30);
                        }
                        // Occasionally jump
                        if (random.nextDouble() < 0.005) player.jump();
                    }
                    if (random.nextDouble() < 0.001 * gauss) afkPhase = 2;
                }
                case 2 -> {
                    if (random.nextDouble() < 0.01 * gauss) {
                        // Small strafe 0.1 + Gaussian
                        player.input.movementForward = (float)(random.nextGaussian() * 0.05);
                        player.input.movementSideways = (float)(random.nextGaussian() * 0.05);
                        // Small position adjustment
                        if (random.nextDouble() < 0.3) player.input.jumping = random.nextBoolean();
                    }
                    if (random.nextDouble() < 0.001) afkPhase = 3;
                }
                case 3 -> {
                    if (profile.enableAFKChat && random.nextDouble() < 0.0001) {
                        String[] messages = {"afk", "brb", "back", "afk a sec", "one moment"};
                        mc.player.networkHandler.sendChatMessage(messages[random.nextInt(messages.length)]);
                    }
                    afkPhase = 1;
                }
            }
        }

        public void recordActivity() { lastActivity = System.currentTimeMillis(); }
        public boolean isAFK() { return isAFK; }
    }

    /**
     * Session Manager: Realistic breaks with staggering, GUI close, brb
     */
    public static class SessionManager {
        private AntiCheatProfile profile = AntiCheatProfile.VANILLA;
        private long sessionStart = 0;
        private long totalPlayTime = 0;
        private long lastBreak = 0;
        private long lastActivity = 0;
        private int breaksTaken = 0;
        private boolean inBreak = false;
        private long breakEnd = 0;

        public void setProfile(AntiCheatProfile profile) { this.profile = profile; }

        public void startSession() {
            sessionStart = System.currentTimeMillis();
            totalPlayTime = 0;
            lastBreak = System.currentTimeMillis();
            breaksTaken = 0;
            inBreak = false;
        }

        public void endSession() { totalPlayTime += System.currentTimeMillis() - sessionStart; }

        public void tick() {
            if (!profile.enableSessionManagement) return;
            long now = System.currentTimeMillis();
            if (inBreak) {
                if (now >= breakEnd) {
                    inBreak = false;
                    lastBreak = now;
                    VoidClientMod.LOGGER.info("Break ended, resuming play (staggered)");
                    // Stagger resume 500ms apart, not all at once
                    var modules = ModuleManager.getInstance().getModules().stream().filter(m -> m.isEnabled() && m.isPaused()).toList();
                    for (int i=0;i<modules.size();i++) {
                        int delay = i * 500;
                        var mod = modules.get(i);
                        new Thread(() -> {
                            try { Thread.sleep(delay); } catch (Exception ignored) {}
                            mod.resume();
                        }).start();
                    }
                    // Close any GUI
                    var mc = net.minecraft.client.MinecraftClient.getInstance();
                    if (mc.currentScreen != null) mc.setScreen(null);
                }
                return;
            }
            long sessionDuration = now - sessionStart;
            long timeSinceBreak = now - lastBreak;
            if (sessionDuration > profile.maxSessionDuration) { takeBreak(profile.breakDuration); return; }
            if (timeSinceBreak > profile.breakInterval) { takeBreak(profile.breakDuration); }
        }

        private void takeBreak(long duration) {
            inBreak = true;
            breakEnd = System.currentTimeMillis() + duration;
            breaksTaken++;
            VoidClientMod.LOGGER.info("Taking break #" + breaksTaken + " for " + (duration / 1000) + " seconds");
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            // Realistic break: stop moving, close GUIs, optionally brb
            if (mc.player != null) {
                mc.player.input.movementForward = 0;
                mc.player.input.movementSideways = 0;
                com.voidclient.core.PlayerController.getInstance().stop();
            }
            if (mc.currentScreen != null) mc.setScreen(null);
            // Optionally send brb if ChatIntegrator enabled
            try {
                var chat = AntiDetectionSystem.getInstance().getChatIntegrator();
                // Only send if enabled, random 50%
                if (Math.random() < 0.5) {
                    // Don't actually send brb here to avoid spam — just log
                    VoidClientMod.LOGGER.info("Break: would send brb if chat enabled");
                }
            } catch (Exception ignored) {}
            ModuleManager.getInstance().pauseAll();
        }

        public void recordActivity() {
            lastActivity = System.currentTimeMillis();
        }

        public long getSessionDuration() {
            return System.currentTimeMillis() - sessionStart;
        }

        public long getTotalPlayTime() {
            return totalPlayTime + (System.currentTimeMillis() - sessionStart);
        }

        public int getBreaksTaken() { return breaksTaken; }
    }

    /**
     * Packet Rate Limiter: Queue outgoing packets, max 20/tick, spread bulk ops
     */
    public static class PacketRateLimiter {
        private final java.util.Queue<Runnable> packetQueue = new java.util.ArrayDeque<>();
        private int lastTickCount = 0;

        public void queue(Runnable packetSend) { packetQueue.offer(packetSend); }

        public void tick() {
            int maxPerTick = 20;
            int sent = 0;
            while (!packetQueue.isEmpty() && sent < maxPerTick) {
                Runnable r = packetQueue.poll();
                try { r.run(); } catch (Exception e) { VoidClientMod.LOGGER.warn("Packet send failed: " + e.getMessage()); }
                sent++;
            }
            if (!packetQueue.isEmpty()) {
                VoidClientMod.LOGGER.warn("Packet throttled: " + packetQueue.size() + " queued, spread across ticks");
            }
            lastTickCount = sent;
        }

        public int getQueueSize() { return packetQueue.size(); }
        public int getLastTickCount() { return lastTickCount; }
    }

    private final PacketRateLimiter packetRateLimiter = new PacketRateLimiter();
    public PacketRateLimiter getPacketRateLimiter() { return packetRateLimiter; }

    /**
     * Statistical Mimicry: Match human-like performance statistics
     */
    public static class StatisticalMimicry {
        private AntiCheatProfile profile = AntiCheatProfile.VANILLA;
        private final Random random = new Random();
        
        // Target human-like rates (per minute)
        private double targetBlocksPerMinute = 30;
        private double targetItemsPerMinute = 20;
        private double targetClicksPerMinute = 60;
        private double targetMovementChangesPerMinute = 40;

        public void setProfile(AntiCheatProfile profile) {
            this.profile = profile;
        }

        public void tick() {
            if (!profile.enableStatisticalMimicry) return;

            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var player = mc.player;
            if (player == null) return;

            // Adjust module speeds to match target rates
            // This would integrate with modules to throttle their output
        }

        /** Get target rate for a metric */
        public double getTargetRate(String metric) {
            return switch (metric) {
                case "blocks_per_minute" -> targetBlocksPerMinute * (0.8 + random.nextDouble() * 0.4);
                case "items_per_minute" -> targetItemsPerMinute * (0.8 + random.nextDouble() * 0.4);
                case "clicks_per_minute" -> targetClicksPerMinute * (0.8 + random.nextDouble() * 0.4);
                default -> 0;
            };
        }

        /** Set target rates based on player skill level */
        public void setSkillLevel(SkillLevel level) {
            switch (level) {
                case NOVICE -> {
                    targetBlocksPerMinute = 15;
                    targetItemsPerMinute = 10;
                    targetClicksPerMinute = 30;
                }
                case AVERAGE -> {
                    targetBlocksPerMinute = 30;
                    targetItemsPerMinute = 20;
                    targetClicksPerMinute = 60;
                }
                case EXPERT -> {
                    targetBlocksPerMinute = 50;
                    targetItemsPerMinute = 35;
                    targetClicksPerMinute = 90;
                }
            }
        }

        public enum SkillLevel { NOVICE, AVERAGE, EXPERT }
    }

    /**
     * Chat Integrator: Auto-send messages to appear social
     */
    public static class ChatIntegrator {
        private AntiCheatProfile profile = AntiCheatProfile.VANILLA;
        private final Random random = new Random();
        private long lastChat = 0;
        private final List<String> chatMessages = Arrays.asList(
            "nice", "gg", "wp", "ty", "np", "lol", "nice one", "good game",
            "anyone want to trade?", "selling items", "buying diamonds",
            "this server is great", "love this server", "anyone online?"
        );
        private final List<String> afkMessages = Arrays.asList("afk", "brb", "back", "afk a sec", "one moment");

        public void setProfile(AntiCheatProfile profile) {
            this.profile = profile;
        }

        public void tick() {
            if (!profile.enableChatIntegration) return;

            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var player = mc.player;
            if (player == null) return;

            long now = System.currentTimeMillis();
            if (now - lastChat < profile.chatInterval) return;

            // Check if we should respond to chat
            if (profile.respondToChat && random.nextDouble() < profile.responseChance) {
                sendRandomMessage();
                lastChat = now;
            }

            // Periodic random chat
            if (random.nextDouble() < profile.randomChatChance) {
                sendRandomMessage();
                lastChat = now;
            }
        }

        private void sendRandomMessage() {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            String msg = chatMessages.get(new Random().nextInt(chatMessages.size()));
            if (mc.player != null) {
                mc.player.networkHandler.sendChatMessage(msg);
            }
        }

        public void onChatReceived(String message, String sender) {
            // Could implement auto-response logic here
        }
    }
}