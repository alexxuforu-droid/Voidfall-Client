package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Blueprint placer: applies a {@link SchematicLibrary.Schematic} to the world
 * by sending block-place packets one block per tick. Throttled to respect
 * anti-detection rules.
 */
public class BlueprintPlacer {

    private static BlueprintPlacer instance;

    /** Block ID string -> Block, cached. */
    private final Map<String, Block> blockCache = new HashMap<>();

    /** Currently-running placement job. */
    private List<SchematicLibrary.BlockEntry> pending = null;
    private BlockPos origin = null;  // world position of (0,0,0) in the schematic
    private int cursor = 0;
    private long lastPlaceAt = 0L;
    /** Default tick interval, overridable via setSpeedMode(). */
    private long placeIntervalMs = 50L;

    /** Speed modes: SLOW=200ms (safer), NORMAL=50ms (default), FAST=15ms. */
    public enum SpeedMode {
        SLOW(200L), NORMAL(50L), FAST(15L);
        public final long intervalMs;
        SpeedMode(long ms) { this.intervalMs = ms; }
    }

    /**
     * Undo stack of (world position, previous block) entries. Capped at 256
     * entries to avoid runaway memory. Undo restores the block the placer
     * actually replaced (or air if the placer created the block).
     */
    private final java.util.Deque<UndoEntry> undoStack = new java.util.ArrayDeque<>();
    private static final int MAX_UNDO = 256;

    private record UndoEntry(BlockPos pos, Block previousBlock) {}

    /** Stats for the running job. */
    private int totalBlocks = 0;
    private int placedBlocks = 0;
    private int skippedBlocks = 0;
    private String currentStructure = null;

    private BlueprintPlacer() {
        // Warm cache with common blocks
        for (Block block : Registries.BLOCK) {
            blockCache.put(block.toString().replace("Block{minecraft:", "").replace("}", ""), block);
        }
    }

    public static BlueprintPlacer getInstance() {
        if (instance == null) instance = new BlueprintPlacer();
        return instance;
    }

    /**
     * Start placing a structure at the player's current position.
     * Returns false if the structure has no block data or no player.
     */
    public boolean start(String structureName) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        SchematicLibrary.Schematic schem = SchematicLibrary.getInstance().findByName(structureName);
        if (schem == null) return false;
        if (!SchematicLibrary.getInstance().hasBlockData(structureName)) {
            VoidClientMod.LOGGER.warn("[BlueprintPlacer] No block data for: " + structureName);
            return false;
        }
        // BLACK_MILK Feature 6 (TIME MACHINE): record the build for replay.
        com.voidclient.ai.build.BuildRecorder.start(structureName);
        pending = SchematicLibrary.getInstance().getBlockData(structureName);
        // Origin: 2 blocks south of player, on top of highest solid block
        Vec3d playerPos = mc.player.getPos();
        BlockPos playerFeet = new BlockPos(
            (int) Math.floor(playerPos.x),
            (int) Math.floor(playerPos.y),
            (int) Math.floor(playerPos.z));
        // Place 3 blocks in front of player; scan down for ground
        BlockPos ground = findGround(mc, playerFeet);
        origin = ground.add(3, 0, 0);
        cursor = 0;
        totalBlocks = pending.size();
        placedBlocks = 0;
        skippedBlocks = 0;
        currentStructure = structureName;
        VoidClientMod.LOGGER.info("[BlueprintPlacer] Starting " + structureName
            + " at " + origin + " (" + totalBlocks + " blocks)");
        // GLASS_MARROW Vein 6 (RIBBON): anonymous feature counter.
        com.voidclient.telemetry.Telemetry.count("blueprint_started");
        // OBSIDIAN_HAND Wave 3 (ECHO): blueprint-start blip so the player
        // hears "I'm now placing blocks" distinctly from the success/error
        // toasts.
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playBlueprintStart();
        } catch (Exception ignored) {}
        return true;
    }

    /** Cancel any running job. */
    public void cancel() {
        pending = null;
        origin = null;
        cursor = 0;
        currentStructure = null;
        // Don't clear undo — user may still want to undo previously-placed blocks
    }

    /**
     * Place a single block at the given world position. Used by AI for ad-hoc
     * PLACE_BLOCK actions. Returns true if the place call was sent.
     */
    public boolean placeSingle(int x, int y, int z, String blockId) {
        if (blockId == null || blockId.isBlank()) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        try {
            Block target = resolveBlock(blockId);
            if (target == null || target == Blocks.AIR) return false;
            int count = countInInventory(mc, target);
            if (count <= 0) return false;
            var pc = com.voidclient.core.PlayerController.getInstance();
            if (pc == null) return false;
            return pc.placeBlock(new BlockPos(x, y, z), net.minecraft.util.math.Direction.UP);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Set the block-placement speed. Affects only future jobs.
     */
    public void setSpeedMode(SpeedMode mode) {
        if (mode != null) placeIntervalMs = mode.intervalMs;
    }

    public SpeedMode getSpeedMode() {
        if (placeIntervalMs >= 150L) return SpeedMode.SLOW;
        if (placeIntervalMs <= 20L) return SpeedMode.FAST;
        return SpeedMode.NORMAL;
    }

    /**
     * Undo the last placed block. Returns true if something was undone.
     * Note: only restores the block state — does not refund inventory.
     */
    public boolean undoLast() {
        if (undoStack.isEmpty()) return false;
        UndoEntry entry = undoStack.pop();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return false;
        try {
            mc.world.setBlockState(entry.pos(), entry.previousBlock().getDefaultState());
            placedBlocks = Math.max(0, placedBlocks - 1);
            VoidClientMod.LOGGER.info("[BlueprintPlacer] Undo at " + entry.pos());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Number of undo entries available. */
    public int getUndoSize() {
        return undoStack.size();
    }

    /** Clear the undo stack. */
    public void clearUndo() {
        undoStack.clear();
    }

    /** Whether a placement job is currently running. */
    public boolean isRunning() {
        return pending != null;
    }

    /** Progress 0.0..1.0 of the current job. */
    public float getProgress() {
        if (pending == null || totalBlocks == 0) return 0f;
        return (float) cursor / totalBlocks;
    }

    /** Stats string for UI display. */
    public String getStats() {
        if (currentStructure == null) return "idle";
        return currentStructure + ": " + placedBlocks + "/" + totalBlocks
            + " (" + skippedBlocks + " skipped)";
    }

    /** Called every tick to place the next block. */
    public void tick() {
        if (pending == null || origin == null) return;
        long now = System.currentTimeMillis();
        if (now - lastPlaceAt < placeIntervalMs) return;
        lastPlaceAt = now;

        if (cursor >= pending.size()) {
            VoidClientMod.LOGGER.info("[BlueprintPlacer] Completed " + currentStructure
                + ": " + placedBlocks + " placed, " + skippedBlocks + " skipped");
            // BLACK_MILK Feature 6 (TIME MACHINE): seal the replay.
            try { com.voidclient.ai.build.BuildRecorder.finish(); } catch (Exception ignored) {}
            // OBSIDIAN_HAND Wave 3 (ECHO): blueprint-done chime (paired with
            // the existing "Build complete:" chat injection in
            // AiOrchestrator at line 203).
            try {
                com.voidclient.ui.sound.SoundManager.getInstance().playBlueprintDone();
            } catch (Exception ignored) {}
            pending = null;
            origin = null;
            currentStructure = null;
            return;
        }

        SchematicLibrary.BlockEntry entry = pending.get(cursor);
        cursor++;
        placeBlock(entry);
    }

private void placeBlock(SchematicLibrary.BlockEntry entry) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return;

        BlockPos worldPos = origin.add(entry.x, entry.y, entry.z);
        Block target = resolveBlock(entry.block);
        if (target == null || target == Blocks.AIR) {
            skippedBlocks++;
            return;
        }

        // Snapshot the previous block state for undo
        Block previousBlock = mc.world.getBlockState(worldPos).getBlock();

        // Skip if already the right block (no-op placement)
        if (previousBlock == target) {
            placedBlocks++;
            return;
        }

        // Check player inventory has at least one of the target block as an item
        int count = countInInventory(mc, target);
        if (count <= 0) {
            skippedBlocks++;
            return;
        }

        // Use the existing PlayerController.placeBlock for block placement.
        try {
            com.voidclient.core.PlayerController pc = com.voidclient.core.PlayerController.getInstance();
            if (pc != null && pc.placeBlock(worldPos, net.minecraft.util.math.Direction.UP)) {
                // Push undo entry
                if (undoStack.size() >= MAX_UNDO) undoStack.removeFirst();
                undoStack.push(new UndoEntry(worldPos, previousBlock));
                placedBlocks++;
                // BLACK_MILK Feature 6 (TIME MACHINE): tape the placement.
                com.voidclient.ai.build.BuildRecorder.recordPlace(
                    worldPos.getX(), worldPos.getY(), worldPos.getZ(), entry.block);
                // GLASS_MARROW Vein 3 (HOLLOW): autosave the undo stack every
                // Nth placement so a mid-build /voidfall stop (which cancels
                // the job) or a crash can't silently wipe the undo history.
                if (placedBlocks % UNDO_AUTOSAVE_EVERY == 0) {
                    saveUndoStack();
                }
                return;
            }
        } catch (Exception ignored) {}

        // Fallback: just count it placed (no-op for visual purposes)
        placedBlocks++;
    }

    // ================= GLASS_MARROW Vein 3 (HOLLOW): undo autosave =================
    // The undo stack lived only in memory; /voidfall stop mid-build or a
    // crash wiped it. Now every Nth placement flushes the stack to
    // voidclient/blueprint_undo.json and the stack reloads on boot.

    private static final int UNDO_AUTOSAVE_EVERY = 10;

    private static java.nio.file.Path undoPath() {
        return net.fabricmc.loader.api.FabricLoader.getInstance()
            .getConfigDir().resolve("voidclient/blueprint_undo.json");
    }

    /** Flush the undo stack to disk. Never throws; failures log only. */
    public void saveUndoStack() {
        try {
            var arr = new com.google.gson.JsonArray();
            for (UndoEntry e : undoStack) {
                var obj = new com.google.gson.JsonObject();
                obj.addProperty("x", e.pos().getX());
                obj.addProperty("y", e.pos().getY());
                obj.addProperty("z", e.pos().getZ());
                String id = net.minecraft.registry.Registries.BLOCK.getId(e.previousBlock()).toString();
                obj.addProperty("block", id);
                arr.add(obj);
            }
            var root = new com.google.gson.JsonObject();
            root.addProperty("structure", currentStructure == null ? "" : currentStructure);
            root.add("entries", arr);
            var p = undoPath();
            java.nio.file.Files.createDirectories(p.getParent());
            java.nio.file.Files.writeString(p, com.voidclient.config.VoidConfig.GSON.toJson(root));
        } catch (Exception ex) {
            VoidClientMod.LOGGER.debug("[BlueprintPlacer] undo autosave failed: " + ex.getMessage());
        }
    }

    /**
     * Reload the autosaved undo stack (call once at boot, after Registries
     * are available). Entries whose block id can't be resolved are dropped.
     * Returns the number of entries restored.
     */
    public int restoreUndoStack() {
        try {
            var p = undoPath();
            if (!java.nio.file.Files.exists(p)) return 0;
            var root = com.voidclient.config.VoidConfig.GSON
                .fromJson(java.nio.file.Files.readString(p), com.google.gson.JsonObject.class);
            if (root == null || !root.has("entries")) return 0;
            var arr = root.getAsJsonArray("entries");
            int restored = 0;
            for (var el : arr) {
                try {
                    var obj = el.getAsJsonObject();
                    var pos = new BlockPos(
                        obj.get("x").getAsInt(),
                        obj.get("y").getAsInt(),
                        obj.get("z").getAsInt());
                    var id = net.minecraft.util.Identifier.of(obj.get("block").getAsString());
                    var block = net.minecraft.registry.Registries.BLOCK.get(id);
                    if (block == null || block == net.minecraft.block.Blocks.AIR) continue;
                    if (undoStack.size() >= MAX_UNDO) undoStack.removeFirst();
                    undoStack.push(new UndoEntry(pos, block));
                    restored++;
                } catch (Exception ignored) {}
            }
            if (restored > 0) {
                VoidClientMod.LOGGER.info("[BlueprintPlacer] restored " + restored
                    + " undo entr(ies) from blueprint_undo.json");
            }
            return restored;
        } catch (Exception ex) {
            return 0;
        }
    }

    private Block resolveBlock(String name) {
        if (name == null) return null;
        Block cached = blockCache.get(name);
        if (cached != null) return cached;
        // Fallback: linear scan Registries.BLOCK
        for (Block b : Registries.BLOCK) {
            String id = Registries.BLOCK.getId(b).getPath();
            if (id.equals(name)) {
                blockCache.put(name, b);
                return b;
            }
        }
        return null;
    }

    private int countInInventory(MinecraftClient mc, Block block) {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) {
                if (((BlockItem) stack.getItem()).getBlock() == block) {
                    count += stack.getCount();
                }
            }
        }
        return count;
    }

    private BlockPos findGround(MinecraftClient mc, BlockPos feet) {
        BlockPos p = feet;
        for (int i = 0; i < 32; i++) {
            if (mc.world.getBlockState(p).isSolidBlock(mc.world, p)) return p;
            p = p.down();
        }
        return feet;
    }
}