package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class LLMManager {

    private static final String TAG = "[LLMManager] ";
    private static LLMManager instance;
    private final LLMBridge bridge;
    private final LLMPrompt promptBuilder;
    private final ScheduledExecutorService scheduler;
    private boolean initialized = false;
    private volatile boolean healthChecked = false;

    private LLMManager() {
        this.bridge = LLMBridge.getInstance();
        this.promptBuilder = new LLMPrompt();
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Voidfall-LLM-Manager");
            t.setDaemon(true);
            return t;
        });
    }

    public static LLMManager getInstance() {
        if (instance == null) instance = new LLMManager();
        return instance;
    }

    public void initialize() {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled) {
            VoidClientMod.LOGGER.info(TAG + "LLM disabled in config — zero overhead");
            return;
        }

        if (initialized) return;
        initialized = true;

        scheduleHealthCheck();
        VoidClientMod.LOGGER.info(TAG + "Initialized with model: " + config.llmModel + " @ " + config.llmEndpoint);
    }

    private void scheduleHealthCheck() {
        scheduler.scheduleAtFixedRate(() -> {
            if (!initialized) return;
            bridge.healthCheck().thenAccept(healthy -> {
                healthChecked = healthy;
                if (healthy) {
                    VoidClientMod.LOGGER.debug(TAG + "Health check OK");
                } else {
                    VoidClientMod.LOGGER.debug(TAG + "Health check failed (LLM offline)");
                }
            });
        }, 30, 30, TimeUnit.SECONDS);
    }

    public CompletableFuture<LLMParser.AIAction> requestDecision(AIDecisionEngine.GameContext ctx) {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled || !initialized) {
            return CompletableFuture.completedFuture(null);
        }

        String prompt = promptBuilder.buildPrompt(ctx);
        // P2.2 (ONE BRAIN): the 7-verb stream now routes through the same
        // AiCommandValidator as the 32-action orchestrator path — one
        // safety layer, not two drifting ones.
        return bridge.query(prompt)
                .thenApply(LLMParser::parse)
                .thenApply(AiCommandValidator::validate)
                .exceptionally(e -> {
                    VoidClientMod.LOGGER.debug(TAG + "Decision request failed: " + e.getMessage());
                    return null;
                });
    }

    public boolean isHealthy() {
        return healthChecked;
    }

    public void shutdown() {
        scheduler.shutdownNow();
        bridge.shutdown();
        initialized = false;
    }
}