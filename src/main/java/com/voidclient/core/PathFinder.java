package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.safety.SafetySystem;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public class PathFinder {
    
    private static PathFinder instance;
    
    private MinecraftClient client;
    private SafetySystem safetySystem; // Lazy init to avoid NPE
    
    private List<BlockPos> currentPath;
    private int currentPathIndex;
    private boolean pathing;
    
    private static final int MAX_PATH_LENGTH = 1000;
    private static final int MAX_ITERATIONS = 10000;

    // LRU cache for computed paths (start-goal -> path)
    private final Map<String, List<BlockPos>> pathCache = Collections.synchronizedMap(new LinkedHashMap<String, List<BlockPos>>(50, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<BlockPos>> e) { return size() > 50; }
    });
    
    private PathFinder() {
        client = MinecraftClient.getInstance();
        // DON'T call getInstance() here - mod may not be initialized yet
    }
    
    public static PathFinder getInstance() {
        if (instance == null) {
            instance = new PathFinder();
        }
        return instance;
    }
    
    // Lazy init safety system
    private SafetySystem getSafetySystem() {
        if (safetySystem == null) {
            safetySystem = VoidClientMod.getInstance().getSafetySystem();
        }
        return safetySystem;
    }
    
    public List<BlockPos> findPath(BlockPos start, BlockPos goal) {
        World world = client.world;
        if (world == null) return null;
        String key = start.asLong() + "->" + goal.asLong();
        List<BlockPos> cached = pathCache.get(key);
        if (cached != null) {
            VoidClientMod.LOGGER.debug("Path cache hit for " + key);
            return new ArrayList<>(cached);
        }
        
        PriorityQueue<Node> openSet = new PriorityQueue<>(Comparator.comparingInt(n -> n.fScore));
        Set<BlockPos> closedSet = new HashSet<>();
        Map<BlockPos, Node> nodeMap = new HashMap<>();
        
        Node startNode = new Node(start, 0, heuristic(start, goal));
        openSet.add(startNode);
        nodeMap.put(start, startNode);
        
        int iterations = 0;
        
        while (!openSet.isEmpty() && iterations < MAX_ITERATIONS) {
            iterations++;
            
            Node current = openSet.poll();
            
            if (current.pos.equals(goal)) {
                List<BlockPos> path = reconstructPath(current);
                pathCache.put(key, new ArrayList<>(path));
                // Also invalidate cache when blocks placed/broken — handled via WorldScanner.invalidateChunk
                return path;
            }
            
            closedSet.add(current.pos);
            
            for (BlockPos neighbor : getNeighbors(current.pos)) {
                if (closedSet.contains(neighbor)) continue;
                if (!isSafe(neighbor)) continue;
                
                // Entity avoidance: route around other players/mobs
                if (entityOccupies(neighbor) && !neighbor.equals(goal)) continue;
                
                int tentativeG = current.gScore + getCost(current.pos, neighbor);
                
                Node neighborNode = nodeMap.get(neighbor);
                if (neighborNode == null) {
                    neighborNode = new Node(neighbor, tentativeG, heuristic(neighbor, goal));
                    neighborNode.parent = current;
                    nodeMap.put(neighbor, neighborNode);
                    openSet.add(neighborNode);
                } else if (tentativeG < neighborNode.gScore) {
                    neighborNode.gScore = tentativeG;
                    neighborNode.fScore = tentativeG + neighborNode.hScore;
                    neighborNode.parent = current;
                    openSet.remove(neighborNode);
                    openSet.add(neighborNode);
                }
            }
        }
        
        VoidClientMod.LOGGER.warn("No path found after {} iterations", iterations);
        return null;
    }
    
    public void startPathing(List<BlockPos> path) {
        currentPath = path;
        currentPathIndex = 0;
        pathing = true;
        VoidClientMod.LOGGER.info("Started pathing with {} steps", path.size());
    }
    
    public void tick() {
        if (!pathing || currentPath == null || currentPath.isEmpty()) return;
        
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        
        PlayerController controller = PlayerController.getInstance();
        
        // Get current target
        BlockPos target = currentPath.get(currentPathIndex);
        Vec3d targetPos = Vec3d.ofCenter(target);
        
        // Move to target
        controller.moveTo(targetPos);
        
        // Jump when the next waypoint is above us (staircase climbing)
        if (target.getY() > player.getBlockPos().getY()) {
            boolean onGround = player.isOnGround();
            boolean inWater = player.isTouchingWater();
            if (onGround || (inWater && target.getY() > player.getBlockPos().getY())) {
                controller.setJumping(true);
            }
        } else {
            controller.setJumping(false);
        }
        
        // Check if reached
        Vec3d playerPos = player.getPos();
        if (playerPos.distanceTo(targetPos) < 1.0) {
            currentPathIndex++;
            
            if (currentPathIndex >= currentPath.size()) {
                stopPathing();
                VoidClientMod.LOGGER.info("Reached destination!");
            }
        }
        
        // Safety check
        SafetySystem safety = getSafetySystem();
        if (safety != null && safety.getCurrentHazardLevel() == SafetySystem.HazardLevel.CRITICAL) {
            stopPathing();
            VoidClientMod.LOGGER.warn("Stopped pathing due to critical hazard!");
        }
    }
    
    public void stopPathing() {
        pathing = false;
        currentPath = null;
        currentPathIndex = 0;
        PlayerController.getInstance().stop();
    }
    
    private boolean isSafeBlock(BlockPos pos) {
        World world = client.world;
        if (world == null) return false;
        BlockState state = world.getBlockState(pos);
        
        // Avoid lava
        if (state.isOf(Blocks.LAVA)) return false;
        
        // Avoid fire
        if (state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE)) return false;
        
        // Avoid cactus
        if (state.isOf(Blocks.CACTUS)) return false;
        
        // Avoid sweet berry bush
        if (state.isOf(Blocks.SWEET_BERRY_BUSH)) return false;
        
        // Avoid wither rose
        if (state.isOf(Blocks.WITHER_ROSE)) return false;
        
        return true;
    }
    
    private boolean hasFallDamageRisk(BlockPos pos) {
        World world = client.world;
        if (world == null) return true;
        
        // Check if there's a long fall below
        for (int y = 1; y <= 4; y++) {
            BlockPos below = pos.down(y);
            if (!world.getBlockState(below).isSolidBlock(world, below)) {
                // Check for water below
                for (int wy = y + 1; wy <= y + 10; wy++) {
                    BlockPos waterCheck = pos.down(wy);
                    if (world.getBlockState(waterCheck).isOf(Blocks.WATER)) {
                        return false; // Water breaks fall
                    }
                }
                return true; // Long fall, no water
            }
        }
        return false;
    }
    
    private List<BlockPos> getNeighbors(BlockPos pos) {
        List<BlockPos> neighbors = new ArrayList<>();
        
        // 6 cardinal directions
        neighbors.add(pos.up());
        neighbors.add(pos.down());
        neighbors.add(pos.north());
        neighbors.add(pos.south());
        neighbors.add(pos.east());
        neighbors.add(pos.west());
        
        // 4 diagonal on same level
        neighbors.add(pos.north().east());
        neighbors.add(pos.north().west());
        neighbors.add(pos.south().east());
        neighbors.add(pos.south().west());
        
        // Jump+forward (up then forward - for 1-block gaps and 1-block walls)
        neighbors.add(pos.up().north());
        neighbors.add(pos.up().south());
        neighbors.add(pos.up().east());
        neighbors.add(pos.up().west());
        
        // Up+diagonal (for corner jumps)
        neighbors.add(pos.up().north().east());
        neighbors.add(pos.up().north().west());
        neighbors.add(pos.up().south().east());
        neighbors.add(pos.up().south().west());
        
        return neighbors;
    }
    
    private boolean isSafe(BlockPos pos) {
        World world = client.world;
        if (world == null) return false;
        
        BlockState state = world.getBlockState(pos);
        
        // Dangerous blocks
        if (state.isOf(Blocks.LAVA)) return false;
        if (state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE)) return false;
        if (state.isOf(Blocks.CACTUS)) return false;
        if (state.isOf(Blocks.SWEET_BERRY_BUSH)) return false;
        
        // Must be passable
        if (state.isSolidBlock(world, pos)) return false;
        
        // Water navigation: swimmable water is safe (Phase 1.1 - swimming)
        if (state.isOf(Blocks.WATER)) {
            // Only allow if there's a floor or more water nearby (not floating into nothing)
            return world.getBlockState(pos.down()).isSolidBlock(world, pos.down())
                || world.getBlockState(pos.down()).isOf(Blocks.WATER)
                || hasWaterNeighbor(pos);
        }
        
        // Check if there's a solid block directly below (for standing)
        BlockPos below = pos.down();
        BlockState belowState = world.getBlockState(below);
        
        if (belowState.isSolidBlock(world, below)) {
            return true; // Solid ground - safe
        }
        
        // Check if there's water/cobweb below to break fall
        for (int y = 1; y <= 4; y++) {
            BlockPos checkBelow = pos.down(y);
            BlockState checkState = world.getBlockState(checkBelow);
            if (checkState.isOf(Blocks.WATER) || checkState.isOf(Blocks.COBWEB)) {
                return true; // Safe fall
            }
        }
        
        // Void detector & fall calculator (Phase 1.5): never path over the
        // void or into drops that would kill us
        if (com.voidclient.safety.FallCalculator.leadsToVoid(pos)) {
            return false;
        }
        
        return false;
    }
    
    /** True if any horizontal neighbor of pos is water (part of a swim-able body) */
    private boolean hasWaterNeighbor(BlockPos pos) {
        World world = client.world;
        if (world == null) return false;
        return world.getBlockState(pos.north()).isOf(Blocks.WATER)
            || world.getBlockState(pos.south()).isOf(Blocks.WATER)
            || world.getBlockState(pos.east()).isOf(Blocks.WATER)
            || world.getBlockState(pos.west()).isOf(Blocks.WATER);
    }
    
    /**
     * Entity avoidance (Phase 1.1): returns true if another living entity
     * occupies this position (excluding our own player).
     */
    private boolean entityOccupies(BlockPos pos) {
        if (client.world == null || client.player == null) return false;
        
        Box box = new Box(
            pos.getX(), pos.getY(), pos.getZ(),
            pos.getX() + 1, pos.getY() + 2, pos.getZ() + 1
        );
        
        return !client.world.getOtherEntities(client.player, box,
            e -> e.isAlive() && (e instanceof net.minecraft.entity.LivingEntity)).isEmpty();
    }
    
    private int getCost(BlockPos from, BlockPos to) {
        World world = client.world;
        if (world == null) return 1;
        
        int cost = 1;
        
        // Diagonal movement costs more
        if (from.getX() != to.getX() && from.getZ() != to.getZ()) {
            cost = 14;
        }
        
        // Jumping costs more
        if (to.getY() > from.getY()) {
            cost += (to.getY() - from.getY()) * 5;
        }
        
        // Falling
        if (to.getY() < from.getY()) {
            BlockPos below = to.down();
            BlockState belowState = world.getBlockState(below);
            if (!belowState.isSolidBlock(world, below)) {
                cost += 100;
            }
        }
        
        // Terrain cost at destination block and ground block
        BlockState destState = world.getBlockState(to);
        cost += getTerrainCost(destState);
        
        BlockPos groundPos = to.down();
        BlockState groundState = world.getBlockState(groundPos);
        cost += getGroundCost(groundState);
        
        return cost;
    }
    
    /**
     * Cost of moving through a block (Phase 1.1: real block cost calculation).
     * Lava is effectively forbidden (10000), water slows (10), etc.
     */
    public static int getTerrainCost(BlockState state) {
        if (state.isOf(Blocks.LAVA)) return 10000;
        if (state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE)) return 5000;
        if (state.isOf(Blocks.CACTUS)) return 3000;
        if (state.isOf(Blocks.SWEET_BERRY_BUSH)) return 2000;
        if (state.isOf(Blocks.WATER)) return 10;
        if (state.isOf(Blocks.POWDER_SNOW)) return 200;
        if (state.isOf(Blocks.COBWEB)) return 500;
        if (state.isOf(Blocks.MAGMA_BLOCK)) return 100;
        return 0;
    }
    
    /**
     * Extra cost for the block being walked on.
     */
    private int getGroundCost(BlockState state) {
        if (state.isOf(Blocks.MAGMA_BLOCK)) return 150;
        if (state.isOf(Blocks.SOUL_SAND)) return 50;
        if (state.isOf(Blocks.HONEY_BLOCK)) return 50;
        if (state.isOf(Blocks.ICE) || state.isOf(Blocks.PACKED_ICE) || state.isOf(Blocks.BLUE_ICE)) return 20;
        if (state.isOf(Blocks.SAND) || state.isOf(Blocks.GRAVEL)) return 5; // collapsible-ish
        return 0;
    }
    
    /**
     * Check whether the path from 'from' to 'to' crosses over the void.
     * Used by the void detector safety feature.
     */
    public boolean crossesVoid(BlockPos to) {
        World world = client.world;
        if (world == null) return false;
        
        // Scan down up to 32 blocks; if no solid block found, this leads over void
        for (int y = 1; y <= 32; y++) {
            BlockPos below = to.down(y);
            if (world.getBlockState(below).isSolidBlock(world, below)) {
                return false;
            }
            if (below.getY() < world.getBottomY()) {
                return true;
            }
        }
        return true;
    }
    
    private int heuristic(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + 
               Math.abs(a.getY() - b.getY()) + 
               Math.abs(a.getZ() - b.getZ());
    }
    
    private List<BlockPos> reconstructPath(Node endNode) {
        List<BlockPos> path = new ArrayList<>();
        Node current = endNode;
        while (current != null) {
            path.add(0, current.pos);
            current = current.parent;
        }
        return path;
    }
    
    private static class Node {
        BlockPos pos;
        int gScore;
        int hScore;
        int fScore;
        Node parent;
        
        Node(BlockPos pos, int gScore, int hScore) {
            this.pos = pos;
            this.gScore = gScore;
            this.hScore = hScore;
            this.fScore = gScore + hScore;
        }
    }
    
    public void invalidateCache(BlockPos pos) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        pathCache.entrySet().removeIf(e -> {
            String k = e.getKey();
            // Key is "startLong->goalLong" — parse start
            try {
                long startLong = Long.parseLong(k.split("->")[0]);
                BlockPos start = BlockPos.fromLong(startLong);
                return (start.getX()>>4)==cx && (start.getZ()>>4)==cz;
            } catch (Exception ex) { return false; }
        });
    }

    public boolean isPathing() { return pathing; }
    public List<BlockPos> getCurrentPath() { return currentPath; }
    public int getCurrentPathIndex() { return currentPathIndex; }
}
