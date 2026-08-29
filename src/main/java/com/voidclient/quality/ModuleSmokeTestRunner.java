package com.voidclient.quality;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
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
 * Runs an isolated lifecycle smoke test for every registered module.
 *
 * This deliberately does not claim anti-cheat safety. GrimAC observations still
 * belong to the local server log and must be assessed separately after the run.
 */
public final class ModuleSmokeTestRunner {

    private static final ModuleSmokeTestRunner INSTANCE = new ModuleSmokeTestRunner();
    private static final int DEFAULT_TICKS = 20;
    private static final int MAX_TICKS = 200;

    private final List<Result> results = new ArrayList<>();
    private List<Module> modules = List.of();
    private Module current;
    private int durationTicks = DEFAULT_TICKS;
    private int currentTicks;
    private int index;
    private Phase phase = Phase.IDLE;
    private long startedAt;

    private ModuleSmokeTestRunner() {}

    public static ModuleSmokeTestRunner getInstance() {
        return INSTANCE;
    }

    public boolean start(int requestedTicks) {
        if (isRunning()) return false;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return false;

        durationTicks = Math.max(1, Math.min(MAX_TICKS, requestedTicks));
        modules = new ArrayList<>(ModuleManager.getInstance().getModules());
        results.clear();
        current = null;
        currentTicks = 0;
        index = 0;
        startedAt = System.currentTimeMillis();
        phase = Phase.PREPARE;
        ModuleManager.getInstance().stopAll();
        notifyPlayer("[ModuleTest] Starting " + modules.size() + " modules; "
            + durationTicks + " ticks each");
        VoidClientMod.LOGGER.info("[ModuleTest] Starting {} modules, {} ticks each", modules.size(), durationTicks);
        return true;
    }

    public void tick() {
        if (!isRunning()) return;

        try {
            switch (phase) {
                case PREPARE -> prepareCurrent();
                case RUNNING -> tickCurrent();
                case CLEANUP -> cleanupCurrent();
                case IDLE -> { }
            }
        } catch (Throwable error) {
            String name = current == null ? "<none>" : current.getName();
            record(name, current == null ? "<none>" : current.getCategory().name(),
                "FAIL", "runner exception: " + describe(error), currentTicks);
            VoidClientMod.LOGGER.error("[ModuleTest] Runner failed for " + name, error);
            safeDisableCurrent();
            advance();
        }
    }

    public void cancel() {
        if (!isRunning()) return;
        safeDisableCurrent();
        ModuleManager.getInstance().stopAll();
        record("<cancelled>", "<runner>", "CANCELLED", "Stopped by user", currentTicks);
        finish();
    }

    public boolean isRunning() {
        return phase != Phase.IDLE;
    }

    private void prepareCurrent() {
        if (index >= modules.size()) {
            finish();
            return;
        }

        ModuleManager.getInstance().stopAll();
        current = modules.get(index);
        currentTicks = 0;
        long moduleStarted = System.nanoTime();

        try {
            current.enable();
            if (!current.isEnabled()) {
                String reason = current.hasDependencies() && !current.areDependenciesMet()
                    ? "dependency unavailable: " + current.getFailedDependencyDesc()
                    : "enable() did not leave module enabled";
                String outcome = current.hasDependencies() && !current.areDependenciesMet()
                    ? "NOT_TESTABLE" : "FAIL";
                record(current.getName(), current.getCategory().name(), outcome, reason, 0,
                    moduleStarted);
                advance();
                return;
            }
            phase = Phase.RUNNING;
        } catch (Throwable error) {
            record(current.getName(), current.getCategory().name(), "FAIL",
                "enable exception: " + describe(error), 0, moduleStarted);
            advance();
        }
    }

    private void tickCurrent() {
        if (current == null) {
            advance();
            return;
        }
        currentTicks++;

        if (!current.isEnabled()) {
            record(current.getName(), current.getCategory().name(), "FAIL",
                "module auto-disabled during smoke window; state=" + current.getState(), currentTicks);
            advance();
            return;
        }
        if ("ERROR".equalsIgnoreCase(current.getState())) {
            record(current.getName(), current.getCategory().name(), "FAIL",
                "module entered ERROR state", currentTicks);
            advance();
            return;
        }
        if (currentTicks >= durationTicks) {
            phase = Phase.CLEANUP;
        }
    }

    private void cleanupCurrent() {
        if (current == null) {
            advance();
            return;
        }
        String name = current.getName();
        String category = current.getCategory().name();
        try {
            current.disable();
            if (current.isEnabled()) {
                record(name, category, "FAIL", "disable() did not leave module disabled", currentTicks);
            } else {
                record(name, category, "PASS", "enabled, ticked, and disabled", currentTicks);
            }
        } catch (Throwable error) {
            record(name, category, "FAIL", "disable exception: " + describe(error), currentTicks);
        }
        advance();
    }

    private void advance() {
        safeDisableCurrent();
        index++;
        current = null;
        currentTicks = 0;
        phase = index >= modules.size() ? Phase.IDLE : Phase.PREPARE;
        if (phase == Phase.IDLE) finish();
    }

    private void finish() {
        if (phase == Phase.IDLE && modules.isEmpty()) return;
        safeDisableCurrent();
        ModuleManager.getInstance().stopAll();
        writeReport();

        long passed = results.stream().filter(r -> "PASS".equals(r.outcome)).count();
        long failed = results.stream().filter(r -> "FAIL".equals(r.outcome)).count();
        long notTestable = results.stream().filter(r -> "NOT_TESTABLE".equals(r.outcome)).count();
        notifyPlayer("[ModuleTest] Finished: " + passed + " passed, " + failed
            + " failed, " + notTestable + " not testable. Risk remains unassessed.");
        VoidClientMod.LOGGER.info("[ModuleTest] Finished: {} passed, {} failed, {} not testable; report={}",
            passed, failed, notTestable, reportPath());
        phase = Phase.IDLE;
        current = null;
    }

    private void record(String name, String category, String outcome, String detail, int ticks) {
        record(name, category, outcome, detail, ticks, System.nanoTime());
    }

    private void record(String name, String category, String outcome, String detail,
                        int ticks, long startedNanos) {
        results.add(new Result(name, category, outcome, detail, ticks,
            Math.max(0L, (System.nanoTime() - startedNanos) / 1_000_000L)));
        if (results.size() % 10 == 0 || "FAIL".equals(outcome) || "NOT_TESTABLE".equals(outcome)) {
            notifyPlayer("[ModuleTest] " + results.size() + "/" + modules.size()
                + " " + name + " -> " + outcome);
        }
        VoidClientMod.LOGGER.info("[ModuleTest] {} -> {} ({})", name, outcome, detail);
    }

    private void safeDisableCurrent() {
        if (current == null) return;
        try {
            if (current.isEnabled()) current.disable();
        } catch (Throwable error) {
            VoidClientMod.LOGGER.warn("[ModuleTest] Cleanup failed for " + current.getName(), error);
        }
    }

    private void notifyPlayer(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.sendMessage(Text.literal("[Void] " + message), false);
    }

    private Path reportPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/module-smoke-results.json");
    }

    private void writeReport() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", "voidfall-module-smoke-v1");
        root.addProperty("startedAt", Instant.ofEpochMilli(startedAt).toString());
        root.addProperty("finishedAt", Instant.now().toString());
        root.addProperty("durationTicks", durationTicks);
        root.addProperty("moduleCount", modules.size());
        root.addProperty("riskAssessment", "UNASSESSED - correlate with local GrimAC/server logs");

        JsonArray entries = new JsonArray();
        for (Result result : results) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", result.name);
            entry.addProperty("category", result.category);
            entry.addProperty("outcome", result.outcome);
            entry.addProperty("detail", result.detail);
            entry.addProperty("ticks", result.ticks);
            entry.addProperty("durationMs", result.durationMs);
            entries.add(entry);
        }
        root.add("results", entries);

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
            VoidClientMod.LOGGER.error("[ModuleTest] Could not write report " + target, error);
        }
    }

    private static String describe(Throwable error) {
        String message = error.getMessage();
        return error.getClass().getSimpleName() + (message == null || message.isBlank() ? "" : ": " + message);
    }

    private enum Phase { IDLE, PREPARE, RUNNING, CLEANUP }

    private record Result(String name, String category, String outcome, String detail,
                          int ticks, long durationMs) {}
}
