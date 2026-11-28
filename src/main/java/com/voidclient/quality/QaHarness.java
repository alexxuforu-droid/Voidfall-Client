package com.voidclient.quality;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * P6.1 (ONE_VOID_PLAN) — the auto-QA harness.
 *
 * <p>Mod config flag {@code qa.autoTestOnLaunch: true} → on world join the
 * mod runs ITSELF: the selftest contract checks + the module smoke test
 * (both already exist as commands), then writes one consolidated
 * {@code qa-report.json} into the config dir. The launcher e2e harness
 * boots the game with the flag set, waits for this file, and parses the
 * verdict — CI tests the mod in a real game on every commit.</p>
 *
 * <p>Report covers: selftest checks, moduletest × N modules, AI smoke
 * via the offline template path (deterministic fallback — no Ollama
 * needed), and version stamps. Everything that can run headless-in-game
 * without a human.</p>
 */
public final class QaHarness {

    private static final QaHarness INSTANCE = new QaHarness();
    /** File the launcher waits for. Written once, atomically. */
    public static final String REPORT_NAME = "qa-report.json";

    /** Config key the launcher sets to arm the auto-run. */
    public static final String ARM_FILE = "qa.autoTestOnLaunch";

    private boolean ran;
    private boolean armed;
    private boolean running;
    private final List<JsonObject> selftestEntries = new ArrayList<>();
    private String selftestVerdict = "NOT_RUN";
    private String moduletestVerdict = "NOT_RUN";
    private String aiVerdict = "NOT_RUN";

    private QaHarness() {}

    public static QaHarness getInstance() {
        return INSTANCE;
    }

    /** The launcher writes this marker file next to config to arm the run. */
    private static Path armFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/" + ARM_FILE);
    }

    public static Path reportPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/" + REPORT_NAME);
    }

    /** True when the launcher armed the auto-run (marker file present). */
    public boolean isArmed() {
        if (armed) return true;
        try {
            armed = Files.exists(armFile());
        } catch (Throwable headless) {
            armed = false;
        }
        return armed;
    }

    /**
     * Call on world join (from the client tick hook). Runs once per game
     * session when armed; deletes the arm marker so a manual second boot
     * doesn't re-run unless the launcher re-arms.
     */
    public void onWorldJoin() {
        if (ran || running || !isArmed()) return;
        ran = true;
        running = true;
        try {
            Files.deleteIfExists(armFile());
        } catch (IOException ignored) {}

        VoidClientMod.LOGGER.info("[QA] autoTestOnLaunch armed — running self-QA");
        notifyPlayer("Running automated QA (selftest + moduletest)…");
        runAll();
    }

    // ---------------- the run ----------------

    void runAll() {
        long t0 = System.currentTimeMillis();

        // 1. Selftest contract checks (headless-safe mirror of /voidfall selftest)
        runSelftestChecks();

        // 2. Module smoke test — drive the existing runner synchronously?
        // The runner is tick-driven over modules; QA harness starts it and
        // this class finalizes the report when it observes completion.
        boolean moduleStarted = false;
        try {
            moduleStarted = ModuleSmokeTestRunner.getInstance().start(5);
        } catch (Throwable t) {
            moduletestVerdict = "FAIL: could not start (" + t.getClass().getSimpleName() + ")";
        }
        if (!moduleStarted && "NOT_RUN".equals(moduletestVerdict)) {
            moduletestVerdict = "SKIP: no world/player";
        }

        // 3. AI smoke — offline template path (deterministic, no Ollama):
        //    parse each action-schema shape the LLM emits and prove the
        //    dispatch validates them. Dreamcatcher's fallback pattern.
        runAiSmoke();

        long elapsed = System.currentTimeMillis() - t0;
        if (!moduleStarted) {
            finishReport(elapsed);
        } else {
            // moduletest still ticking — finishReport fires from tick()
            // when ModuleSmokeTestRunner completes.
            notifyPlayer("QA: selftest done, moduletest running…");
        }
    }

    /** Drive the QA completion from the client tick hook. */
    public void tick() {
        if (!running) return;
        if (ModuleSmokeTestRunner.getInstance().isRunning()) return;
        running = false;
        finishReport(System.currentTimeMillis());
    }

    // ---------------- 1. selftest checks ----------------

    private void runSelftestChecks() {
        selftestEntries.clear();

        // Each check mirrors a /voidfall selftest block, headless-safe.
        check("Module registry", () -> {
            int count = com.voidclient.module.ModuleManager.getInstance().getModules().size();
            if (count < 30) throw new IllegalStateException("only " + count + " modules");
            return count + " modules";
        });
        check("Module enable/disable cycle", () -> {
            var m = com.voidclient.module.ModuleManager.getInstance().getModule("Auto Totem");
            if (m == null) throw new IllegalStateException("Auto Totem missing");
            m.enable(); m.disable();
            return "cycle ok";
        });
        check("Module name resolver", () -> {
            if (!com.voidclient.core.ModuleNameResolver.isResolvable("AreaMineModule"))
                throw new IllegalStateException("AreaMineModule does not resolve");
            return "resolver ok";
        });
        check("GoalPlanner accessible", () -> {
            com.voidclient.ai.GoalPlanner.getInstance();
            return "ok";
        });
        check("AIDecisionEngine context", () -> {
            if (com.voidclient.ai.AIDecisionEngine.getInstance().getCurrentContext() == null)
                throw new IllegalStateException("context null");
            return "context valid";
        });
        check("RecipeDatabase size", () -> {
            int size = com.voidclient.ai.RecipeDatabase.getInstance().size();
            if (size < 300) throw new IllegalStateException("size " + size + " < 300");
            return size + " recipes";
        });
        check("ErrorRecovery strategies complete", () -> {
            // P1 registered farming + general; every categorizeModule output
            // must have a strategy. Probe each category by module name.
            var er = com.voidclient.ai.ErrorRecovery.getInstance();
            java.util.List<String> unstrategized = new ArrayList<>();
            for (String probe : new String[]{"mining module", "combat module", "building module",
                                             "navigation module", "farming module", "general module"}) {
                String cat = er.categorizeModule(probe);
                if (!er.hasStrategy(cat)) unstrategized.add(cat);
            }
            if (!unstrategized.isEmpty()) throw new IllegalStateException("no strategy for " + unstrategized);
            return "all 6 categories covered";
        });
        check("Config version", () -> {
            var cfg = VoidConfig.getInstance();
            if (cfg.configVersion < 3) throw new IllegalStateException("v" + cfg.configVersion);
            return "v" + cfg.configVersion;
        });

        int passed = (int) selftestEntries.stream().filter(e -> "PASS".equals(e.get("outcome").getAsString())).count();
        int failed = (int) selftestEntries.stream().filter(e -> "FAIL".equals(e.get("outcome").getAsString())).count();
        int skipped = (int) selftestEntries.stream().filter(e -> "SKIP".equals(e.get("outcome").getAsString())).count();

        selftestVerdict = failed > 0
            ? "FAIL (" + failed + " of " + selftestEntries.size() + ")"
            : "PASS (" + passed + " passed, " + skipped + " skipped)";
    }

    private int check(String name, java.util.function.Supplier<String> body) {
        JsonObject e = new JsonObject();
        e.addProperty("name", name);
        try {
            String detail = body.get();
            e.addProperty("outcome", "PASS");
            e.addProperty("detail", detail);
        } catch (Throwable t) {
            e.addProperty("outcome", "FAIL");
            e.addProperty("detail", t.getClass().getSimpleName()
                + (t.getMessage() != null ? ": " + t.getMessage() : ""));
        }
        selftestEntries.add(e);
        return 0;
    }

    // ---------------- 3. AI smoke ----------------

    private void runAiSmoke() {
        try {
            // The 32-action schema: parse + validate each shape the LLM emits.
            String[] samples = {
                "{\"action\":\"CRAFT\",\"craft_item\":\"oak_planks\",\"craft_count\":4}",
                "{\"action\":\"MINE_BLOCK\",\"mblock\":\"stone\",\"amount\":8}",
                "{\"action\":\"PATHFIND_TO\",\"target\":\"10 64 -20\"}",
                "{\"action\":\"EAT\"}",
                "{\"action\":\"ASK_CLARIFY\",\"question\":\"which pickaxe?\"}",
                "{\"action\":\"NO_OP\",\"reason\":\"unavailable\"}",
                "{\"action\":\"PLAN\",\"steps\":[{\"action\":\"EAT\"},{\"action\":\"SLEEP\"}]}",
            };
            int ok = 0;
            for (String json : samples) {
                var cmd = com.voidclient.ai.AiCommand.fromJson(json);
                if (cmd != null && cmd.isValid()) ok++;
            }
            aiVerdict = ok == samples.length
                ? "PASS (" + ok + "/" + samples.length + " action shapes validate)"
                : "FAIL (" + ok + "/" + samples.length + " action shapes validate)";
        } catch (Throwable t) {
            aiVerdict = "FAIL: " + t.getClass().getSimpleName();
        }
    }

    // ---------------- report ----------------

    private void finishReport(long elapsedMs) {
        // Pull the moduletest verdict from the runner's report file.
        String moduleSummary = "SKIP";
        try {
            Path mt = FabricLoader.getInstance().getConfigDir()
                .resolve("voidclient/module-smoke-results.json");
            if (Files.exists(mt)) {
                JsonObject mtJson = VoidConfig.GSON.fromJson(Files.readString(mt), JsonObject.class);
                if (mtJson != null && mtJson.has("results")) {
                    int pass = 0, fail = 0, nt = 0;
                    for (var el : mtJson.getAsJsonArray("results")) {
                        String o = el.getAsJsonObject().get("outcome").getAsString();
                        if ("PASS".equals(o)) pass++;
                        else if ("FAIL".equals(o)) fail++;
                        else nt++;
                    }
                    moduleSummary = fail > 0
                        ? "FAIL (" + fail + " failed / " + pass + " passed / " + nt + " not-testable)"
                        : "PASS (" + pass + " passed / " + nt + " not-testable)";
                }
            }
        } catch (Throwable ignored) {}
        moduletestVerdict = moduleSummary;

        JsonObject root = new JsonObject();
        root.addProperty("schema", "voidfall-qa-report-v1");
        root.addProperty("generatedAt", Instant.now().toString());
        root.addProperty("elapsedMs", elapsedMs);
        root.addProperty("modVersion", VoidClientMod.VERSION);
        root.addProperty("selftest", selftestVerdict);
        root.addProperty("moduletest", moduletestVerdict);
        root.addProperty("aiSmoke", aiVerdict);
        boolean allPass = selftestVerdict.startsWith("PASS")
            && moduletestVerdict.startsWith("PASS")
            && aiVerdict.startsWith("PASS");
        root.addProperty("verdict", allPass ? "PASS" : "FAIL");

        JsonArray self = new JsonArray();
        selftestEntries.forEach(self::add);
        root.add("selftestEntries", self);

        writeReport(root);
        notifyPlayer("QA report: " + root.get("verdict").getAsString()
            + " (selftest " + selftestVerdict + ", moduletest " + moduletestVerdict + ")");
        VoidClientMod.LOGGER.info("[QA] report written: " + root.get("verdict").getAsString());
    }

    private void writeReport(JsonObject root) {
        Path target = reportPath();
        Path temp = target.resolveSibling(target.getFileName() + ".part");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(temp, VoidConfig.GSON.toJson(root));
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            VoidClientMod.LOGGER.error("[QA] Could not write report " + target, error);
        }
    }

    private void notifyPlayer(String message) {
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.player != null) {
                client.player.sendMessage(Text.literal("[QA] " + message), false);
            }
        } catch (Throwable ignored) {}
    }
}
