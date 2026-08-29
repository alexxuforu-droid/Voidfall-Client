package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-module hotkeys (Phase 1.3).
 * Each module can be bound to any keyboard key; pressing it toggles the module.
 * Bindings are polled manually each client tick so they work without
 * re-registering Fabric keybindings at runtime.
 */
public class HotkeyManager {

    private static HotkeyManager instance;

    // moduleName -> GLFW keycode (0 = unbound)
    private final Map<String, Integer> bindings = new HashMap<>();
    private final Map<String, Boolean> previousStates = new HashMap<>();

    private HotkeyManager() {}

    public static HotkeyManager getInstance() {
        if (instance == null) {
            instance = new HotkeyManager();
        }
        return instance;
    }

    /** Load saved bindings from config */
    public void loadFromConfig() {
        VoidConfig config = VoidConfig.getInstance();
        if (config.moduleHotkeys != null) {
            bindings.clear();
            bindings.putAll(config.moduleHotkeys);
        }
        VoidClientMod.LOGGER.info("Loaded " + bindings.size() + " module hotkeys");
    }

    /** Persist current bindings */
    public void saveToConfig() {
        VoidConfig config = VoidConfig.getInstance();
        config.moduleHotkeys = new HashMap<>(bindings);
        config.save();
    }

    /** Poll bound keys and toggle modules on press (call once per client tick) */
    public void tick(MinecraftClient client) {
        if (client == null || client.player == null || client.currentScreen != null) return;
        if (bindings.isEmpty()) return; // No hotkeys bound, skip GLFW polling

        long window = client.getWindow().getHandle();

        for (Map.Entry<String, Integer> entry : bindings.entrySet()) {
            int code = entry.getValue();
            if (code <= 0) continue;

            boolean pressed = GLFW.glfwGetKey(window, code) == GLFW.GLFW_PRESS;
            String name = entry.getKey();

            boolean wasPressed = previousStates.getOrDefault(name, false);
            if (pressed && !wasPressed) {
                Module module = ModuleManager.getInstance().getModule(name);
                if (module != null) {
                    module.toggle();
                    var notification = com.voidclient.notification.NotificationManager.getInstance();
                    if (module.isEnabled()) {
                        notification.success(name + " enabled (" + getBoundKeyName(name) + ")");
                    } else {
                        notification.info(name + " disabled");
                    }
                }
            }
            previousStates.put(name, pressed);
        }
    }

    // --- Binding management ---

    public void bind(String moduleName, int glfwKeyCode) {
        bindings.put(moduleName, glfwKeyCode);
        previousStates.remove(moduleName);
        saveToConfig();
    }

    /** Replace all per-module bindings in one config write (used by profiles). */
    public void replaceBindings(Map<String, Integer> replacement) {
        bindings.clear();
        previousStates.clear();
        if (replacement != null) {
            replacement.forEach((name, code) -> {
                if (name != null && !name.isBlank() && code != null && code > 0) {
                    bindings.put(name, code);
                }
            });
        }
        saveToConfig();
    }

    public void unbind(String moduleName) {
        bindings.remove(moduleName);
        previousStates.remove(moduleName);
        saveToConfig();
    }

    public int getBinding(String moduleName) {
        return bindings.getOrDefault(moduleName, 0);
    }

    public String getBoundKeyName(String moduleName) {
        int code = getBinding(moduleName);
        return code > 0 ? keyCodeToName(code) : "";
    }

    public Map<String, Integer> getBindings() {
        return new HashMap<>(bindings);
    }

    // --- Key parsing helpers ---

    /**
     * Parse a human-friendly key name to a GLFW keycode.
     * Supports A-Z, 0-9, F1-F12, and common names (SPACE, SHIFT, CTRL, TAB, etc.)
     * Returns 0 if unrecognized.
     */
    public static int keyNameToCode(String name) {
        if (name == null || name.isBlank()) return 0;
        String k = name.trim().toUpperCase();

        // Single letter
        if (k.length() == 1) {
            char c = k.charAt(0);
            if (c >= 'A' && c <= 'Z') return GLFW.GLFW_KEY_A + (c - 'A');
            if (c >= '0' && c <= '9') return GLFW.GLFW_KEY_0 + (c - '0');
        }

        // Function keys
        if (k.matches("F([1-9]|1[0-2])")) {
            int num = Integer.parseInt(k.substring(1));
            return GLFW.GLFW_KEY_F1 + (num - 1);
        }

        return switch (k) {
            case "SPACE", "SPACEBAR" -> GLFW.GLFW_KEY_SPACE;
            case "SHIFT", "LEFTSHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case "CTRL", "CONTROL", "LEFTCTRL" -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case "ALT", "LEFTALT" -> GLFW.GLFW_KEY_LEFT_ALT;
            case "TAB" -> GLFW.GLFW_KEY_TAB;
            case "CAPSLOCK", "CAPS" -> GLFW.GLFW_KEY_CAPS_LOCK;
            case "BACKSPACE" -> GLFW.GLFW_KEY_BACKSPACE;
            case "ENTER", "RETURN" -> GLFW.GLFW_KEY_ENTER;
            case "GRAVE", "`" -> GLFW.GLFW_KEY_GRAVE_ACCENT;
            case "MINUS", "-" -> GLFW.GLFW_KEY_MINUS;
            case "EQUALS", "=" -> GLFW.GLFW_KEY_EQUAL;
            case "LEFTBRACKET", "[" -> GLFW.GLFW_KEY_LEFT_BRACKET;
            case "RIGHTBRACKET", "]" -> GLFW.GLFW_KEY_RIGHT_BRACKET;
            case "SEMICOLON", ";" -> GLFW.GLFW_KEY_SEMICOLON;
            case "APOSTROPHE", "'" -> GLFW.GLFW_KEY_APOSTROPHE;
            case "COMMA", "," -> GLFW.GLFW_KEY_COMMA;
            case "PERIOD", "." -> GLFW.GLFW_KEY_PERIOD;
            case "SLASH", "/" -> GLFW.GLFW_KEY_SLASH;
            case "BACKSLASH", "\\" -> GLFW.GLFW_KEY_BACKSLASH;
            case "UP" -> GLFW.GLFW_KEY_UP;
            case "DOWN" -> GLFW.GLFW_KEY_DOWN;
            case "LEFT" -> GLFW.GLFW_KEY_LEFT;
            case "RIGHT" -> GLFW.GLFW_KEY_RIGHT;
            case "INSERT" -> GLFW.GLFW_KEY_INSERT;
            case "DELETE", "DEL" -> GLFW.GLFW_KEY_DELETE;
            case "HOME" -> GLFW.GLFW_KEY_HOME;
            case "END" -> GLFW.GLFW_KEY_END;
            case "PAGEUP" -> GLFW.GLFW_KEY_PAGE_UP;
            case "PAGEDOWN" -> GLFW.GLFW_KEY_PAGE_DOWN;
            default -> 0;
        };
    }

    /** Convert a GLFW keycode back to a readable name */
    public static String keyCodeToName(int code) {
        if (code == 0) return "NONE";

        if (code >= GLFW.GLFW_KEY_A && code <= GLFW.GLFW_KEY_Z) {
            return String.valueOf((char) ('A' + (code - GLFW.GLFW_KEY_A)));
        }
        if (code >= GLFW.GLFW_KEY_0 && code <= GLFW.GLFW_KEY_9) {
            return String.valueOf((char) ('0' + (code - GLFW.GLFW_KEY_0)));
        }
        if (code >= GLFW.GLFW_KEY_F1 && code <= GLFW.GLFW_KEY_F12) {
            return "F" + (code - GLFW.GLFW_KEY_F1 + 1);
        }

        return switch (code) {
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "SHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "CTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "ALT";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> "`";
            case GLFW.GLFW_KEY_MINUS -> "-";
            case GLFW.GLFW_KEY_EQUAL -> "=";
            case GLFW.GLFW_KEY_LEFT_BRACKET -> "[";
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> "]";
            case GLFW.GLFW_KEY_SEMICOLON -> ";";
            case GLFW.GLFW_KEY_APOSTROPHE -> "'";
            case GLFW.GLFW_KEY_COMMA -> ",";
            case GLFW.GLFW_KEY_PERIOD -> ".";
            case GLFW.GLFW_KEY_SLASH -> "/";
            case GLFW.GLFW_KEY_BACKSLASH -> "\\";
            case GLFW.GLFW_KEY_UP -> "UP";
            case GLFW.GLFW_KEY_DOWN -> "DOWN";
            case GLFW.GLFW_KEY_LEFT -> "LEFT";
            case GLFW.GLFW_KEY_RIGHT -> "RIGHT";
            case GLFW.GLFW_KEY_INSERT -> "INSERT";
            case GLFW.GLFW_KEY_DELETE -> "DEL";
            case GLFW.GLFW_KEY_HOME -> "HOME";
            case GLFW.GLFW_KEY_END -> "END";
            case GLFW.GLFW_KEY_PAGE_UP -> "PGUP";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PGDN";
            default -> "KEY_" + code;
        };
    }
}
