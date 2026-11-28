package com.voidclient.command;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.quality.ModuleSmokeTestRunner;
import com.voidclient.ui.VoidUI;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

public class VoidCommand {

    // GLASS_MARROW Vein 7 (WELD): captured at registration so
    // showHelp() can introspect the REAL tree instead of a hand-list.
    private static CommandDispatcher<?> activeDispatcher;

    /**
     * SILK_LACQUER Wave 6 (CANON): the live command paths for any
     * introspecting consumer (HelpOverlay's index, docs generation).
     * Null before registration; consumers must fall back.
     */
    public static List<String> liveCommandPaths() {
        if (activeDispatcher == null) return List.of();
        try {
            return com.voidclient.core.CommandIntrospector.renderChatLines(activeDispatcher);
        } catch (Throwable t) {
            return List.of();
        }
    }

    public static void register() {
        try {
            ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
                activeDispatcher = dispatcher;
                dispatcher.register(ClientCommandManager.literal("voidfall")
                    .executes(ctx -> {
                        var mc = MinecraftClient.getInstance();
                        mc.execute(() -> mc.setScreen(new VoidUI()));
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
                                                // OBSIDIAN_HAND Wave 7 (BEACON):
                                                // confirm before registering a
                                                // new trigger — could automate
                                                // hostile actions on a server.
                                                final String n2 = name, c2 = condition, a2 = action;
                                                final int cd2 = cooldown;
                                                requestIrreversibleConfirmation(
                                                    "Register trigger '" + n2 + "'? (runs automatically)",
                                                    () -> {
                                                        com.voidclient.core.ConditionalTriggerEngine.getInstance().addTrigger(n2, c2, a2, cd2);
                                                        sendMessage("Added trigger: " + n2);
                                                    });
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
                    .then(ClientCommandManager.literal("preset")
                        .then(ClientCommandManager.argument("name", StringArgumentType.word())
                            .executes(ctx -> {
                                String name = StringArgumentType.getString(ctx, "name");
                                // OBSIDIAN_HAND Wave 7 (BEACON): presets turn
                                // on multiple modules at once; confirm
                                // before applying on servers.
                                requestConfirmation(
                                    "Apply preset '" + name + "' (turns on multiple modules)?",
                                    () -> {
                                        applyPreset(name);
                                        sendMessage("Applied preset: " + name);
                                    });
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("help")
                        .executes(ctx -> { showHelp(); return 1; })
                        .then(ClientCommandManager.literal("search")
                            .then(ClientCommandManager.argument("query", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String q = StringArgumentType.getString(ctx, "query");
                                    // OBSIDIAN_HAND Wave 4 (FORK): open
                                    // the searchable HelpOverlay with the
                                    // query pre-filled.
                                    MinecraftClient client = MinecraftClient.getInstance();
                                    if (client == null) return 0;
                                    final String fq = q;
                                    client.execute(() -> {
                                        com.voidclient.ui.HelpOverlay overlay =
                                            new com.voidclient.ui.HelpOverlay();
                                        overlay.setSearchQuery(fq);
                                        client.setScreen(overlay);
                                    });
                                    return 1;
                                })
                            )
                        )
                    )
                    .then(ClientCommandManager.literal("tour")
                        // OBSIDIAN_HAND Wave 4 (FORK): replay the first-time
                        // tour. Resets the .onboarded marker so the tour
                        // shows again even if it was previously completed.
                        .executes(ctx -> {
                            com.voidclient.ui.OnboardingScreen.markOnboarded();
                            // Reverse the marker so the tour actually shows
                            // on next open. (markOnboarded writes the file;
                            // to force a replay we delete it.)
                            try {
                                java.nio.file.Files.deleteIfExists(
                                    com.voidclient.ui.OnboardingScreen.onboardedMarkerPath());
                            } catch (Exception ignored) {}
                            com.voidclient.VoidClientMod.resetOnboardingGate();
                            MinecraftClient client = MinecraftClient.getInstance();
                            if (client != null) {
                                client.execute(() -> client.setScreen(
                                    new com.voidclient.ui.OnboardingScreen()));
                            }
                            return 1;
                        })
                    )
                    // ================= OBSIDIAN_HAND Wave 8 (EMBER): easter eggs =================
                    // All four are singleplayer-gated per the plan's risk note:
                    // servers can't see anything extra, and anti-cheat heuristics
                    // have no new surface to flag.
                    .then(ClientCommandManager.literal("hug")
                        .executes(ctx -> {
                            if (requireSingleplayer("hug")) return 0;
                            String[] hugs = {
                                "(っ◔◡◔)っ ♥ Voidfall wraps you in a warm void-hug ♥",
                                "⊂(・﹏・⊂) A hug drifts in from the event horizon.",
                                "༼ つ ◕_◕ ༽つ take this hug, traveler"
                            };
                            sendMessage(hugs[(int) (Math.random() * hugs.length)]);
                            try {
                                com.voidclient.ui.sound.SoundManager.getInstance().playChime();
                            } catch (Exception ignored) {}
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("coffee")
                        .executes(ctx -> {
                            if (requireSingleplayer("coffee")) return 0;
                            var nm = com.voidclient.notification.NotificationManager.getInstance();
                            nm.success("Coffee brewed — 100% locally generated, 0 ms latency");
                            sendMessage("\u2615 ssssllluuuurrrppp... the void provides.");
                            try {
                                // "slurp" — a drippy note pitched down
                                com.voidclient.ui.sound.SoundManager.getInstance().playDrip();
                            } catch (Exception ignored) {}
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("konami")
                        .executes(ctx -> {
                            if (requireSingleplayer("konami")) return 0;
                            // Unlock a session-scoped rainbow accent. The toggle
                            // is stored in VoidRender's theme layer; flip and
                            // toast. Run again to lock it back.
                            boolean nowRainbow = com.voidclient.ui.render.VoidRender.toggleSessionRainbow();
                            sendMessage(nowRainbow
                                ? "\u00a7c\u00a7lKONAMI ACCEPTED\u00a7r\u00a77 — rainbow accent unlocked for this session"
                                : "\u00a77Konami mode off — the void is black again");
                            try {
                                com.voidclient.ui.sound.SoundManager.getInstance().playPaletteOpen();
                            } catch (Exception ignored) {}
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("credits")
                        .executes(ctx -> {
                            if (requireSingleplayer("credits")) return 0;
                            sendMessage("\u00a7bVoidfall\u00a77 — contributors & source:");
                            sendMessage("\u00a78https://github.com/anomalyco/opencode");
                            sendMessage("\u00a77Opening in browser...");
                            try {
                                MinecraftClient c = MinecraftClient.getInstance();
                                if (c != null) {
                                    c.execute(() -> com.voidclient.ui.BrowserOverlay.getInstance()
                                        .open("https://github.com/anomalyco/opencode"));
                                }
                            } catch (Exception ignored) {}
                            return 1;
                        })
                    )
                    // GLASS_MARROW Vein 4 (TIDE): full-state backup / restore.
                    // Export zips voidclient/ + voidfall/ into the game dir;
                    // import restores all-or-nothing (zip-slip safe) and
                    // snapshots the previous config first.
                    .then(ClientCommandManager.literal("config")
                        .then(ClientCommandManager.literal("export")
                            .executes(ctx -> {
                                try {
                                    Path dest = com.voidclient.config.ConfigBackup.defaultExportPath();
                                    int n = com.voidclient.config.ConfigBackup.exportTo(dest);
                                    sendMessage("Config exported: " + n + " files -> " + dest.getFileName());
                                } catch (Exception e) {
                                    sendError("Config export failed: " + e.getMessage());
                                    return 0;
                                }
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("import")
                            .then(ClientCommandManager.argument("file", StringArgumentType.string())
                                .executes(ctx -> {
                                    final String fileArg = StringArgumentType.getString(ctx, "file");
                                    // IRREVERSIBLE: overwrites the live config.
                                    requestIrreversibleConfirmation(
                                        "Restore config from '" + fileArg + "'? Current settings will be overwritten.",
                                        () -> {
                                            try {
                                                Path src = Path.of(fileArg);
                                                int n = com.voidclient.config.ConfigBackup.importFrom(src);
                                                sendMessage("Config imported: " + n + " files restored. Re-launch to apply everything.");
                                            } catch (Exception e) {
                                                sendError("Config import failed: " + e.getMessage());
                                            }
                                        });
                                    return 1;
                                })
                            )
                        )
                    )
                    // GLASS_MARROW Vein 6 (RIBBON): local-only, opt-in
                    // telemetry. OFF by default; 'on' starts collecting to
                    // voidclient/telemetry.jsonl (append-only, capped 1000
                    // lines); 'show' prints the local log so the user can
                    // see exactly what's collected; 'clear' wipes it.
                    .then(ClientCommandManager.literal("telemetry")                        .then(ClientCommandManager.literal("on")
                            .executes(ctx -> {
                                com.voidclient.telemetry.Telemetry.setEnabled(true);
                                sendMessage("Telemetry ON (local file only — never sent anywhere). /voidfall telemetry show to inspect.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("off")
                            .executes(ctx -> {
                                com.voidclient.telemetry.Telemetry.setEnabled(false);
                                sendMessage("Telemetry OFF.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("status")
                            .executes(ctx -> {
                                sendMessage("Telemetry: " + (com.voidclient.telemetry.Telemetry.isEnabled()
                                    ? "§aON (local only)" : "§7OFF (default)"));
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("show")
                            .executes(ctx -> {
                                String log = com.voidclient.telemetry.Telemetry.readLog();
                                sendMessage("§6=== Local telemetry log ===");
                                String[] lines = log.split("\n");
                                int shown = 0;
                                for (int i = lines.length - 1; i >= 0 && shown < 15; i--, shown++) {
                                    sendMessage("§7" + lines[i]);
                                }
                                if (lines.length > 15) {
                                    sendMessage("§7... (" + (lines.length - 15) + " older line(s))");
                                }
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("clear")
                            .executes(ctx -> {
                                com.voidclient.telemetry.Telemetry.clear();
                                sendMessage("Telemetry log wiped.");
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("modules")
                        .executes(ctx -> { listModules(""); return 1; })
                        .then(ClientCommandManager.argument("query", StringArgumentType.greedyString())
                            .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                ModuleManager.getInstance().getModuleNames(), builder))
                            .executes(ctx -> {
                                listModules(StringArgumentType.getString(ctx, "query"));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("enable")
                        .then(ClientCommandManager.argument("module", StringArgumentType.greedyString())
                            .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                ModuleManager.getInstance().getModuleNames(), builder))
                            .executes(ctx -> startModule(StringArgumentType.getString(ctx, "module")) ? 1 : 0)
                        )
                    )
                    .then(ClientCommandManager.literal("disable")
                        .then(ClientCommandManager.argument("module", StringArgumentType.greedyString())
                            .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                ModuleManager.getInstance().getModuleNames(), builder))
                            .executes(ctx -> stopModule(StringArgumentType.getString(ctx, "module")) ? 1 : 0)
                        )
                    )
                    // Short aliases for existing modules. SILK_LACQUER Wave 2 (CLEAN CUTS):
                    // removed antibot / antiknockback / triggerbot — they
                    // toggled modules that don't exist in the registry and
                    // silently no-opped. The dead-alias guard test enforces
                    // that every alias below resolves live.
                    .then(ClientCommandManager.literal("killaura")
                        .executes(ctx -> toggleNamedModule("Kill Aura") ? 1 : 0))
                    .then(ClientCommandManager.literal("blink")
                        .executes(ctx -> toggleNamedModule("Blink") ? 1 : 0))
                    .then(ClientCommandManager.literal("autobridge")
                        .executes(ctx -> toggleNamedModule("Auto Bridge") ? 1 : 0))
                    .then(ClientCommandManager.literal("quality")
                        .executes(ctx -> {
                            String result = com.voidclient.quality.QualityGates.runAll();
                            for (String line : result.split("\n")) {
                                sendMessage(line);
                            }
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("moduletest")
                        .then(ClientCommandManager.argument("ticks", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 200))
                            .executes(ctx -> {
                                int ticks = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "ticks");
                                boolean started = ModuleSmokeTestRunner.getInstance().start(ticks);
                                if (!started) {
                                    sendMessage(ModuleSmokeTestRunner.getInstance().isRunning()
                                        ? "Module test already running"
                                        : "Module test requires an active world and player");
                                    return 0;
                                }
                                return 1;
                            })
                        )
                        .executes(ctx -> {
                            boolean started = ModuleSmokeTestRunner.getInstance().start(20);
                            if (!started) {
                                sendMessage(ModuleSmokeTestRunner.getInstance().isRunning()
                                    ? "Module test already running"
                                    : "Module test requires an active world and player");
                                return 0;
                            }
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("recovery")
                        .then(ClientCommandManager.literal("restore")
                            .executes(ctx -> {
                                boolean restored = com.voidclient.integration.IntegrationManager.getInstance().restoreCrashRecovery();
                                sendMessage(restored ? "Crash recovery restored." : "No valid crash recovery snapshot found.");
                                return restored ? 1 : 0;
                            })
                        )
                        .then(ClientCommandManager.literal("clear")
                            .executes(ctx -> {
                                com.voidclient.integration.IntegrationManager.getInstance().clearCrashRecovery();
                                sendMessage("Crash recovery cleared.");
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("waypoint")
                        .then(ClientCommandManager.literal("here")
                            .executes(ctx -> {
                                com.voidclient.visual.render.WaypointManager.getInstance().addHere(null);
                                sendMessage("Waypoint added at your position");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("list")
                            .executes(ctx -> {
                                var pts = com.voidclient.visual.render.WaypointManager.getInstance().list();
                                if (pts.isEmpty()) { sendMessage("No waypoints"); return 1; }
                                for (var w : pts) {
                                    sendMessage(String.format("\u00a7b%s\u00a77 @ %.0f %.0f %.0f",
                                        w.name, w.x, w.y, w.z));
                                }
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("clear")
                            .executes(ctx -> {
                                com.voidclient.visual.render.WaypointManager.getInstance().clear();
                                sendMessage("Waypoints cleared");
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("selftest")
                        .executes(ctx -> {
                            sendMessage("§a[SelfTest] Starting comprehensive automated test suite...");
                            com.voidclient.VoidClientMod.LOGGER.info("[SelfTest] Starting comprehensive automated test suite");
                            
                            int passed = 0;
                            int failed = 0;
                            int skipped = 0;
                            java.util.List<String> results = new java.util.ArrayList<>();
                            
                            // Test 1: Module enable/disable cycle
                            // P1 TRUTH: "Auto Eat" was a phantom (always SKIP);
                            // use a real registered module.
                            try {
                                var mm = com.voidclient.module.ModuleManager.getInstance();
                                var testMod = mm.getModule("Auto Totem");
                                if (testMod != null) {
                                    testMod.enable();
                                    if (!testMod.isEnabled()) throw new Exception("Auto Totem enable failed");
                                    testMod.disable();
                                    if (testMod.isEnabled()) throw new Exception("Auto Totem disable failed");
                                    results.add("§a[PASS] Module enable/disable cycle");
                                    passed++;
                                } else {
                                    results.add("§e[SKIP] Module enable/disable (Auto Totem not found)");
                                    skipped++;
                                }
                            } catch (Exception e) {
                                results.add("§c[FAIL] Module enable/disable: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 2: State machine transitions
                            try {
                                var sm = com.voidclient.ai.ModuleStateMachine.getInstance();
                                var miningSM = sm.getStateMachine("mining");
                                if (miningSM != null) {
                                    String next = miningSM.getNextState("IDLE", "startMining", java.util.Map.of("hasTarget", true));
                                    if (!"SCANNING".equals(next)) throw new Exception("Expected SCANNING, got " + next);
                                    results.add("§a[PASS] State machine transitions");
                                    passed++;
                                } else {
                                    results.add("§e[SKIP] State machine (mining not found)");
                                    skipped++;
                                }
                            } catch (Exception e) {
                                results.add("§c[FAIL] State machine: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 3: PathFinder basic
                            try {
                                var mc = net.minecraft.client.MinecraftClient.getInstance();
                                var player = mc.player;
                                if (player != null && mc.world != null) {
                                    var pf = com.voidclient.core.PathFinder.getInstance();
                                    var start = player.getBlockPos().up();
                                    var goal = start.add(10, 0, 0);
                                    var goalSafe = goal;
                                    for (int y = 0; y < 5; y++) {
                                        var check = goal.down(y);
                                        var state = mc.world.getBlockState(check);
                                        if (!state.isSolidBlock(mc.world, check) && 
                                            mc.world.getBlockState(check.down()).isSolidBlock(mc.world, check.down())) {
                                            goalSafe = check;
                                            break;
                                        }
                                    }
                                    var p = pf.findPath(start, goalSafe);
                                    if (p == null || p.isEmpty()) throw new Exception("No path found");
                                    results.add("§a[PASS] PathFinder basic");
                                    passed++;
                                } else {
                                    results.add("§e[SKIP] PathFinder (no world loaded)");
                                    skipped++;
                                }
                            } catch (Exception e) {
                                results.add("§c[FAIL] PathFinder: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 4: RecipeDatabase size
                            try {
                                var rd = com.voidclient.ai.RecipeDatabase.getInstance();
                                int size = rd.size();
                                if (size < 300) throw new Exception("Size " + size + " < 300");
                                results.add("§a[PASS] RecipeDatabase size: " + size);
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] RecipeDatabase: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 5: ResourceDependencyGraph basic
                            try {
                                var rdg = com.voidclient.ai.ResourceDependencyGraph.getInstance();
                                var node = rdg.getNode("diamond");
                                results.add("§a[PASS] ResourceDependencyGraph accessible");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] ResourceDependencyGraph: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 6: GoalPlanner basic
                            try {
                                var gp = com.voidclient.ai.GoalPlanner.getInstance();
                                results.add("§a[PASS] GoalPlanner accessible");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] GoalPlanner: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 7: WorldUnderstanding basic
                            try {
                                var wu = com.voidclient.ai.WorldUnderstanding.getInstance();
                                results.add("§a[PASS] WorldUnderstanding accessible");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] WorldUnderstanding: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 8: PatternLearner basic
                            try {
                                var pl = com.voidclient.ai.PatternLearner.getInstance();
results.add("§a[PASS] PatternLearner accessible");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] PatternLearner: " + e.getMessage());
                                failed++;
                            }
                            // Test 9: AIDecisionEngine
                            try {
                                var ai = com.voidclient.ai.AIDecisionEngine.getInstance();
                                var gc = ai.getCurrentContext();
                                if (gc == null) throw new Exception("Context null");
                                results.add("§a[PASS] AIDecisionEngine context valid");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] AIDecisionEngine: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 10: ModuleManager module count
                            // P1 TRUTH: was `total < 80` with 28 real modules —
                            // a permanently-FAILing lie. The registry has 30
                            // (28 core + ESP + Structure Finder, P1 1.2).
                            try {
                                var mm = com.voidclient.module.ModuleManager.getInstance();
                                int total = mm.getModules().size();
                                int active = mm.getActiveCount();
                                if (total < 30) throw new Exception("Only " + total + " modules");
                                results.add("§a[PASS] ModuleManager: " + total + " total, " + active + " active");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] ModuleManager: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 11: Config migration
                            try {
                                var vc = com.voidclient.config.VoidConfig.getInstance();
                                if (vc.configVersion < 3) throw new Exception("Config version " + vc.configVersion);
                                results.add("§a[PASS] Config version: " + vc.configVersion);
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] Config: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 11: IntegrationManager
                            try {
                                var im = com.voidclient.integration.IntegrationManager.getInstance();
                                im.screenshotMilestone("SelfTest");
                                results.add("§a[PASS] IntegrationManager screenshot");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] IntegrationManager: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 12: RecipeDatabase content
                            try {
                                var rd = com.voidclient.ai.RecipeDatabase.getInstance();
                                boolean hasDiamondPick = rd.hasRecipe("diamond_pickaxe");
                                if (!hasDiamondPick) throw new Exception("diamond_pickaxe missing");
                                results.add("§a[PASS] RecipeDatabase has diamond_pickaxe");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] RecipeDatabase content: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 13: ModuleStateMachine
                            try {
                                var sm = com.voidclient.ai.ModuleStateMachine.getInstance();
                                var miningSM = sm.getStateMachine("mining");
                                if (miningSM != null && miningSM.getStates().size() > 5) {
                                    results.add("§a[PASS] ModuleStateMachine mining states: " + miningSM.getStates().size());
                                    passed++;
                                } else {
                                    results.add("§e[SKIP] ModuleStateMachine mining");
                                    skipped++;
                                }
                            } catch (Exception e) {
                                results.add("§c[FAIL] ModuleStateMachine: " + e.getMessage());
                                failed++;
                            }
                            
                            // Test 14: Statistics tracking
                            // P1 TRUTH: was a duplicate "Test 10" label pasted
                            // after Test 9 — renumbered.
                            try {
                                var stats = com.voidclient.stats.Statistics.getInstance();
                                long diamonds = stats.diamondsFound;
                                long blocks = stats.blocksMined;
                                results.add("§a[PASS] Statistics: " + diamonds + " diamonds, " + blocks + " blocks");
                                passed++;
                            } catch (Exception e) {
                                results.add("§c[FAIL] Statistics: " + e.getMessage());
                                failed++;
                            }

                            // P1 TRUTH (1.2): removed the four pasted duplicate
                            // blocks (old "Test 14" PathFinder-accessible copy
                            // of Test 3, "Test 15" copy of Test 4's RecipeDatabase
                            // size check, "Test 16" copy of Test 11's config
                            // check, "Test 17" copy of Test 11's IntegrationManager
                            // check) — every contract is already covered once
                            // above.

                            sendMessage("§6=== SelfTest Summary ===");
                            for (String r : results) sendMessage(r);
                            sendMessage("§aPassed: §f" + passed);
                            sendMessage("§cFailed: §f" + failed);
                            sendMessage("§eSkipped: §f" + skipped);
                            sendMessage("§7Total: §f" + (passed + failed + skipped));
                            
                            if (failed > 0) {
                                sendMessage("§c[SelfTest] FAILED - " + failed + " test(s) failed");
                                return 0;
                            } else if (passed == 0) {
                                sendMessage("§e[SelfTest] NO TESTS RUN");
                                return 0;
                            } else {
                                sendMessage("§a[SelfTest] ALL " + passed + " TESTS PASSED" + (skipped > 0 ? " (" + skipped + " skipped)" : ""));
                                return 1;
                            }
                        })
                    )
                    .then(ClientCommandManager.literal("start")
                        .then(ClientCommandManager.argument("module", StringArgumentType.greedyString())
                            .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                ModuleManager.getInstance().getModuleNames(), builder))
                            .executes(ctx -> {
                                String moduleName = StringArgumentType.getString(ctx, "module");
                                return startModule(moduleName) ? 1 : 0;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("stop")
                        .executes(ctx -> {
                            // OBSIDIAN_HAND Wave 7 (BEACON): confirm before
                            // disabling every module. Honours
                            // SafetyConfig.requireConfirmation (default true
                            // on servers, false in singleplayer — see the
                            // helper below).
                            requestConfirmation(
                                "Stop ALL modules?",
                                () -> {
                                    ModuleSmokeTestRunner.getInstance().cancel();
                                    ModuleManager.getInstance().stopAll();
                                    sendMessage("All modules stopped");
                                });
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("pause")
                        .executes(ctx -> { ModuleManager.getInstance().pauseAll(); sendMessage("All modules paused"); return 1; })
                    )
                    .then(ClientCommandManager.literal("resume")
                        .executes(ctx -> { ModuleManager.getInstance().resumeAll(); sendMessage("All modules resumed"); return 1; })
                    )
                    .then(ClientCommandManager.literal("list")
                        .executes(ctx -> { listModules(""); return 1; })
                        .then(ClientCommandManager.argument("query", StringArgumentType.greedyString())
                            .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                ModuleManager.getInstance().getModuleNames(), builder))
                            .executes(ctx -> {
                                listModules(StringArgumentType.getString(ctx, "query"));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("status")
                        .executes(ctx -> { showStatus(); return 1; })
                    )
                    .then(ClientCommandManager.literal("ai")
                        .then(ClientCommandManager.literal("on")
                            .executes(ctx -> {
                                com.voidclient.ai.AiOrchestrator.getInstance().setEnabled(true);
                                sendMessage("AI orchestrator enabled");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("off")
                            .executes(ctx -> {
                                com.voidclient.ai.AiOrchestrator.getInstance().setEnabled(false);
                                sendMessage("AI orchestrator disabled");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("ask")
                            .then(ClientCommandManager.argument("message", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String msg = StringArgumentType.getString(ctx, "message");
                                    com.voidclient.ai.AiOrchestrator.getInstance().onChatMessage(msg);
                                    sendMessage("Sent to AI: " + msg);
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("status")
                            .executes(ctx -> {
                                var orch = com.voidclient.ai.AiOrchestrator.getInstance();
                                sendMessage("AI " + (orch.isEnabled() ? "enabled" : "disabled")
                                    + " | state: " + orch.getCurrentState()
                                    + " | model: " + orch.getModel());
                                sendMessage("Schematics loaded: " + com.voidclient.ai.SchematicLibrary.getInstance().getCount());
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("cancel")
                            .executes(ctx -> {
                                com.voidclient.ai.AiOrchestrator.getInstance().cancel();
                                sendMessage("AI task cancelled.");
                                return 1;
                            })
                        )
                        // ARTISAN F4 (CIRCUIT): the model-quality tier table —
                        // which redstone capabilities the current model unlocks
                        // and why (user decision 2).
                        .then(ClientCommandManager.literal("capability")
                            .executes(ctx -> {
                                for (String line : com.voidclient.ai.ModelQualityGate
                                        .capabilityReport().split("\n")) {
                                    sendMessage(line);
                                }
                                return 1;
                            })
                        )
                        // ARTISAN F3 (ORNAMENT): the detail slider.
                        // tell = narrate only; suggest = confirm + place;
                        // auto = place lanterns directly (structural rules
                        // always narrate).
                        .then(ClientCommandManager.literal("detail")
                            .executes(ctx -> {
                                var cfg = com.voidclient.config.VoidConfig.getInstance();
                                String lvl = cfg.visuals.detailLevelEnum().name();
                                sendMessage("AI detail level: " + lvl.toLowerCase()
                                    + " — tell (narrate) | suggest (confirm + place) | auto (place lanterns).");
                                return 1;
                            })
                            .then(ClientCommandManager.argument("level", StringArgumentType.word())
                                .executes(ctx -> {
                                    String raw = StringArgumentType.getString(ctx, "level");
                                    var cfg = com.voidclient.config.VoidConfig.getInstance();
                                    int v = switch (raw.toLowerCase(java.util.Locale.ROOT)) {
                                        case "tell", "0" -> 0;
                                        case "suggest", "1" -> 1;
                                        case "auto", "2" -> 2;
                                        default -> -1;
                                    };
                                    if (v < 0) {
                                        sendError("Unknown detail level '" + raw + "' — tell | suggest | auto.");
                                        return 0;
                                    }
                                    cfg.visuals.detailLevel = v;
                                    cfg.saveDebounced();
                                    sendMessage("AI detail level -> "
                                        + cfg.visuals.detailLevelEnum().name().toLowerCase());
                                    return 1;
                                })
                            )
                        )
                        // ARTISAN F2 (LIBRARY): installable knowledge databases
                    // for other mods. list/info/enable/disable/reload +
                    // the auto-generator + VK- share codes.
                    .then(ClientCommandManager.literal("knowledge")
                        .executes(ctx -> {
                            var all = com.voidclient.knowledge.KnowledgeLibrary.all();
                            if (all.isEmpty()) {
                                sendMessage("§7No knowledge packs. Generate one: /voidfall knowledge generate <mod>");
                                return 1;
                            }
                            sendMessage("§6=== Knowledge packs (" + all.size() + ") ===");
                            for (var p : all.values()) {
                                sendMessage((p.enabled ? "§a[on] " : "§8[off] ")
                                    + "§f" + p.id + " §7(" + p.entries.size() + " entries"
                                    + (p.enabled ? "" : ", draft") + ")");
                            }
                            sendMessage("§7/voidfall knowledge info <id> · enable|disable <id> · generate <mod>");
                            return 1;
                        })
                        .then(ClientCommandManager.literal("info")
                            .then(ClientCommandManager.argument("id", StringArgumentType.word())
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "id");
                                    var p = com.voidclient.knowledge.KnowledgeLibrary.all().get(id);
                                    if (p == null) { sendError("No pack '" + id + "'."); return 0; }
                                    sendMessage("§6=== " + p.name + " (" + p.entries.size() + ") ===");
                                    int shown = 0;
                                    for (var e : p.entries.entrySet()) {
                                        if (shown++ >= 10) { sendMessage("§8… more in the pack file."); break; }
                                        sendMessage("§f" + e.getKey() + " §7" + e.getValue().facts);
                                    }
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("enable")
                            .then(ClientCommandManager.argument("id", StringArgumentType.word())
                                .executes(ctx -> {
                                    String err = com.voidclient.knowledge.KnowledgeLibrary.setEnabled(
                                        StringArgumentType.getString(ctx, "id"), true);
                                    if (err != null) { sendError(err); return 0; }
                                    sendMessage("Knowledge pack enabled — its section joins the next AI prompt.");
                                    playFeatureSuccess();
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("disable")
                            .then(ClientCommandManager.argument("id", StringArgumentType.word())
                                .executes(ctx -> {
                                    String err = com.voidclient.knowledge.KnowledgeLibrary.setEnabled(
                                        StringArgumentType.getString(ctx, "id"), false);
                                    if (err != null) { sendError(err); return 0; }
                                    sendMessage("Knowledge pack disabled.");
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("reload")
                            .executes(ctx -> {
                                com.voidclient.knowledge.KnowledgeLibrary.invalidate();
                                sendMessage("Knowledge packs reloaded: "
                                    + com.voidclient.knowledge.KnowledgeLibrary.all().size() + " found.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("generate")
                            .then(ClientCommandManager.argument("mod", StringArgumentType.word())
                                .executes(ctx -> {
                                    String mod = StringArgumentType.getString(ctx, "mod");
                                    String err = com.voidclient.knowledge.KnowledgePacks.generate(mod);
                                    if (err != null) { sendError(err); return 0; }
                                    sendMessage("§7Draft pack '" + com.voidclient.knowledge.KnowledgeLibrary.safeId(mod)
                                        + "' generated (disabled). Edit facts in voidclient/knowledge/, then:");
                                    sendMessage("§f/voidfall knowledge enable " + com.voidclient.knowledge.KnowledgeLibrary.safeId(mod));
                                    playFeatureSuccess();
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("export")
                            .then(ClientCommandManager.argument("id", StringArgumentType.word())
                                .executes(ctx -> {
                                    var p = com.voidclient.knowledge.KnowledgeLibrary.all().get(
                                        StringArgumentType.getString(ctx, "id"));
                                    if (p == null) { sendError("No such pack."); return 0; }
                                    String code = com.voidclient.knowledge.KnowledgePacks.exportCode(p);
                                    sendMessage("§6VK- share code for '" + p.id + "' (" + code.length() + " chars):");
                                    sendMessage("§f" + code);
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("import")
                            .then(ClientCommandManager.argument("code", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    var p = com.voidclient.knowledge.KnowledgePacks.importCode(
                                        StringArgumentType.getString(ctx, "code"));
                                    if (p == null) { sendError("Invalid VK- share code."); return 0; }
                                    String err = com.voidclient.knowledge.KnowledgePacks.save(p, false);
                                    if (err != null) { sendError(err); return 0; }
                                    sendMessage("Imported pack '" + p.id + "' (" + p.entries.size()
                                        + " entries, draft). Review then /voidfall knowledge enable " + p.id);
                                    playFeatureSuccess();
                                    return 1;
                                })
                            )
                        )
                    )
                    // ARTISAN F1 (HANDS): the autonomy gate for the
                        // generic player verbs. NONE = off (default);
                        // MANUAL = verbs one at a time; FULL = chains.
                        // Warns once on servers (user's discretion) and the
                        // cheat-module lock is structural, at every level.
                        .then(ClientCommandManager.literal("autonomy")
                            .executes(ctx -> {
                                sendMessage("AI autonomy: " + com.voidclient.ai.actions.ActionAutonomy.get()
                                    + " — none | manual | full. Generic verbs: ATTACK, USE_ITEM, "
                                    + "INTERACT, PLACE, DROP, SELECT_SLOT, LOOK, JUMP, INSPECT_AREA. "
                                    + "Cheat modules are hard-locked OFF for the AI at every level.");
                                return 1;
                            })
                            .then(ClientCommandManager.argument("level", StringArgumentType.word())
                                .executes(ctx -> {
                                    String raw = StringArgumentType.getString(ctx, "level");
                                    var level = com.voidclient.ai.actions.ActionAutonomy.parse(raw);
                                    if (level == null) {
                                        sendError("Unknown autonomy level '" + raw + "' — use none | manual | full.");
                                        return 0;
                                    }
                                    String err = com.voidclient.ai.actions.ActionAutonomy.set(level);
                                    if (err != null) {
                                        if (err.startsWith("WARN")) {
                                            sendMessage("\u00a7e" + err);
                                            sendMessage("\u00a77run /voidfall ai autonomy " + raw.toLowerCase() + " again to acknowledge.");
                                            return 1;
                                        }
                                        sendError(err);
                                        return 0;
                                    }
                                    sendMessage("AI autonomy -> " + level);
                                    return 1;
                                })
                            )
                        )
                        // Batch 3: AI diagnostic
                        .then(ClientCommandManager.literal("doctor")
                            .executes(ctx -> {
                                // GLASS_MARROW Vein 3 (HOLLOW): /voidfall doctor
                                // is now the general system health check —
                                // AI diagnostics first, then the full sweep.
                                runAiDoctor();
                                runSystemDoctor();
                                return 1;
                            })
                        )
                        // Batch 4: list installed Ollama models
                        .then(ClientCommandManager.literal("models")
                            .executes(ctx -> {
                                listAiModels();
                                return 1;
                            })
                        )
                        // Batch 4: switch active model
                        .then(ClientCommandManager.literal("use")
                            .then(ClientCommandManager.argument("model", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String model = StringArgumentType.getString(ctx, "model").trim();
                                    com.voidclient.ai.AiOrchestrator.getInstance().setModel(model);
                                    sendMessage("Switched AI model to: " + model);
                                    return 1;
                                })
                            )
                        )
                    )
                    .then(ClientCommandManager.literal("browser")
                        .then(ClientCommandManager.literal("open")
                            .executes(ctx -> {
                                var b = com.voidclient.ui.BrowserOverlay.getInstance();
                                b.open(null);
                                sendMessage("Browser opened.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("close")
                            .executes(ctx -> {
                                com.voidclient.ui.BrowserOverlay.getInstance().close();
                                sendMessage("Browser closed.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("navigate")
                            .then(ClientCommandManager.argument("target", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String target = StringArgumentType.getString(ctx, "target");
                                    var b = com.voidclient.ui.BrowserOverlay.getInstance();
                                    if (!b.isAlive()) {
                                        sendMessage("Browser is not open. Use /voidfall browser open first.");
                                        return 0;
                                    }
                                    if (b.navigateTo(target)) {
                                        sendMessage("Navigating to: " + target);
                                    } else {
                                        sendMessage("Failed to navigate to: " + target);
                                    }
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("status")
                            .executes(ctx -> {
                                var b = com.voidclient.ui.BrowserOverlay.getInstance();
                                sendMessage("Browser " + (b.isAlive() ? "alive" : "closed")
                                    + " | URL: " + (b.getCurrentUrl() != null ? b.getCurrentUrl() : "none"));
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("quality")
                            .executes(ctx -> {
                                com.voidclient.ui.BrowserOverlay.getInstance().cycleQuality();
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("blueprint")
                        // P5.2: the command its help already promised —
                        // opens the latest build replay in the scrubber.
                        .then(ClientCommandManager.literal("open")
                            .executes(ctx -> {
                                var last = com.voidclient.ai.build.BuildRecorder.last();
                                if (last == null) {
                                    sendError("No build replays yet — build something first.");
                                    return 0;
                                }
                                openReplay(last);
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("status")
                            .executes(ctx -> {
                                sendMessage("Blueprint: " + com.voidclient.ai.BlueprintPlacer.getInstance().getStats());
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("cancel")
                            .executes(ctx -> {
                                com.voidclient.ai.BlueprintPlacer.getInstance().cancel();
                                sendMessage("Blueprint cancelled.");
                                return 1;
                            })
                        )
                    )
                    // BLACK_MILK Feature 11 (WHISPER NET): LAN peer chat. UDP multicast
                    // 239.255.42.42:4242, ttl=1 (never leaves the subnet),
                    // default OFF with a first-enable warning, never started
                    // on public servers, 5 msg/sec/peer + auto-mute.
                    .then(ClientCommandManager.literal("net")
                        .executes(ctx -> {
                            MinecraftClient mc = MinecraftClient.getInstance();
                            if (mc != null) {
                                mc.execute(() -> mc.setScreen(
                                    new com.voidclient.feature.whispernet.WhisperNetScreen()));
                            }
                            return 1;
                        })
                        .then(ClientCommandManager.literal("on")
                            .executes(ctx -> {
                                String err = com.voidclient.feature.whispernet.WhisperNet.setEnabled(true, false);
                                if (err != null && err.startsWith("WARN")) {
                                    sendMessage("\u00a7e" + err);
                                    sendMessage("\u00a77run /voidfall net on again to acknowledge.");
                                    return 1;
                                }
                                if (err != null) { sendError(err); return 0; }
                                sendMessage("Whisper Net ONLINE — peers on this subnet can hear you (ttl 1).");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("off")
                            .executes(ctx -> {
                                com.voidclient.feature.whispernet.WhisperNet.setEnabled(false, true);
                                sendMessage("Whisper Net offline.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("send")
                            .then(ClientCommandManager.argument("peer", StringArgumentType.word())
                                .then(ClientCommandManager.argument("message", StringArgumentType.greedyString())
                                    .executes(ctx -> {
                                        // SILK_LACQUER Wave 1 (WIRING): multicast IS
                                        // broadcast — the peer argument is accepted for
                                        // syntax compatibility but one message reaches
                                        // every peer. Stated honestly here instead of
                                        // faking per-peer targeting.
                                        String peer = StringArgumentType.getString(ctx, "peer");
                                        String message = StringArgumentType.getString(ctx, "message");
                                        String err = com.voidclient.feature.whispernet.WhisperNet.sendChat(message);
                                        if (err != null) { sendError(err); return 0; }
                                        sendMessage("\u00a77(broadcast to all peers" + (peer != null && !peer.isBlank() ? " — " + peer + " included" : "") + ")");
                                        return 1;
                                    })
                                )
                            )
                        )
                    )
                    // BLACK_MILK Feature 10 (HERMIT): personal-instance testing.
                    // enter/exit/status — singleplayer-only per the plan's
                    // hard-disable rule (refuses on servers).
                    .then(ClientCommandManager.literal("hermit")
                        .executes(ctx -> {
                            MinecraftClient mc = MinecraftClient.getInstance();
                            if (mc != null) {
                                mc.execute(() -> mc.setScreen(
                                    new com.voidclient.feature.hermit.HermitScreen()));
                            }
                            return 1;
                        })
                        .then(ClientCommandManager.literal("enter")
                            .executes(ctx -> {
                                String err = com.voidclient.feature.hermit.HermitManager.enter();
                                if (err != null) {
                                    sendError(err);
                                    return 0;
                                }
                                sendMessage("Hermit session open — everything from here is virtual. /voidfall hermit exit restores all.");
                                playFeatureSuccess();
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("exit")
                            .executes(ctx -> {
                                sendMessage(com.voidclient.feature.hermit.HermitManager.exit());
                                playFeatureSuccess();
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("status")
                            .executes(ctx -> {
                                sendMessage(com.voidclient.feature.hermit.HermitManager.status());
                                return 1;
                            })
                        )
                    )
                    // BLACK_MILK Feature 9 (MENTOR): teaching mode. The AI describes, it
                    // never acts — a separate prompt + a separate screen, with
                    // JSON-action stripping on every reply.
                    .then(ClientCommandManager.literal("mentor")
                        .executes(ctx -> {
                            com.voidclient.ai.MentorOrchestrator.openScreen();
                            return 1;
                        })
                    )
                    // BLACK_MILK Feature 7 (CARTOGRAPHER): auto-filling biome map.
                    // show -> the map screen; export -> PNG to the game dir.
                    .then(ClientCommandManager.literal("map")
                        .then(ClientCommandManager.literal("show")
                            .executes(ctx -> {
                                MinecraftClient mc = MinecraftClient.getInstance();
                                if (mc != null) {
                                    mc.execute(() -> mc.setScreen(
                                        new com.voidclient.feature.cartographer.CartographerScreen()));
                                }
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("export")
                            .executes(ctx -> {
                                MinecraftClient mc = MinecraftClient.getInstance();
                                java.io.File dest = new java.io.File(
                                    "voidfall-map-" + System.currentTimeMillis() + ".png");
                                int px = com.voidclient.feature.cartographer.MapExporter
                                    .exportPng(com.voidclient.feature.cartographer.Cartographer.all(), dest);
                                if (px > 0) {
                                    sendMessage("Map exported: " + dest.getName()
                                        + " (" + px + " chunk pixels)");
                                    playFeatureSuccess();
                                } else {
                                    sendError("Map export failed — walk around first so chunks get sampled.");
                                }
                                return px > 0 ? 1 : 0;
                            })
                        )
                    )
                    // BLACK_MILK Feature 6 (TIME MACHINE): build replay scrubber.
                    // last (or bare) -> the most recent recording.
                    .then(ClientCommandManager.literal("replay")
                        .executes(ctx -> {
                            var r = com.voidclient.ai.build.BuildRecorder.last();
                            if (r == null) {
                                sendMessage("§7No builds recorded yet — run a blueprint first.");
                                return 0;
                            }
                            openReplay(r);
                            return 1;
                        })
                        .then(ClientCommandManager.literal("last")
                            .executes(ctx -> {
                                var r = com.voidclient.ai.build.BuildRecorder.last();
                                if (r == null) {
                                    sendMessage("§7No builds recorded yet.");
                                    return 0;
                                }
                                openReplay(r);
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("list")
                            .executes(ctx -> {
                                var all = com.voidclient.ai.build.BuildRecorder.list();
                                if (all.isEmpty()) {
                                    sendMessage("§7No builds recorded yet.");
                                    return 1;
                                }
                                sendMessage("§6=== Build replays (" + all.size() + ") ===");
                                for (var r : all) {
                                    sendMessage("§f" + r.id + " §7" + r.structure
                                        + " · " + r.totalBlocks + " blocks"
                                        + (r.fullDetail ? "" : " §8(summary)"));
                                }
                                sendMessage("§7/voidfall replay last to watch.");
                                return 1;
                            })
                        )
                    )
                    // BLACK_MILK Feature 5 (WAYFARER): stamina-aware ETA card.
                    // READ-ONLY per the plan — computes + displays, never
                    // moves the player.
                    .then(ClientCommandManager.literal("wayfarer")
                        .then(ClientCommandManager.argument("x", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                            .then(ClientCommandManager.argument("y", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                .then(ClientCommandManager.argument("z", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                    .executes(ctx -> {
                                        int x = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "x");
                                        int y = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "y");
                                        int z = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "z");
                                        MinecraftClient mc = MinecraftClient.getInstance();
                                        if (!com.voidclient.feature.wayfarer.WayfarerHud.armWithPath(mc, x, y, z)) {
                                            sendError("Wayfarer needs a live player.");
                                            return 0;
                                        }
                                        var player = mc.player;
                                        int blocks = (int) Math.sqrt(
                                            (x - player.getX()) * (x - player.getX())
                                            + (y - player.getY()) * (y - player.getY())
                                            + (z - player.getZ()) * (z - player.getZ()));
                                        var report = com.voidclient.feature.wayfarer.PathCostModel.analyzeLive(player, blocks);
                                        sendMessage("§7Wayfarer: §f" + blocks + " blocks §7-> §f"
                                            + com.voidclient.core.VoidFormat.durationCompact((long) (report.etaSeconds() * 1000)));
                                        if (report.warning() != null) {
                                            sendMessage("\u00a7e" + report.warning());
                                        }
                                        return 1;
                                    })
                                )
                            )
                        )
                        .then(ClientCommandManager.literal("off")
                            .executes(ctx -> {
                                com.voidclient.feature.wayfarer.WayfarerHud.disarm();
                                sendMessage("Wayfarer off.");
                                return 1;
                            })
                        )
                    )
                    // BLACK_MILK Feature 4 (DREAM CATCHER): AI morning summaries.
                    // last -> re-read the most recent dream; off|on -> the
                    // flavor toggle. Offline LLM falls back to the template.
                    .then(ClientCommandManager.literal("dream")
                        .executes(ctx -> {
                            var dreams = com.voidclient.feature.dreamcatcher.SleepJournal.loadDreams();
                            if (dreams.isEmpty()) {
                                sendMessage("§7No dreams recorded yet — sleep in a bed and see.");
                            } else {
                                var d = dreams.get(dreams.size() - 1);
                                sendMessage("§5Last dream (" + com.voidclient.feature.dreamcatcher.SleepJournal.dreamDate(d) + "):");
                                sendMessage("§f" + d.summary);
                            }
                            return 1;
                        })
                        .then(ClientCommandManager.literal("off")
                            .executes(ctx -> {
                                com.voidclient.VoidClientMod.setDreamFeature(false);
                                sendMessage("Dream summaries off.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("on")
                            .executes(ctx -> {
                                com.voidclient.VoidClientMod.setDreamFeature(true);
                                sendMessage("Dream summaries on — sweet dreams.");
                                return 1;
                            })
                        )
                    )
                    // BLACK_MILK Feature 3 (COMPASS): first-spawn goal assistant.
                    // Singleplayer/LAN only per the plan's single-player
                    // policy — refuses on servers.
                    .then(ClientCommandManager.literal("compass")
                        .executes(ctx -> {
                            var c = com.voidclient.feature.compass.Compass.currentGoal();
                            if (com.voidclient.core.SafetyContext.isServer()) {
                                sendError("Compass is a singleplayer/LAN feature — the void keeps its secrets on servers.");
                                return 0;
                            }
                            sendMessage("§7Compass: " + (com.voidclient.feature.compass.Compass.isActive()
                                ? "§aactive" : "§7off")
                                + (c != null ? " §7-> §f" + c.label() : ""));
                            return 1;
                        })
                        .then(ClientCommandManager.literal("on")
                            .executes(ctx -> {
                                if (com.voidclient.core.SafetyContext.isServer()) {
                                    sendError("Compass is singleplayer/LAN only.");
                                    return 0;
                                }
                                com.voidclient.feature.compass.Compass.activate();
                                sendMessage("Compass on — watch the top of the screen.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("off")
                            .executes(ctx -> {
                                com.voidclient.feature.compass.Compass.deactivate();
                                sendMessage("Compass off.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("next")
                            .executes(ctx -> {
                                var g = com.voidclient.feature.compass.Compass.currentGoal();
                                if (g == null) {
                                    sendMessage("§7No goal — run /voidfall compass on first.");
                                } else {
                                    sendMessage("§7Goal: §f" + g.label() + " §7at §f"
                                        + g.x() + ", " + g.z());
                                }
                                return 1;
                            })
                        )
                    )
                    // BLACK_MILK Feature 2 (BESTIARY): the encounter encyclopedia.
                    // open -> the screen; <name> -> a chat summary;
                    // clear -> wipe (local data only, never transmitted).
                    .then(ClientCommandManager.literal("bestiary")
                        .executes(ctx -> {
                            MinecraftClient mc = MinecraftClient.getInstance();
                            if (mc != null) {
                                mc.execute(() -> mc.setScreen(
                                    new com.voidclient.feature.bestiary.BestiaryScreen()));
                            }
                            return 1;
                        })
                        .then(ClientCommandManager.literal("clear")
                            .executes(ctx -> {
                                com.voidclient.feature.bestiary.Bestiary.clear();
                                sendMessage("Bestiary wiped.");
                                playFeatureSuccess();
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.argument("mob", StringArgumentType.word())
                            .executes(ctx -> {
                                String mob = StringArgumentType.getString(ctx, "mob").toLowerCase();
                                var all = com.voidclient.feature.bestiary.Bestiary.all();
                                var hit = all.values().stream()
                                    .filter(e -> e.name.toLowerCase().contains(mob)
                                        || e.entityClass.toLowerCase().contains(mob))
                                    .findFirst().orElse(null);
                                if (hit == null) {
                                    sendError("No bestiary entry matches '" + mob + "'.");
                                    return 0;
                                }
                                sendMessage("§6=== " + hit.name + " ===");
                                sendMessage("§7Class: §f" + hit.entityClass);
                                sendMessage("§7Encounters: §f" + hit.encounters
                                    + "  §7Kills: §f" + hit.kills);
                                sendMessage("§7Biome: §f" + hit.biome);
                                sendMessage("§7Last seen: §f" + (int) hit.lastX + ", "
                                    + (int) hit.lastY + ", " + (int) hit.lastZ);
                                return 1;
                            })
                        )
                    )
                    // BLACK_MILK Feature 1 (ARCHITECT): schematic share codes.
                    // export -> VF-... base36 gzip code for the whole schematic;
                    // import -> registers it locally as a buildable custom
                    // schematic. No cloud, no files — just text.
                    .then(ClientCommandManager.literal("schematic")
                        .then(ClientCommandManager.literal("export")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                    com.voidclient.ai.SchematicLibrary.getInstance().getNamesForPrompt(), builder))
                                .executes(ctx -> {
                                    final String name = StringArgumentType.getString(ctx, "name");
                                    var lib = com.voidclient.ai.SchematicLibrary.getInstance();
                                    if (!lib.hasBlockData(name)) {
                                        sendError("No block data for '" + name + "' (metadata-only schematic can't be shared).");
                                        return 0;
                                    }
                                    String code = com.voidclient.feature.architect.SchematicCode.encode(
                                        name, lib.getBlockData(name));
                                    sendMessage("§6Share code for '" + name + "' (" + code.length() + " chars):");
                                    sendMessage("§f" + code);
                                    sendMessage("§7Send it to a friend — they run /voidfall schematic import <code>.");
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("import")
                            .then(ClientCommandManager.argument("code", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    final String rawCode = StringArgumentType.getString(ctx, "code");
                                    var decoded = com.voidclient.feature.architect.SchematicCode.decode(rawCode);
                                    if (decoded == null) {
                                        sendError("Invalid share code (malformed or truncated).");
                                        return 0;
                                    }
                                    var lib = com.voidclient.ai.SchematicLibrary.getInstance();
                                    // Name collision with an existing schematic:
                                    // suffix instead of refusing.
                                    String finalName = decoded.name();
                                    int n = 2;
                                    while (lib.findByName(finalName) != null) {
                                        finalName = decoded.name() + "_" + n++;
                                    }
                                    if (!lib.registerCustom(finalName, decoded.entries())) {
                                        sendError("Failed to register imported schematic.");
                                        return 0;
                                    }
                                    sendMessage("Imported schematic '" + finalName + "' ("
                                        + decoded.entries().size() + " blocks). Build it with:");
                                    sendMessage("§f/voidfall blueprint " + finalName);
                                    playFeatureSuccess();
                                    return 1;
                                })
                            )
                        )
                    )
                    .then(ClientCommandManager.literal("wand")
                        .executes(ctx -> {
                            // P3.4 (HANDS): the real selection wand — a named
                            // wooden hoe (vanilla's region-tool convention).
                            // OBSIDIAN_HAND Wave 7 (BEACON): confirm before
                            // spawning an item on servers.
                            requestConfirmation(
                                "Spawn Voidfall Wand in inventory?",
                                () -> {
                                    MinecraftClient client = MinecraftClient.getInstance();
                                    if (client.player != null) {
                                        ItemStack wandStack = new ItemStack(Items.WOODEN_HOE);
                                        wandStack.set(DataComponentTypes.CUSTOM_NAME, Text.of("§5§l[§dVOIDFALL§5§l] §dWand"));
                                        client.player.getInventory().offerOrDrop(wandStack);
                                        sendMessage("Voidfall Wand given! Hold it, left-click = corner A, right-click = corner B.");
                                    }
                                });
                            return 1;
                        })
                        // P3.4: manual corner set + status + clear + copy.
                        .then(ClientCommandManager.literal("status")
                            .executes(ctx -> {
                                sendMessage(com.voidclient.build.WandSelection.getInstance().describe());
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("clear")
                            .executes(ctx -> {
                                com.voidclient.build.WandSelection.getInstance().clear();
                                sendMessage("Wand selection cleared.");
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("copy")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    // P3.4: CopyPaste the region into the
                                    // SchematicLibrary as a buildable custom
                                    // schematic (dead 98 LOC — now live).
                                    final String name = StringArgumentType.getString(ctx, "name");
                                    var sel = com.voidclient.build.WandSelection.getInstance();
                                    if (!sel.hasSelection()) {
                                        sendError("No wand selection — hold the wand and click two corners (or /voidfall wand pos1|pos2 x y z).");
                                        return 0;
                                    }
                                    var cp = com.voidclient.build.CopyPaste.getInstance();
                                    if (!cp.copy(sel)) {
                                        sendError("Copy failed (no world?).");
                                        return 0;
                                    }
                                    var lib = com.voidclient.ai.SchematicLibrary.getInstance();
                                    String finalName = name;
                                    int n = 2;
                                    while (lib.findByName(finalName) != null) finalName = name + "_" + n++;
                                    // Export: CopyPaste blocks -> SchematicLibrary entries.
                                    java.util.List<com.voidclient.ai.SchematicLibrary.BlockEntry> entries = new java.util.ArrayList<>();
                                    var min = sel.getMinCorner();
                                    for (var pos : cp.getPastePositions(min)) {
                                        var rel = pos.subtract(min);
                                        var state = MinecraftClient.getInstance().world.getBlockState(pos);
                                        entries.add(new com.voidclient.ai.SchematicLibrary.BlockEntry(
                                            rel.getX(), rel.getY(), rel.getZ(),
                                            net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).toString()));
                                    }
                                    if (entries.isEmpty() || !lib.registerCustom(finalName, entries)) {
                                        sendError("Copy produced no blocks or registration failed.");
                                        return 0;
                                    }
                                    sendMessage("Copied " + entries.size() + " blocks to schematic '" + finalName
                                        + "' — build it with /voidfall blueprint " + finalName
                                        + " or ask the AI to BUILD_STRUCTURE " + finalName + ".");
                                    playFeatureSuccess();
                                    return 1;
                                })
                            )
                        )
                    )
                    // P3.5 (HANDS): the honest swarm — named background
                    // goals sharing the one action executor. No simulation.
                    .then(ClientCommandManager.literal("swarm")
                        .then(ClientCommandManager.literal("add")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                .then(ClientCommandManager.argument("goal", StringArgumentType.greedyString())
                                    .executes(ctx -> {
                                        String name = StringArgumentType.getString(ctx, "name");
                                        String goal = StringArgumentType.getString(ctx, "goal");
                                        var coord = com.voidclient.ai.SwarmCoordinator.getInstance();
                                        if (!coord.isEnabled()) {
                                            // Swarm is opt-in; enable on first add.
                                            try {
                                                var config = com.voidclient.config.VoidConfig.getInstance();
                                                config.swarmEnabled = true;
                                                config.save();
                                                coord.initialize();
                                            } catch (Exception e) {
                                                sendError("Could not enable swarm: " + e.getMessage());
                                                return 0;
                                            }
                                        }
                                        int id = coord.spawnNamedGoal(name, goal);
                                        if (id > 0) {
                                            sendMessage("Swarm goal '" + name + "' added (bot #" + id + "): " + goal);
                                            playFeatureSuccess();
                                            return 1;
                                        }
                                        sendError("Could not add goal (max " + coord.getMaxBots() + " reached?).");
                                        return 0;
                                    })
                                )
                            )
                        )
                        .then(ClientCommandManager.literal("list")
                            .executes(ctx -> {
                                var coord = com.voidclient.ai.SwarmCoordinator.getInstance();
                                var all = coord.getAllBots();
                                if (all.isEmpty()) {
                                    sendMessage("No swarm goals. Add one: /voidfall swarm add miner-1 64 iron");
                                    return 1;
                                }
                                sendMessage("§6=== Swarm goals (" + all.size() + "/" + coord.getMaxBots() + ") ===");
                                for (var bot : all) {
                                    String step = bot.getCurrentPlan() != null
                                        ? (bot.getCurrentStepIndex() + 1) + "/" + bot.getCurrentPlan().steps.size()
                                        : "-";
                                    sendMessage("§f" + com.voidclient.ai.SwarmCoordinator.botName(bot)
                                        + "§7: " + bot.getCurrentGoal() + " §8[" + step + "]");
                                }
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("remove")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    var coord = com.voidclient.ai.SwarmCoordinator.getInstance();
                                    for (var bot : coord.getAllBots()) {
                                        if (com.voidclient.ai.SwarmCoordinator.botName(bot).equalsIgnoreCase(name)
                                            || String.valueOf(bot.getId()).equals(name)) {
                                            coord.despawnBot(bot.getId());
                                            sendMessage("Removed swarm goal '" + name + "'.");
                                            return 1;
                                        }
                                    }
                                    sendError("No swarm goal named '" + name + "'.");
                                    return 0;
                                })
                            )
                        )
                    )
                    // ==================== 6.0.0: COMBAT PROVING GROUND ====================
                    // /voidfall combattest — the APEX test rig. HARD GATED:
                    // singleplayer + creative + operator only (it spawns
                    // and kills test entities). Refuses everywhere else.
                    .then(ClientCommandManager.literal("combattest")
                        .executes(ctx -> {
                            var pg = com.voidclient.quality.CombatProvingGround.getInstance();
                            boolean ok = pg.start();
                            return ok ? 1 : 0;
                        })
                    )
                    // ==================== 6.0.0: THE APEX PRESET ====================
                    // Everything on, all power 5, the full stack.
                    .then(ClientCommandManager.literal("apex")
                        .executes(ctx -> {
                            requestConfirmation(
                                "Enable APEX? (all combat on, power 5, Timer combat-sync)",
                                () -> {
                                    ModuleManager mm = ModuleManager.getInstance();
                                    String[] apexSet = {
                                        "Kill Aura", "Critical Hits", "Auto Totem", "Auto Heal",
                                        "Auto Eat", "No Knockback", "Velocity", "Auto Block",
                                        "Reach", "Auto Crystal", "No Fall"
                                    };
                                    int count = 0;
                                    for (String name : apexSet) {
                                        var m = mm.getModule(name);
                                        if (m == null) continue;
                                        m.setPowerLevel(5);
                                        com.voidclient.config.VoidConfig.getInstance()
                                            .setModulePowerLevel(name, 5);
                                        if (!m.isEnabled()) m.enable();
                                        count++;
                                    }
                                    var cfg = com.voidclient.config.VoidConfig.getInstance();
                                    if (cfg.combatGuard != null) {
                                        cfg.combatGuard.enabled = true;
                                        cfg.combatGuard.powerSurge = true;
                                    }
                                    var timer = mm.getModule("Timer");
                                    if (timer != null && !timer.isEnabled()) timer.enable();
                                    sendMessage("\u00a7fAPEX \u00a77engaged — " + count
                                        + " modules at power 5. CombatGuard + Timer sync live.");
                                    playFeatureSuccess();
                                });
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("toggle")
                        .then(ClientCommandManager.argument("module", StringArgumentType.greedyString())
                            .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                ModuleManager.getInstance().getModuleNames(), builder))
                            .executes(ctx -> {
                                String moduleName = StringArgumentType.getString(ctx, "module");
                                Module module = ModuleManager.getInstance().getModule(moduleName);
                                if (module != null) {
                                    module.toggle();
                                    sendMessage(module.getName() + " " + (module.isEnabled() ? "enabled" : "disabled"));
                                } else {
                                    sendError("Module not found: " + moduleName);
                                }
                                return 1;
                            })
                        )
                    )
                    // ==================== 5.1.0 VOIDFORGE: POWER ====================
                    // /voidfall power <module> <0-5> — the dial that scales real
                    // module strength (APS, range, targets, reaction speed).
                    // /voidfall power all <0-5> sets every module at once.
                    .then(ClientCommandManager.literal("power")
                        .then(ClientCommandManager.argument("module", StringArgumentType.string())
                            .suggests((ctx, builder) -> CommandSource.suggestMatching(
                                java.util.stream.Stream.concat(
                                    ModuleManager.getInstance().getModuleNames().stream(),
                                    java.util.stream.Stream.of("all")).toList(), builder))
                            .then(ClientCommandManager.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 5))
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "module");
                                    int level = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "level");
                                    if (name.equalsIgnoreCase("all")) {
                                        for (Module m : ModuleManager.getInstance().getModules()) {
                                            m.setPowerLevel(level);
                                            com.voidclient.config.VoidConfig.getInstance()
                                                .setModulePowerLevel(m.getName(), level);
                                        }
                                        sendMessage("\u00a7fPOWER \u00a77all modules \u2192 \u00a7f" + level
                                            + (level >= 5 ? " \u00a7e(godlike)" : level == 0 ? " \u00a78(dormant)" : ""));
                                        playFeatureSuccess();
                                        return 1;
                                    }
                                    Module module = ModuleManager.getInstance().getModule(name);
                                    if (module == null) {
                                        sendError("Module not found: " + name);
                                        return 0;
                                    }
                                    module.setPowerLevel(level);
                                    com.voidclient.config.VoidConfig.getInstance()
                                        .setModulePowerLevel(module.getName(), level);
                                    int eff = module.getEffectivePowerLevel();
                                    sendMessage("\u00a7fPOWER \u00a77" + module.getName() + " \u2192 \u00a7f" + level
                                        + (eff < level ? " \u00a78(anti-detection caps at " + eff + ")" : "")
                                        + (level >= 5 ? " \u00a7e(godlike)" : ""));
                                    playFeatureSuccess();
                                    return 1;
                                })
                            )
                        )
                        .executes(ctx -> {
                            // Bare /voidfall power: dump every module's level.
                            sendMessage("\u00a7lPOWER LEVELS");
                            for (Module m : ModuleManager.getInstance().getModules()) {
                                int p = m.getPowerLevel();
                                int eff = m.getEffectivePowerLevel();
                                String bar = "\u00a7f" + "■".repeat(Math.max(0, eff)) + "\u00a78" + "■".repeat(5 - eff);
                                sendMessage("  " + m.getName() + " \u00a77" + bar
                                    + (eff < p ? " \u00a78(" + p + " capped)" : ""));
                            }
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("hotkey")
                        .then(ClientCommandManager.argument("module", StringArgumentType.string())
                            .then(ClientCommandManager.argument("key", StringArgumentType.word())
                                .executes(ctx -> {
                                    String moduleName = StringArgumentType.getString(ctx, "module");
                                    String keyName = StringArgumentType.getString(ctx, "key");
                                    
                                    Module module = ModuleManager.getInstance().getModule(moduleName);
                                    if (module == null) {
                                        sendError("Module not found: " + moduleName);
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
                                    sendError("Module not found: " + moduleName);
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
        if (module == null) {
            sendError("Module not found: " + name);
            return false;
        }
        // OBSIDIAN_HAND Wave 7 (BEACON): confirm before enabling a module in
        // the "destructive" set on servers. The set is small and intentionally
        // conservative — better to nag for harmless modules than miss a real
        // anti-cheat flag.
        if (isDestructive(module.getName())) {
            final Module m = module;
            requestConfirmation(
                "Enable " + m.getName() + "? (destructive on servers)",
                () -> {
                    m.enable();
                    sendMessage("Started: " + m.getName());
                });
            return true;
        }
        module.enable();
        sendMessage("Started: " + module.getName());
        return true;
    }

    /**
     * OBSIDIAN_HAND Wave 7 (BEACON): the set of modules whose enable action
     * warrants a confirmation prompt. Conservative — better to nag too often
     * than miss a real anti-cheat surface.
     *
     * <p>P1 TRUTH (1.2): dead aliases ({@code killauralegit},
     * {@code antiknockback}) removed, and matching now goes through
     * {@link ModuleManager#normalizeModuleName} — the old
     * {@code name.toLowerCase()} compare never matched "Kill Aura" against
     * "killaura", so the whole set was inert.</p>
     */
    private static final java.util.Set<String> DESTRUCTIVE_MODULES = java.util.Set.of(
        "killaura", "autocrystal", "nuker", "packetmine", "reach",
        "velocity", "noknockback", "fly", "phase"
    );

    private static boolean isDestructive(String moduleName) {
        if (moduleName == null) return false;
        return DESTRUCTIVE_MODULES.contains(ModuleManager.normalizeModuleName(moduleName));
    }

    private static boolean stopModule(String name) {
        Module module = ModuleManager.getInstance().getModule(name);
        if (module == null) {
            sendError("Module not found: " + name);
            return false;
        }
        module.disable();
        sendMessage("Stopped: " + module.getName());
        return true;
    }

    private static boolean toggleNamedModule(String name) {
        Module module = ModuleManager.getInstance().getModule(name);
        if (module == null) {
            sendError("Module not found: " + name);
            return false;
        }
        module.toggle();
        sendMessage(module.getName() + " " + (module.isEnabled() ? "enabled" : "disabled"));
        return true;
    }

    private static void listModules(String query) {
        ModuleManager manager = ModuleManager.getInstance();
        var matches = manager.findModules(query);
        sendMessage("=== MODULES " + (query == null || query.isBlank() ? "" : "· " + query) + " ===");
        sendMessage(matches.size() + "/" + manager.getModules().size() + " visible · " + manager.getActiveCount() + " active");
        for (Module module : matches) {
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
        // GLASS_MARROW Vein 7 (WELD): render the REAL command tree from the
        // captured dispatcher. The old hand-list drifted (missing `ai`,
        // `browser`, `tour`, `help`… while listing aliases that no longer
        // exist). Fallback to the static list only when introspection is
        // unavailable (dispatcher not yet captured — e.g. help called
        // before register).
        List<String> lines;
        try {
            lines = com.voidclient.core.CommandIntrospector.renderChatLines(activeDispatcher);
        } catch (Throwable introspectionFailed) {
            lines = null;
        }
        if (lines != null && !lines.isEmpty()) {
            sendMessage("=== VOIDFALL CLIENT HELP ===");
            for (String line : lines) {
                sendMessage(line);
            }
            return;
        }
        // Fallback: legacy static list (dispatcher unavailable).
        sendMessage("=== VOIDFALL CLIENT HELP ===");
        sendMessage("/voidfall - Open UI");
        sendMessage("/voidfall start <module> - Start module");
        sendMessage("/voidfall stop - Stop all modules");
        sendMessage("/voidfall pause - Pause all modules");
        sendMessage("/voidfall resume - Resume all modules");
        sendMessage("/voidfall list|modules [query] - Search/list modules");
        sendMessage("/voidfall status - Show status");
        sendMessage("/voidfall wand - Get Voidfall Wand");
        sendMessage("/voidfall toggle <module> - Toggle module");
        sendMessage("/voidfall enable <module> - Enable a module");
        sendMessage("/voidfall disable <module> - Disable a module");
        sendMessage("/voidfall killaura | blink | autobridge - Toggle quick aliases");
        sendMessage("/voidfall hotkey <module> <key> - Bind module hotkey");
        sendMessage("/voidfall unbind <module> - Remove module hotkey");
        sendMessage("/voidfall hud - Open draggable HUD editor");
        sendMessage("/voidfall chain <template> - Start task chain");
        sendMessage("/voidfall trigger add <name> <condition> <action> <cooldownMs> - Add conditional trigger");
        sendMessage("/voidfall trigger remove <name> - Remove trigger");
        sendMessage("/voidfall trigger list - List triggers");
        sendMessage("/voidfall blueprint - Open blueprint builder (preview, rotate, build)");
        sendMessage("/voidfall preset <name> - Apply preset (pvp, mining, farm)");
        sendMessage("/voidfall quality - Run quality gates");
        sendMessage("/voidfall moduletest [ticks] - Smoke-test every module and write a JSON report");
        sendMessage("/voidfall recovery restore|clear - Restore or discard the last unclean-exit snapshot");
        sendMessage("/voidfall selftest - Run automated self-test");
    }

    private static void sendMessage(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.of("[Void] " + message), false);
        }
    }

    /** OBSIDIAN_HAND Wave 3 (ECHO): error variant — red text + low blip. */
    private static void sendError(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.of("\u00a7c[Void] " + message), false);
        }
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playCommandError();
        } catch (Exception ignored) {}
    }

    /** OBSIDIAN_HAND Wave 3 (ECHO): success blip — call after a subcommand
     *  completes a meaningful action. Use sparingly; not every command. */
    private static void playCommandSuccess() {
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playCommandSuccess();
        } catch (Exception ignored) {}
    }

    /** SILK_LACQUER Wave 3 (VOICE): the ECHO success pairing for the
     *  BLACK_MILK feature commands that previously completed silently. */
    private static void playFeatureSuccess() {
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playCommandSuccess();
        } catch (Exception ignored) {}
    }

    /** BLACK_MILK 6 (TIME MACHINE): open a replay in the scrubber screen. */
    private static void openReplay(com.voidclient.ai.build.BuildRecorder.Replay r) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        playFeatureSuccess();
        mc.execute(() -> mc.setScreen(new com.voidclient.ui.buildreplay.BuildReplayScreen(r)));
    }

    /**
     * OBSIDIAN_HAND Wave 7 (BEACON): run an action after confirming with the
     * user, unless we're in singleplayer (where {@code requireConfirmation}
     * defaults to false) or the user has previously checked "don't ask
     * again". Server play always asks.
     */
    private static void requestConfirmation(String message, Runnable onYes) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            // No client → can't show UI; just run the action. Caller is in a
            // headless context and confirmation is impossible.
            onYes.run();
            return;
        }
        // Determine whether confirmation is required for THIS world:
        // singleplayer defaults to no-confirm; servers always confirm.
        // The user can still flip the global toggle in SafetyConfig.
        var cfg = com.voidclient.config.VoidConfig.getInstance();
        boolean isSingleplayer = client.isInSingleplayer();
        boolean require = cfg == null || cfg.safety == null
            ? !isSingleplayer
            : cfg.safety.requireConfirmation && !isSingleplayer;
        if (!require) {
            onYes.run();
            return;
        }
        // Reversible on servers too (you can re-enable modules). The
        // destructive actions below pass irreversible=true so the modal
        // shows the auto-NO countdown.
        com.voidclient.ui.ConfirmOverlay.request(client, message, onYes, false);
    }

    /** Same as {@link #requestConfirmation(String, Runnable)} but irreversible. */
    private static void requestIrreversibleConfirmation(String message, Runnable onYes) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) { onYes.run(); return; }
        com.voidclient.ui.ConfirmOverlay.request(client, message, onYes, true);
    }

    /**
     * OBSIDIAN_HAND Wave 8 (EMBER): easter-egg gate. All egg commands are
     * singleplayer-only per the plan's anti-cheat risk note — on servers they
     * refuse with a friendly message instead of running. Returns true when
     * the command was blocked.
     */
    private static boolean requireSingleplayer(String what) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.isInSingleplayer()) return false;
        sendMessage("\u00a77'" + what + "' is a singleplayer easter egg — the void keeps its secrets on servers.");
        return true;
    }

    /** Batch 3: AI doctor — checks reachability, model loaded, prints status table. */
    private static void runAiDoctor() {
        sendMessage("§6=== AI Doctor ===");
        var orch = com.voidclient.ai.AiOrchestrator.getInstance();
        sendMessage("§7AI orchestrator: " + (orch.isEnabled() ? "§aenabled" : "§cdisabled"));
        sendMessage("§7Model: §f" + orch.getModel());
        sendMessage("§7Endpoint: §f" + orch.getEndpoint());
        sendMessage("§7GPU mode: §f" + com.voidclient.config.VoidConfig.getInstance().llmGpuMode);
        sendMessage("§7Schematics: §f" + com.voidclient.ai.SchematicLibrary.getInstance().getCount() + " loaded");
        sendMessage("§7Modules total: §f" + com.voidclient.module.ModuleManager.getInstance().getModules().size());
        sendMessage("§7Modules active: §f" + com.voidclient.module.ModuleManager.getInstance().getActiveCount());
        sendMessage("§7Last errors (recent):");
        var errs = com.voidclient.notification.NotificationManager.getInstance().getLastErrors(5);
        if (errs.isEmpty()) {
            sendMessage("§7  (none)");
        } else {
            for (String err : errs) sendMessage("§c  - " + err);
        }
        // Reachability check (async; results come back later if user keeps chat open)
        com.voidclient.ai.LLMBridge.getInstance().healthCheck().thenAccept(reachable -> {
            MinecraftClient.getInstance().execute(() -> sendMessage(
                "§7Ollama reachable: " + (reachable ? "§ayes" : "§cno")));
        });
    }

    /**
     * GLASS_MARROW Vein 3 (HOLLOW): the general system health check —
     * config validity, keybind registration, orphan module references,
     * undo-stack autosave presence, and singleplayer/server context.
     * Runs after the AI doctor in /voidfall doctor.
     */
    private static void runSystemDoctor() {
        sendMessage("§6=== System Doctor ===");
        try {
            // Config
            var cfg = com.voidclient.config.VoidConfig.getInstance();
            sendMessage("§7Config schema: §f v" + cfg.configVersion
                + (cfg.configVersion >= 5 ? " §a(current)" : " §c(outdated — will migrate on next load)"));
            sendMessage("§7Config root: §f" + (com.voidclient.core.SafetyContext.isServer()
                ? "server context (anti-detection active)"
                : "singleplayer/LAN"));
            // Keybinds
            int bound = com.voidclient.core.HotkeyManager.getInstance().getBindings().size();
            sendMessage("§7Module hotkeys bound: §f" + bound);
            // Orphan references (config entries pointing at dead modules)
            var valid = new java.util.HashSet<>(
                com.voidclient.module.ModuleManager.getInstance().getModuleNames());
            int orphans = 0;
            for (String name : cfg.moduleHotkeys.keySet()) {
                if (!valid.contains(name)) orphans++;
            }
            for (String name : cfg.getModuleSettings().keySet()) {
                if (!valid.contains(name)) orphans++;
            }
            sendMessage("§7Orphan module references: " + (orphans == 0
                ? "§a0 (clean)" : "§c" + orphans + " (will drop on next save)"));
            // Undo autosave
            int undoSize = com.voidclient.ai.BlueprintPlacer.getInstance().getUndoSize();
            sendMessage("§7Blueprint undo stack: §f" + undoSize + " entr(ies)");
            // Broken modules
            int broken = 0;
            for (var m : com.voidclient.module.ModuleManager.getInstance().getModules()) {
                if (m.wasAutoDisabledByDeps()) broken++;
            }
            sendMessage("§7Dependency-blocked modules: " + (broken == 0
                ? "§anone" : "§c" + broken + " (HUD shows a persistent warning)"));
            // Last-exit cleanliness
            boolean crashedLastTime = com.voidclient.integration.IntegrationManager
                .getInstance().hasCrashRecovery();
            sendMessage("§7Last exit: " + (crashedLastTime
                ? "§cunclean (recovery snapshot pending — /voidfall recovery restore|clear)"
                : "§aclean"));
        } catch (Exception e) {
            sendError("System doctor failed: " + e.getMessage());
        }
    }

    /** Batch 4: list installed Ollama models on the endpoint. */
    private static void listAiModels() {
        sendMessage("§7Querying " + com.voidclient.ai.AiOrchestrator.getInstance().getEndpoint() + "/api/tags ...");
        com.voidclient.ai.LLMBridge.getInstance().getInstalledModels().thenAccept(models -> {
            MinecraftClient.getInstance().execute(() -> {
                if (models.isEmpty()) {
                    sendMessage("§cNo models installed (or Ollama unreachable).");
                    return;
                }
                sendMessage("§6=== Installed Models (" + models.size() + ") ===");
                for (String m : models) sendMessage("§f  " + m);
            });
        });
    }

    /**
     * P1 TRUTH (1.2): presets rewritten against the resolver — every entry
     * is either a real registered module or a resolvable service-action
     * seed. The old presets enabled only phantom modules (silent no-ops).
     */
    private static void applyPreset(String preset) {
        ModuleManager mm = ModuleManager.getInstance();
        switch (preset.toLowerCase()) {
            case "pvp" -> {
                mm.enableModule("Auto Totem");
                mm.enableModule("Reach");
                mm.enableModule("Critical Hits");
                mm.enableModule("No Knockback");
                mm.enableModule("Velocity");
            }
            case "mining" -> {
                mm.enableModule("Auto Miner");
                mm.enableModule("Vein Miner");
                mm.enableModule("Auto Tool");
                // "Auto Smelt" + "Auto Armor" become real via the service layer:
                com.voidclient.ai.ArmorService.equipBestArmor();
            }
            case "farm", "farm afk" -> {
                mm.enableModule("Auto Tool");
                mm.enableModule("Inventory Sort");
                mm.enableModule("Auto Totem");
                // "Auto Fish" seed: cast once if rod + water; the real
                // FishService drives it (no phantom "Auto Fish" module).
                com.voidclient.ai.FishService.getInstance().startFishing();
            }
            default -> sendMessage("Unknown preset: " + preset + " (available: pvp, mining, farm)");
        }
    }
}
