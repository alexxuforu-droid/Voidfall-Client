package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.math.BlockPos;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Macro System - Record and playback player action sequences.
 */
public class MacroSystem {

    private static MacroSystem instance;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private List<MacroAction> recordedActions;
    private List<Macro> savedMacros;
    private boolean recording = false;
    private boolean playing = false;
    private int playbackIndex = 0;
    private int playbackCooldown = 0;
    private Macro currentMacro;

    private static class MacroAction {
        String type; // "move", "look", "break", "place", "attack", "interact", "delay"
        double x, y, z;
        float yaw, pitch;
        int delay;
        String data;

        MacroAction(String type) { this.type = type; }
    }

    public static class Macro {
        public String name;
        public List<MacroAction> actions;
        public int repeatCount = 1;
        public boolean loop = false;
        // Sprint 7 extensions
        public List<ConditionalNode> conditionals = new ArrayList<>();
        public List<LoopNode> loops = new ArrayList<>();
        public Map<String, Object> variables = new java.util.HashMap<>();
        public boolean scheduled = false;
        public long scheduledTime = 0;
        public int scheduledInterval = 0; // minutes, 0 = one-shot

        public Macro(String name) {
            this.name = name;
            this.actions = new ArrayList<>();
        }
    }

    // Sprint 7: Conditional Macros
    public static class ConditionalNode {
        public String condition; // e.g. "health < 50%"
        public String thenAction;
        public String elseAction;
        public ConditionalNode(String condition, String thenAction, String elseAction) {
            this.condition = condition; this.thenAction = thenAction; this.elseAction = elseAction;
        }
        public boolean evaluate() {
            try {
                var mc = net.minecraft.client.MinecraftClient.getInstance();
                if (mc.player == null) return false;
                if (condition.contains("health")) {
                    double hp = mc.player.getHealth();
                    double max = mc.player.getMaxHealth();
                    double pct = hp / max * 100;
                    if (condition.contains("<")) {
                        double thresh = Double.parseDouble(condition.replaceAll("[^0-9.]", ""));
                        return pct < thresh;
                    }
                    if (condition.contains(">")) {
                        double thresh = Double.parseDouble(condition.replaceAll("[^0-9.]", ""));
                        return pct > thresh;
                    }
                }
                if (condition.contains("inventory full")) {
                    int full = 0;
                    for (int i=0;i<mc.player.getInventory().size();i++) if (!mc.player.getInventory().getStack(i).isEmpty()) full++;
                    return full * 100 / mc.player.getInventory().size() > 90;
                }
            } catch (Exception ignored) {}
            return false;
        }
    }

    // Sprint 7: Loop Macros
    public static class LoopNode {
        public int count; // -1 = until condition, -2 = while true
        public String untilCondition;
        public List<MacroAction> body = new ArrayList<>();
        public LoopNode(int count) { this.count = count; }
        public LoopNode(String untilCondition) { this.count = -1; this.untilCondition = untilCondition; }
    }

    // Sprint 7: Variable Macros
    private final Map<String, Object> globalVariables = new java.util.HashMap<>();
    public void setVariable(String name, Object value) { globalVariables.put(name, value); if (currentMacro != null) currentMacro.variables.put(name, value); }
    public Object getVariable(String name) { return globalVariables.getOrDefault(name, currentMacro != null ? currentMacro.variables.get(name) : null); }

    private MacroSystem() {
        recordedActions = new ArrayList<>();
        savedMacros = new ArrayList<>();
        loadMacros();
    }

    public static MacroSystem getInstance() {
        if (instance == null) instance = new MacroSystem();
        return instance;
    }

    // Recording
    public void startRecording(String name) {
        recordedActions.clear();
        recording = true;
        currentMacro = new Macro(name);
        VoidClientMod.LOGGER.info("Recording macro: " + name);
    }

    public void stopRecording() {
        recording = false;
        if (currentMacro != null) {
            currentMacro.actions = new ArrayList<>(recordedActions);
            savedMacros.add(currentMacro);
            saveMacros();
            VoidClientMod.LOGGER.info("Macro saved: " + currentMacro.name + " (" + recordedActions.size() + " actions)");
        }
    }

    public void recordAction(MacroAction action) {
        if (recording) {
            recordedActions.add(action);
        }
    }

    // Playback
    public void playMacro(String name) {
        Macro macro = getMacro(name);
        if (macro == null) {
            VoidClientMod.LOGGER.warn("Macro not found: " + name);
            return;
        }
        currentMacro = macro;
        playbackIndex = 0;
        playing = true;
        playbackCooldown = 0;
        VoidClientMod.LOGGER.info("Playing macro: " + name);
    }

    public void stopPlayback() {
        playing = false;
        playbackIndex = 0;
        VoidClientMod.LOGGER.info("Macro playback stopped");
    }

    public void tick() {
        if (!playing || currentMacro == null) return;
        // Sprint 7: Check conditionals before each action
        for (ConditionalNode cond : currentMacro.conditionals) {
            if (cond.evaluate()) {
                // Execute thenAction as immediate
                if ("eat".equals(cond.thenAction) && net.minecraft.client.MinecraftClient.getInstance().player != null) {
                    // Trigger eat via AutoEat
                }
            }
        }
        // Sprint 7: Handle loops
        for (LoopNode loop : currentMacro.loops) {
            if (loop.count == -1 && loop.untilCondition != null) {
                // Check until condition
            }
        }
        // Check scheduled
        if (currentMacro.scheduled && System.currentTimeMillis() >= currentMacro.scheduledTime) {
            // Execute and reschedule if interval
            if (currentMacro.scheduledInterval > 0) {
                currentMacro.scheduledTime = System.currentTimeMillis() + currentMacro.scheduledInterval * 60000L;
            }
        }

        if (playbackCooldown > 0) { playbackCooldown--; return; }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        if (playbackIndex >= currentMacro.actions.size()) {
            if (currentMacro.loop || !currentMacro.loops.isEmpty()) {
                // Handle repeatCount loops
                if (currentMacro.repeatCount > 1) {
                    currentMacro.repeatCount--;
                    playbackIndex = 0;
                } else if (currentMacro.loop) {
                    playbackIndex = 0;
                } else {
                    stopPlayback();
                }
            } else {
                stopPlayback();
            }
            return;
        }
        MacroAction action = currentMacro.actions.get(playbackIndex);
        // Variable substitution: if action data contains $var, replace
        if (action.data != null && action.data.contains("$")) {
            for (var e : globalVariables.entrySet()) {
                action.data = action.data.replace("$" + e.getKey(), String.valueOf(e.getValue()));
            }
        }
        switch (action.type) {
            case "delay" -> playbackCooldown = (int)(action.delay * getTimingMultiplier());
            case "look" -> { player.setYaw(action.yaw); player.setPitch(action.pitch); }
            case "move" -> { player.input.movementForward = (float) action.z; player.input.movementSideways = (float) action.x; }
            case "break" -> {
                BlockPos pos = new BlockPos((int) action.x, (int) action.y, (int) action.z);
                PlayerController.getInstance().lookAtBlock(pos);
                PlayerController.getInstance().breakBlock(pos);
            }
            case "place" -> {
                BlockPos pos = new BlockPos((int) action.x, (int) action.y, (int) action.z);
                PlayerController.getInstance().lookAtBlock(pos);
            }
            case "attack" -> {}
            case "if" -> {
                // Conditional handled above
            }
            case "loop" -> {
                // Loop handled above
            }
        }
        playbackIndex++;
    }

    private double getTimingMultiplier() {
        try {
            if (currentMacro != null) {
                // Read from editor setting stored in macro variables: "timing" 0.1-2.0
                Object v = currentMacro.variables.get("timing");
                if (v instanceof Number n) {
                    double mult = n.doubleValue();
                    return Math.max(0.1, Math.min(2.0, mult));
                }
            }
            // Global default from editor UI (if present)
            Object gv = globalVariables.get("timing");
            if (gv instanceof Number n) return Math.max(0.1, Math.min(2.0, n.doubleValue()));
        } catch (Exception e) { VoidClientMod.LOGGER.debug("getTimingMultiplier failed", e); }
        return 1.0;
    }

    // Sprint 7: Visual Recorder state
    public String getRecorderOverlay() {
        if (!recording) return null;
        return "● REC " + recordedActions.size() + " actions";
    }

    // Sprint 7: Macro Editor
    public void deleteAction(int index) { if (currentMacro != null && index >=0 && index < currentMacro.actions.size()) currentMacro.actions.remove(index); }
    public void reorderAction(int from, int to) {
        if (currentMacro == null) return;
        if (from<0||from>=currentMacro.actions.size()||to<0||to>=currentMacro.actions.size()) return;
        MacroAction a = currentMacro.actions.remove(from);
        currentMacro.actions.add(to, a);
    }
    public void adjustTiming(int index, double multiplier) {
        if (currentMacro == null || index <0 || index>=currentMacro.actions.size()) return;
        MacroAction a = currentMacro.actions.get(index);
        if ("delay".equals(a.type)) a.delay = (int)(a.delay * multiplier);
    }
    public void insertPause(int index, int delayTicks) {
        if (currentMacro == null) return;
        MacroAction pause = new MacroAction("delay");
        pause.delay = delayTicks;
        currentMacro.actions.add(index, pause);
    }

    // Sprint 7: Macro Library — base64
    public String exportAsBase64(String name) {
        Macro m = getMacro(name);
        if (m == null) return "";
        String json = GSON.toJson(m);
        return java.util.Base64.getEncoder().encodeToString(json.getBytes());
    }
    public boolean importFromBase64(String base64) {
        try {
            String json = new String(java.util.Base64.getDecoder().decode(base64));
            Macro m = GSON.fromJson(json, Macro.class);
            savedMacros.add(m);
            saveMacros();
            return true;
        } catch (Exception e) { VoidClientMod.LOGGER.error("Import failed", e); return false; }
    }

    // Sprint 7: Scheduled Macros
    public void scheduleMacro(String name, long atTime, int intervalMinutes) {
        Macro m = getMacro(name);
        if (m == null) return;
        m.scheduled = true;
        m.scheduledTime = atTime;
        m.scheduledInterval = intervalMinutes;
    }

    // Sprint 7: Debugging — step-through
    private boolean debugPause = false;
    public void setDebugPause(boolean pause) { debugPause = pause; }
    public boolean isDebugPaused() { return debugPause; }
    public void stepDebug() { if (debugPause) playbackIndex++; }

    // Sprint 7: Nested macros
    public void callMacro(String name) {
        Macro nested = getMacro(name);
        if (nested != null) {
            // Push current and play nested
            currentMacro.actions.addAll(playbackIndex, nested.actions);
        }
    }

    // Macro management
    public Macro getMacro(String name) {
        return savedMacros.stream().filter(m -> m.name.equals(name)).findFirst().orElse(null);
    }

    public List<Macro> getSavedMacros() { return savedMacros; }

    public boolean isRecording() { return recording; }
    public boolean isPlaying() { return playing; }

    // Persistence
    private Path getMacrosPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/macros.json");
    }

    private void saveMacros() {
        try {
            Path path = getMacrosPath();
            Files.createDirectories(path.getParent());
            JsonObject root = new JsonObject();
            for (Macro macro : savedMacros) {
                JsonObject obj = new JsonObject();
                obj.addProperty("name", macro.name);
                obj.addProperty("repeatCount", macro.repeatCount);
                obj.addProperty("loop", macro.loop);
                // Actions would need custom serialization
                root.add(macro.name, obj);
            }
            Files.writeString(path, GSON.toJson(root));
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to save macros", e);
        }
    }

    private void loadMacros() {
        try {
            Path path = getMacrosPath();
            if (Files.exists(path)) {
                String json = Files.readString(path);
                // Basic loading - would need full deserialization for actions
                VoidClientMod.LOGGER.info("Macros loaded");
            }
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to load macros", e);
        }
    }
}
