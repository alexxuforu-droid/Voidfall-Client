package com.voidclient.command;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.ui.VoidUI;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

public class VoidCommand {

    public static void register() {
        try {
            ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
                dispatcher.register(ClientCommandManager.literal("void")
                    .executes(ctx -> {
                        MinecraftClient.getInstance().setScreen(new VoidUI());
                        return 1;
                    })
                    .then(ClientCommandManager.literal("hud")
                        .executes(ctx -> {
                            MinecraftClient.getInstance().send(() ->
                                MinecraftClient.getInstance().setScreen(new com.voidclient.ui.HudEditScreen()));
                            sendMessage("HUD editor opened - drag panels, ESC to save");
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("chain")
                        .then(ClientCommandManager.argument("template", StringArgumentType.string())
                            .executes(ctx -> {
                                String template = StringArgumentType.getString(ctx, "template");
                                com.voidclient.core.TaskChainEngine.getInstance().startChain(template);
                                sendMessage("Started task chain: " + template);
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("trigger")
                        .then(ClientCommandManager.literal("add")
                            .then(ClientCommandManager.argument("name", StringArgumentType.string())
                                .then(ClientCommandManager.argument("condition", StringArgumentType.string())
                                    .then(ClientCommandManager.argument("action", StringArgumentType.string())
                                        .then(ClientCommandManager.argument("cooldown", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                            .executes(ctx -> {
                                                String name = StringArgumentType.getString(ctx, "name");
                                                String condition = StringArgumentType.getString(ctx, "condition");
                                                String action = StringArgumentType.getString(ctx, "action");
                                                int cooldown = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "cooldown");
                                                com.voidclient.core.ConditionalTriggerEngine.getInstance().addTrigger(name, condition, action, cooldown);
                                                sendMessage("Added trigger: " + name);
                                                return 1;
                                            })
                                        )
                                    )
                                )
                            )
                        )
                        .then(ClientCommandManager.literal("remove")
                            .then(ClientCommandManager.argument("name", StringArgumentType.string())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    com.voidclient.core.ConditionalTriggerEngine.getInstance().removeTrigger(name);
                                    sendMessage("Removed trigger: " + name);
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("list")
                            .executes(ctx -> {
                                var triggers = com.voidclient.core.ConditionalTriggerEngine.getInstance().getTriggers();
                                if (triggers.isEmpty()) {
                                    sendMessage("No triggers registered");
                                } else {
                                    for (var t : triggers) {
                                        sendMessage("  " + t.name + " (cooldown: " + t.cooldownMs + "ms, enabled: " + t.enabled + ")");
                                    }
                                }
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("blueprint")
                        .executes(ctx -> {
                            MinecraftClient.getInstance().send(() ->
                                MinecraftClient.getInstance().setScreen(new com.voidclient.ui.BlueprintScreen()));
                            sendMessage("Blueprint Builder opened - select a blueprint, preview, then build!");
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("help")
                        .executes(ctx -> { showHelp(); return 1; })
                    )
                    .then(ClientCommandManager.literal("start")
                        .then(ClientCommandManager.argument("module", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String moduleName = StringArgumentType.getString(ctx, "module");
                                return startModule(moduleName) ? 1 : 0;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("stop")
                        .executes(ctx -> { ModuleManager.getInstance().stopAll(); sendMessage("All modules stopped"); return 1; })
                    )
                    .then(ClientCommandManager.literal("pause")
                        .executes(ctx -> { ModuleManager.getInstance().pauseAll(); sendMessage("All modules paused"); return 1; })
                    )
                    .then(ClientCommandManager.literal("resume")
                        .executes(ctx -> { ModuleManager.getInstance().resumeAll(); sendMessage("All modules resumed"); return 1; })
                    )
                    .then(ClientCommandManager.literal("list")
                        .executes(ctx -> { listModules(); return 1; })
                    )
                    .then(ClientCommandManager.literal("status")
                        .executes(ctx -> { showStatus(); return 1; })
                    )
                    .then(ClientCommandManager.literal("wand")
                        .executes(ctx -> {
                            MinecraftClient client = MinecraftClient.getInstance();
                            if (client.player != null) {
                                ItemStack wandStack = new ItemStack(Items.BLAZE_ROD);
                                wandStack.set(DataComponentTypes.CUSTOM_NAME, Text.of("Void Wand"));
                                client.player.getInventory().offerOrDrop(wandStack);
                                sendMessage("Wand given!");
                            }
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("toggle")
                        .then(ClientCommandManager.argument("module", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String moduleName = StringArgumentType.getString(ctx, "module");
                                Module module = ModuleManager.getInstance().getModule(moduleName);
                                if (module != null) {
                                    module.toggle();
                                    sendMessage(module.getName() + " " + (module.isEnabled() ? "enabled" : "disabled"));
                                } else {
                                    sendMessage("Module not found: " + moduleName);
                                }
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("hotkey")
                        .then(ClientCommandManager.argument("module", StringArgumentType.string())
                            .then(ClientCommandManager.argument("key", StringArgumentType.word())
                                .executes(ctx -> {
                                    String moduleName = StringArgumentType.getString(ctx, "module");
                                    String keyName = StringArgumentType.getString(ctx, "key");
                                    
                                    Module module = ModuleManager.getInstance().getModule(moduleName);
                                    if (module == null) {
                                        sendMessage("Module not found: " + moduleName);
                                        return 0;
                                    }
                                    
                                    int code = com.voidclient.core.HotkeyManager.keyNameToCode(keyName);
                                    if (code == 0) {
                                        sendMessage("Unknown key: " + keyName);
                                        return 0;
                                    }
                                    
                                    com.voidclient.core.HotkeyManager.getInstance().bind(module.getName(), code);
                                    sendMessage("Bound " + module.getName() + " to key " 
                                        + com.voidclient.core.HotkeyManager.keyCodeToName(code));
                                    return 1;
                                })
                            )
                        )
                    )
                    .then(ClientCommandManager.literal("unbind")
                        .then(ClientCommandManager.argument("module", StringArgumentType.string())
                            .executes(ctx -> {
                                String moduleName = StringArgumentType.getString(ctx, "module");
                                Module module = ModuleManager.getInstance().getModule(moduleName);
                                if (module == null) {
                                    sendMessage("Module not found: " + moduleName);
                                    return 0;
                                }
                                
                                int oldKey = com.voidclient.core.HotkeyManager.getInstance().getBinding(module.getName());
                                if (oldKey == 0) {
                                    sendMessage(module.getName() + " has no hotkey bound");
                                    return 0;
                                }
                                
                                com.voidclient.core.HotkeyManager.getInstance().unbind(module.getName());
                                sendMessage("Unbound hotkey from " + module.getName());
                                return 1;
                            })
                        )
                    )
                );
            });
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to register void commands", e);
        }
    }

    private static boolean startModule(String name) {
        Module module = ModuleManager.getInstance().getModule(name);
        if (module != null) {
            module.enable();
            sendMessage("Started: " + module.getName());
            return true;
        } else {
            sendMessage("Module not found: " + name);
            return false;
        }
    }

    private static void listModules() {
        sendMessage("=== MODULES ===");
        for (Module module : ModuleManager.getInstance().getModules()) {
            String status = module.isEnabled() ? "[ON]" : "[OFF]";
            sendMessage(status + " " + module.getName());
        }
    }

    private static void showStatus() {
        ModuleManager manager = ModuleManager.getInstance();
        sendMessage("=== STATUS ===");
        sendMessage("Active: " + manager.getActiveCount());
        sendMessage("Paused: " + manager.getPausedCount());
        sendMessage("Total: " + manager.getModules().size());
    }

    private static void showHelp() {
        sendMessage("=== VOID CLIENT HELP ===");
        sendMessage("/void - Open UI");
        sendMessage("/void start <module> - Start module");
        sendMessage("/void stop - Stop all modules");
        sendMessage("/void pause - Pause all modules");
        sendMessage("/void resume - Resume all modules");
        sendMessage("/void list - List all modules");
        sendMessage("/void status - Show status");
        sendMessage("/void wand - Get selection wand");
        sendMessage("/void toggle <module> - Toggle module");
        sendMessage("/void hotkey <module> <key> - Bind module hotkey");
        sendMessage("/void unbind <module> - Remove module hotkey");
        sendMessage("/void hud - Open draggable HUD editor");
        sendMessage("/void chain <template> - Start task chain");
        sendMessage("/void trigger add <name> <condition> <action> <cooldownMs> - Add conditional trigger");
        sendMessage("/void trigger remove <name> - Remove trigger");
        sendMessage("/void trigger list - List triggers");
        sendMessage("/void blueprint - Open blueprint builder (preview, rotate, build)");
    }

    private static void sendMessage(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.of("[Void] " + message), false);
        }
    }
}
