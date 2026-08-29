package com.voidclient.ai;

import com.voidclient.VoidClientMod;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Phase 4C: Swarm Communications
 * Simulated chat with 512-tick delay between virtual bots.
 * Models realistic communication latency for multi-agent coordination.
 */
public class SwarmComms {

    private static SwarmComms instance;

    private final Queue<Message> messageQueue = new ConcurrentLinkedQueue<>();
    private final Map<Integer, Queue<Message>> inboxes = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastSent = new ConcurrentHashMap<>();
    private final AtomicLong messageIdCounter = new AtomicLong(0);

    private int commsDelayTicks = 512; // ~25.6 seconds at 20 TPS
    private volatile boolean initialized = false;

    // Message types
    public enum MessageType {
        DISCOVERY,      // "Found diamond at X,Y,Z"
        REQUEST_HELP,   // "Need help with wither"
        SHARE_GOAL,     // "I'm going for netherite"
        WARNING,        // "Warden at X,Y,Z"
        STATUS,         // "Completed diamond_gear in 5m"
        COORDINATION,   // "You mine, I'll build"
        HEARTBEAT       // "Bot #3 alive"
    }

    private SwarmComms() {}

    public static SwarmComms getInstance() {
        if (instance == null) {
            instance = new SwarmComms();
        }
        return instance;
    }

    public void initialize(int delayTicks) {
        this.commsDelayTicks = Math.max(1, delayTicks);
        initialized = true;
        VoidClientMod.LOGGER.info("[SwarmComms] Initialized with delay=" + commsDelayTicks + " ticks (" + (commsDelayTicks / 20.0) + "s)");
    }

    /** Send a message from one bot to another (or broadcast) */
    public void send(int fromBotId, int toBotId, MessageType type, String content, Map<String, Object> metadata) {
        if (!initialized) return;

        long now = System.currentTimeMillis();
        long scheduledDelivery = now + (commsDelayTicks * 50L); // 50ms per tick

        Message msg = new Message(
            messageIdCounter.incrementAndGet(),
            fromBotId,
            toBotId,
            type,
            content,
            metadata != null ? new HashMap<>(metadata) : new HashMap<>(),
            now,
            scheduledDelivery
        );

        messageQueue.offer(msg);
        lastSent.put(fromBotId, now);
        
        VoidClientMod.LOGGER.debug("[SwarmComms] Queued " + type + " from #" + fromBotId + " to " + (toBotId == -1 ? "ALL" : "#" + toBotId) + ": " + content);
    }

    /** Broadcast to all bots except sender */
    public void broadcast(int fromBotId, MessageType type, String content, Map<String, Object> metadata) {
        send(fromBotId, -1, type, content, metadata);
    }

    /** Process message queue — deliver messages whose delay has elapsed */
    public void processQueue() {
        if (!initialized) return;
        
        long now = System.currentTimeMillis();
        List<Message> toDeliver = new ArrayList<>();
        
        // Find messages ready for delivery
        for (Iterator<Message> it = messageQueue.iterator(); it.hasNext(); ) {
            Message msg = it.next();
            if (now >= msg.scheduledDelivery) {
                toDeliver.add(msg);
                it.remove();
            }
        }

        // Deliver to inboxes
        for (Message msg : toDeliver) {
            msg.markDelivered();
            if (msg.toBotId == -1) {
                // Broadcast: deliver to all bots except sender
                for (int botId : inboxes.keySet()) {
                    if (botId != msg.fromBotId) {
                        inboxes.computeIfAbsent(botId, k -> new ConcurrentLinkedQueue<>()).offer(msg);
                    }
                }
            } else {
                // Direct message
                inboxes.computeIfAbsent(msg.toBotId, k -> new ConcurrentLinkedQueue<>()).offer(msg);
            }
        }
    }

    /** Get messages for a bot (non-blocking, returns all available) */
    public List<Message> receive(int botId) {
        Queue<Message> inbox = inboxes.get(botId);
        if (inbox == null) return Collections.emptyList();
        
        List<Message> messages = new ArrayList<>();
        Message msg;
        while ((msg = inbox.poll()) != null) {
            messages.add(msg);
        }
        return messages;
    }

    /** Get unread count for a bot */
    public int getUnreadCount(int botId) {
        Queue<Message> inbox = inboxes.get(botId);
        return inbox != null ? inbox.size() : 0;
    }

    /** Simulate bot-to-bot communication tick (called from SwarmCoordinator) */
    public void tick() {
        processQueue();
    }

    /** Register a bot's inbox */
    public void registerBot(int botId) {
        inboxes.putIfAbsent(botId, new ConcurrentLinkedQueue<>());
    }

    /** Unregister a bot's inbox */
    public void unregisterBot(int botId) {
        inboxes.remove(botId);
    }

    /** Get communication statistics */
    public String getStats() {
        int queued = messageQueue.size();
        int totalInbox = inboxes.values().stream().mapToInt(Queue::size).sum();
        return String.format("SwarmComms{delay=%dticks(%.1fs), queued=%d, inboxes=%d, totalMessages=%d}",
            commsDelayTicks, commsDelayTicks / 20.0, queued, inboxes.size(), totalInbox);
    }

    public int getCommsDelayTicks() { return commsDelayTicks; }
    public boolean isInitialized() { return initialized; }
    
    public void resetForTest() {
        messageQueue.clear();
        inboxes.clear();
        lastSent.clear();
        messageIdCounter.set(0);
        initialized = false;
    }

    /** Message class */
    public static class Message {
        public final long id;
        public final int fromBotId;
        public final int toBotId; // -1 = broadcast
        public final MessageType type;
        public final String content;
        public final Map<String, Object> metadata;
        public final long sentAt;
        public final long scheduledDelivery;
        public long deliveredAt;

        public Message(long id, int fromBotId, int toBotId, MessageType type,
                       String content, Map<String, Object> metadata, long sentAt, long scheduledDelivery) {
            this.id = id;
            this.fromBotId = fromBotId;
            this.toBotId = toBotId;
            this.type = type;
            this.content = content;
            this.metadata = metadata;
            this.sentAt = sentAt;
            this.scheduledDelivery = scheduledDelivery;
        }

        public long getActualDelay() {
            return deliveredAt > 0 ? deliveredAt - sentAt : System.currentTimeMillis() - sentAt;
        }

        public boolean isBroadcast() { return toBotId == -1; }
        public boolean isDelivered() { return deliveredAt > 0; }

        public void markDelivered() { this.deliveredAt = System.currentTimeMillis(); }

        @Override
        public String toString() {
            return String.format("Msg#%d[%s] #%d->%s: %s (delay: %dms)",
                id, type, fromBotId, toBotId == -1 ? "ALL" : "#" + toBotId, content, getActualDelay());
        }
    }

    /** Convenience: create discovery message */
    public static Map<String, Object> createDiscoveryMetadata(String resourceType, double x, double y, double z, int count) {
        return Map.of(
            "resourceType", resourceType,
            "x", x, "y", y, "z", z,
            "count", count
        );
    }

    /** Convenience: create hazard warning metadata */
    public static Map<String, Object> createHazardMetadata(String hazardType, double x, double y, double z, double severity) {
        return Map.of(
            "hazardType", hazardType,
            "x", x, "y", y, "z", z,
            "severity", severity
        );
    }

    /** Convenience: create goal sharing metadata */
    public static Map<String, Object> createGoalMetadata(String goal, String planId, int progress) {
        return Map.of(
            "goal", goal,
            "planId", planId,
            "progress", progress
        );
    }
}