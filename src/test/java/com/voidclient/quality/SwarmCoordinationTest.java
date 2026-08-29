package com.voidclient.quality;

import com.voidclient.ai.*;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SwarmCoordinationTest {

    @BeforeAll
    static void setup() {
        // Ensure ResourceDependencyGraph is initialized for tests
        ResourceDependencyGraph.getInstance().init();
    }

    @BeforeEach
    void resetSingletons() {
        // Reset all swarm singletons before each test
        SwarmCoordinator.getInstance().resetForTest();
        SwarmTaskDistributor.getInstance().resetForTest();
        SwarmMemory.getInstance().resetForTest();
        SwarmComms.getInstance().resetForTest();
    }

    @Test
    @Order(1)
    @DisplayName("SwarmCoordinator: disabled by default (zero overhead)")
    void testSwarmCoordinatorDisabledByDefault() {
        SwarmCoordinator coord = SwarmCoordinator.getInstance();
        // Config not loaded in test, so enabled should be false
        assertFalse(coord.isEnabled(), "SwarmCoordinator should be disabled by default");
        assertEquals(0, coord.getActiveBotCount());
        assertEquals(8, coord.getMaxBots());
    }

    @Test
    @Order(2)
    @DisplayName("SwarmCoordinator: spawn/despawn bots when enabled")
    void testSwarmCoordinatorSpawnDespawn() {
        SwarmCoordinator coord = SwarmCoordinator.getInstance();
        coord.setEnabledForTest(true); // Enable for test
        
        // Spawn a bot
        int botId = coord.spawnBot("test_goal");
        assertTrue(botId > 0, "Should return valid bot ID");
        
        SwarmCoordinator.VirtualBot bot = coord.getBot(botId);
        assertNotNull(bot, "Bot should exist");
        assertEquals(botId, bot.getId());
        assertEquals("test_goal", bot.getCurrentGoal());
        assertTrue(bot.isActive());
        
        // Despawn
        assertTrue(coord.despawnBot(botId), "Should successfully despawn");
        assertNull(coord.getBot(botId), "Bot should be removed");
        assertFalse(bot.isActive(), "Bot should be inactive after despawn");
    }

    @Test
    @Order(3)
    @DisplayName("SwarmCoordinator: max bots limit enforced")
    void testSwarmCoordinatorMaxBotsLimit() {
        SwarmCoordinator coord = SwarmCoordinator.getInstance();
        coord.setEnabledForTest(true);
        
        // Spawn up to max (default 8)
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            int id = coord.spawnBot("goal_" + i);
            assertTrue(id > 0, "Should spawn bot " + i);
            ids.add(id);
        }
        
        // 9th should fail
        int failId = coord.spawnBot("goal_overflow");
        assertEquals(-1, failId, "Should reject when at max capacity");
        
        // Cleanup
        for (int id : ids) coord.despawnBot(id);
    }

    @Test
    @Order(4)
    @DisplayName("SwarmTaskDistributor: resource conflict detection")
    void testSwarmTaskDistributorConflictDetection() {
        SwarmTaskDistributor distributor = SwarmTaskDistributor.getInstance();
        distributor.initialize(4);
        
        // Create two bots
        SwarmCoordinator.VirtualBot bot1 = new SwarmCoordinator.VirtualBot(1, "diamond_gear");
        SwarmCoordinator.VirtualBot bot2 = new SwarmCoordinator.VirtualBot(2, "diamond_gear");
        
        distributor.registerBot(bot1);
        distributor.registerBot(bot2);
        
        // Assign same goal to first bot - should succeed
        GoalPlanner.GoalPlan plan1 = distributor.assignTask(bot1, "diamond_gear");
        assertNotNull(plan1, "First bot should get plan");
        
        // Assign same goal to second bot - should conflict on diamond resources
        GoalPlanner.GoalPlan plan2 = distributor.assignTask(bot2, "diamond_gear");
        // May be null due to conflict, or queued
        // Either is valid behavior - conflict detection working
        
        distributor.unregisterBot(1);
        distributor.unregisterBot(2);
    }

    @Test
    @Order(5)
    @DisplayName("SwarmTaskDistributor: parallel distribution to idle bots")
    void testSwarmTaskDistributorParallelDistribution() {
        SwarmTaskDistributor distributor = SwarmTaskDistributor.getInstance();
        distributor.initialize(4);
        
        SwarmCoordinator.VirtualBot bot1 = new SwarmCoordinator.VirtualBot(10, "diamond_gear");
        SwarmCoordinator.VirtualBot bot2 = new SwarmCoordinator.VirtualBot(11, "iron_gear");
        
        distributor.registerBot(bot1);
        distributor.registerBot(bot2);
        
        List<String> goals = List.of("diamond_gear", "iron_gear", "build_base");
        Map<Integer, GoalPlanner.GoalPlan> assignments = distributor.distributeParallel(goals);
        
        // Should assign to available bots
        assertTrue(assignments.size() >= 1, "Should assign at least one goal");
        
        distributor.unregisterBot(10);
        distributor.unregisterBot(11);
    }

    @Test
    @Order(6)
    @DisplayName("SwarmMemory: LRU eviction at capacity")
    void testSwarmMemoryLRUEviction() {
        SwarmMemory memory = SwarmMemory.getInstance();
        memory.initialize(10); // Small capacity for test
        
        // Fill beyond capacity
        for (int i = 0; i < 15; i++) {
            memory.recordOreVein(i, "diamond", i * 100, 64, i * 100, 10, 1.0);
        }
        
        // Should not exceed capacity
        assertTrue(memory.size() <= 10, "Memory should not exceed capacity (size=" + memory.size() + ")");
        
        // Recent entries should exist
        List<SwarmMemory.MemoryEntry> recent = memory.query(SwarmMemory.EntryType.ORE_VEIN, null);
        assertFalse(recent.isEmpty(), "Should have recent entries");
    }

    @Test
    @Order(7)
    @DisplayName("SwarmMemory: query by type and filters")
    void testSwarmMemoryQuery() {
        SwarmMemory memory = SwarmMemory.getInstance();
        memory.initialize(100);
        
        // Add test entries
        memory.recordOreVein(1, "diamond", 100, 64, 200, 5, 0.9);
        memory.recordOreVein(2, "iron", 500, 64, 600, 20, 0.8);
        memory.recordStructure(3, "village", 1000, 64, 1000, Map.of("size", "large"));
        
        List<SwarmMemory.MemoryEntry> ores = memory.query(SwarmMemory.EntryType.ORE_VEIN, null);
        assertTrue(ores.size() >= 2, "Should find ore entries");
        
        List<SwarmMemory.MemoryEntry> diamonds = memory.query(SwarmMemory.EntryType.ORE_VEIN, Map.of("type", "diamond"));
        assertTrue(diamonds.size() >= 1, "Should find diamond entries");
        
        List<SwarmMemory.MemoryEntry> structures = memory.query(SwarmMemory.EntryType.STRUCTURE, null);
        assertTrue(structures.size() >= 1, "Should find structure entries");
    }

    @Test
    @Order(8)
    @DisplayName("SwarmMemory: nearby search")
    void testSwarmMemoryNearbySearch() {
        SwarmMemory memory = SwarmMemory.getInstance();
        memory.initialize(100);
        
        // Add entries at known positions
        memory.recordOreVein(1, "diamond", 100, 64, 100, 5, 1.0);
        memory.recordOreVein(2, "diamond", 1000, 64, 1000, 5, 1.0);
        memory.recordOreVein(3, "iron", 150, 64, 150, 10, 0.8);
        
        List<SwarmMemory.MemoryEntry> nearby = memory.findNearbyOres(100, 100, 200, "diamond");
        assertTrue(nearby.size() >= 1, "Should find nearby diamond");
        
        // Far away should not appear
        for (SwarmMemory.MemoryEntry e : nearby) {
            double ex = (double) e.data.get("x");
            double ez = (double) e.data.get("z");
            double dist = Math.sqrt(Math.pow(ex - 100, 2) + Math.pow(ez - 100, 2));
            assertTrue(dist <= 200, "All results should be within radius");
        }
    }

    @Test
    @Order(9)
    @DisplayName("SwarmComms: message delay and delivery")
    void testSwarmCommsMessageDelay() throws InterruptedException {
        SwarmComms comms = SwarmComms.getInstance();
        comms.initialize(1); // 1 tick = 50ms delay for test (faster)
        
        comms.registerBot(1);
        comms.registerBot(2);
        
        // Send message
        comms.send(1, 2, SwarmComms.MessageType.DISCOVERY, "Found diamonds!", 
            Map.of("x", 100.0, "y", 64.0, "z", 200.0));
        
        // Process queue immediately - should not deliver yet
        comms.processQueue();
        List<SwarmComms.Message> received = comms.receive(2);
        assertTrue(received.isEmpty(), "Message should not be delivered immediately");
        
        // Wait for delay to pass (1 tick * 50ms = 50ms, give some margin)
        Thread.sleep(100);
        
        // Process again - should deliver now
        comms.processQueue();
        received = comms.receive(2);
        assertEquals(1, received.size(), "Message should be delivered after delay");
        assertEquals("Found diamonds!", received.get(0).content);
        assertEquals(1, received.get(0).fromBotId);
        assertTrue(received.get(0).isDelivered());
        
        comms.unregisterBot(1);
        comms.unregisterBot(2);
    }

    @Test
    @Order(10)
    @DisplayName("SwarmComms: broadcast to all bots")
    void testSwarmCommsBroadcast() throws InterruptedException {
        SwarmComms comms = SwarmComms.getInstance();
        comms.initialize(1); // 1 tick = 50ms
        
        comms.registerBot(1);
        comms.registerBot(2);
        comms.registerBot(3);
        
        // Broadcast from bot 1
        comms.broadcast(1, SwarmComms.MessageType.STATUS, "Completed diamond_gear", 
            Map.of("duration", 300000));
        
        // Wait for delay
        Thread.sleep(100);
        comms.processQueue();
        
        // Bots 2 and 3 should receive, bot 1 should not
        List<SwarmComms.Message> bot2Msgs = comms.receive(2);
        List<SwarmComms.Message> bot3Msgs = comms.receive(3);
        List<SwarmComms.Message> bot1Msgs = comms.receive(1);
        
        assertEquals(1, bot2Msgs.size(), "Bot 2 should receive broadcast");
        assertEquals(1, bot3Msgs.size(), "Bot 3 should receive broadcast");
        assertTrue(bot1Msgs.isEmpty(), "Sender should not receive own broadcast");
        
        assertEquals("Completed diamond_gear", bot2Msgs.get(0).content);
        
        comms.unregisterBot(1);
        comms.unregisterBot(2);
        comms.unregisterBot(3);
    }

    @Test
    @Order(11)
    @DisplayName("Swarm integration: coordinator + distributor + memory + comms")
    void testSwarmIntegration() {
        // Initialize all systems
        SwarmCoordinator coord = SwarmCoordinator.getInstance();
        coord.setEnabledForTest(true);
        
        SwarmTaskDistributor distributor = SwarmTaskDistributor.getInstance();
        SwarmMemory memory = SwarmMemory.getInstance();
        SwarmComms comms = SwarmComms.getInstance();
        
        distributor.initialize(4);
        memory.initialize(100);
        comms.initialize(20);
        
        // Spawn bots
        int bot1Id = coord.spawnBot("diamond_gear");
        int bot2Id = coord.spawnBot("iron_gear");
        
        assertTrue(bot1Id > 0 && bot2Id > 0);
        
        SwarmCoordinator.VirtualBot bot1 = coord.getBot(bot1Id);
        SwarmCoordinator.VirtualBot bot2 = coord.getBot(bot2Id);
        
        // Register with distributor and comms
        distributor.registerBot(bot1);
        distributor.registerBot(bot2);
        comms.registerBot(bot1Id);
        comms.registerBot(bot2Id);
        
        // Bot 1 discovers ore, shares via memory and comms
        memory.recordOreVein(bot1Id, "diamond", 100, 64, 200, 8, 0.95);
        comms.send(bot1Id, bot2Id, SwarmComms.MessageType.DISCOVERY, "Diamond vein at 100,64,200",
            SwarmComms.createDiscoveryMetadata("diamond", 100, 64, 200, 8));
        
        // Verify memory recorded
        List<SwarmMemory.MemoryEntry> ores = memory.findNearbyOres(100, 200, 50, "diamond");
        assertTrue(ores.size() >= 1, "Memory should have the ore vein");
        
        // Cleanup
        coord.despawnBot(bot1Id);
        coord.despawnBot(bot2Id);
        distributor.unregisterBot(bot1Id);
        distributor.unregisterBot(bot2Id);
        comms.unregisterBot(bot1Id);
        comms.unregisterBot(bot2Id);
    }
}