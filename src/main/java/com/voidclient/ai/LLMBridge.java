package com.voidclient.ai;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public class LLMBridge {

    private static final String TAG = "[LLMBridge] ";
    private static LLMBridge instance;
    private final HttpClient httpClient;
    private final ExecutorService executor;

    // Batch 5: exponential-backoff retry config
    private static final int MAX_QUERY_ATTEMPTS = 3;
    private static final long[] RETRY_BACKOFF_MS = {1000L, 2000L, 4000L};

    // P1 TRUTH (1.3): endpoint circuit breaker. 5 consecutive failures
    // (IO or HTTP>=500) open the circuit for 60s — queries fail fast
    // instead of piling 3×30s retries into a queue behind a dead Ollama.
    // Any 200 closes it again.
    private static final int BREAKER_FAILURE_THRESHOLD = 5;
    private static final long BREAKER_OPEN_MS = 60_000L;
    private final java.util.concurrent.atomic.AtomicInteger breakerFailures =
        new java.util.concurrent.atomic.AtomicInteger(0);
    private final java.util.concurrent.atomic.AtomicLong breakerOpenedAt =
        new java.util.concurrent.atomic.AtomicLong(0);
    private static final Gson GSON = new Gson();

    private boolean breakerOpen() {
        long openedAt = breakerOpenedAt.get();
        if (openedAt == 0) return false;
        if (System.currentTimeMillis() - openedAt >= BREAKER_OPEN_MS) {
            // half-open: let the next attempt through
            breakerOpenedAt.set(0);
            breakerFailures.set(0);
            return false;
        }
        return true;
    }

    private void recordBreakerFailure() {
        if (breakerFailures.incrementAndGet() >= BREAKER_FAILURE_THRESHOLD
            && breakerOpenedAt.compareAndSet(0, System.currentTimeMillis())) {
            VoidClientMod.LOGGER.warn(TAG + "circuit OPEN — failing fast for "
                + (BREAKER_OPEN_MS / 1000) + "s (endpoint unreachable)");
        }
    }

    private void recordBreakerSuccess() {
        breakerFailures.set(0);
        breakerOpenedAt.set(0);
    }

    // Batch 5: warmup cache (epoch ms of last successful ping)
    private final AtomicLong lastWarmupAt = new AtomicLong(0L);
    private static final long WARMUP_TTL_MS = 5L * 60L * 1000L;

    // P2.7 (ONE BRAIN): per-tier generation profiles — coder-class models
    // get lower temperature and more tokens; tiny models get terse output.
    // One table, used by BOTH the query path and the golden contract.
    public record GenParams(int numPredict, double temperature) {}

    public static GenParams genParamsFor(String model) {
        return switch (ModelQualityGate.tierForModel(model == null ? "" : model)) {
            case DESIGNER -> new GenParams(220, 0.2); // big models: room to plan, tight focus
            case VERIFIER  -> new GenParams(160, 0.25);
            case KNOWLEDGE -> new GenParams(100, 0.3); // small models: short + deterministic-ish
        };
    }

    /** P2.4: the current generation params (golden-contract shaped). */
    public static GenParams currentGenParams() {
        String model;
        try {
            VoidConfig c = VoidClientMod.getInstance().getConfig();
            model = c != null && c.llmModel != null ? c.llmModel : "qwen2.5:1.5b";
        } catch (Throwable headless) {
            model = "qwen2.5:1.5b";
        }
        return genParamsFor(model);
    }

    // OBSIDIAN_HAND Wave 5 (LANTERN): bound the executor queue. Rapid ticks
    // can pile up faster than Ollama answers (each query is up to 30s +
    // retries). When the queue overflows, the OLDEST pending task is
    // cancelled — that work is stale by definition — and the new task is
    // submitted. Threads = 1 (preserves Ollama-friendly single-stream
    // behaviour) + max queue = MAX_PENDING.
    private static final int MAX_PENDING = 8;
    private final ConcurrentLinkedDeque<Future<?>> inFlight = new ConcurrentLinkedDeque<>();
    /** GLASS_MARROW Vein 3 (HOLLOW): guards the rejection handler against
     *  re-entrant recursion (a retry execute() that rejects again). */
    private final java.util.concurrent.atomic.AtomicBoolean inOverflowHandler =
        new java.util.concurrent.atomic.AtomicBoolean(false);

    private LLMBridge() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        // Single worker, bounded queue with a custom RejectedExecutionHandler
        // that cancels the OLDEST pending task before re-submitting. Note:
        // we deliberately cancel only the head — newer pending requests are
        // presumably newer player intent and shouldn't be dropped together.
        this.executor = new ThreadPoolExecutor(
                1, 1,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(MAX_PENDING),
                r -> {
                    Thread t = new Thread(r, "Voidfall-LLM-Bridge");
                    t.setDaemon(true);
                    return t;
                },
                (r, exec) -> {
                    // SILK_LACQUER Wave 8 (PROOF): single worker => the FIRST
                    // tracked task is the RUNNING one (everything after it is
                    // queued). Never cancel the running task — that kills a
                    // live Ollama call. Walk from the SECOND tracked entry,
                    // cancelling the first live one found (the stalest QUEUED
                    // request). If only the running task is tracked (queue
                    // was full of untracked work), fall back to the head.
                    boolean first = true;
                    Future<?> victim = null;
                    for (Future<?> f : inFlight) {
                        if (first) { first = false; continue; } // the running one
                        if (f.isDone() || f.isCancelled()) continue;
                        victim = f;
                        break;
                    }
                    if (victim != null) {
                        victim.cancel(true);
                        // GLASS_MARROW Vein 3 (HOLLOW): tell the player the
                        // AI queue overflowed and the stalest request was
                        // dropped — silent cancellation looks like the AI
                        // ignoring them. Rate-limited to one toast per 10s.
                        notifyQueueOverflow();
                    }
                    // No queued victim (only the running task is tracked):
                    // cancel nothing — the running call finishes; the new
                    // task runs inline below. Never kill a live Ollama call.
                    // GLASS_MARROW Vein 3 (HOLLOW): the retry execute() can
                    // itself reject (cancel() does NOT remove a queued task),
                    // which would re-enter this handler and recurse forever.
                    // Guard with a re-entrance flag: on the nested rejection,
                    // run inline instead of retrying.
                    if (inOverflowHandler.get()) {
                        r.run();
                        return;
                    }
                    inOverflowHandler.set(true);
                    try {
                        exec.execute(r);
                    } catch (RejectedExecutionException retryFail) {
                        // Last resort: run inline on the caller thread.
                        r.run();
                    } finally {
                        inOverflowHandler.set(false);
                    }
                });
    }

    /**
     * GLASS_MARROW Vein 3 (HOLLOW): overflow toast, rate-limited to one
     * per 10 seconds so a burst of rejections doesn't toast-spam.
     */
    private static volatile long lastOverflowToastAt = 0L;
    private static void notifyQueueOverflow() {
        long now = System.currentTimeMillis();
        if (now - lastOverflowToastAt < 10_000L) return;
        lastOverflowToastAt = now;
        try {
            com.voidclient.notification.NotificationManager.getInstance().warning(
                "AI request queue full — dropped the oldest pending request");
        } catch (Throwable ignored) {}
    }

    /** Submit a task to the bounded executor and track it for overflow eviction. */
    private FutureTask<Void> submitTracked(Runnable body) {
        FutureTask<Void> ft = new FutureTask<>(body, null);
        inFlight.offerLast(ft);
        Future<?> f;
        while ((f = inFlight.peekFirst()) != null && f.isDone()) inFlight.pollFirst();
        try {
            executor.execute(ft);
        } catch (RejectedExecutionException ignored) {
            ft.run();
        }
        return ft;
    }

    public static LLMBridge getInstance() {
        if (instance == null) instance = new LLMBridge();
        return instance;
    }

    public CompletableFuture<String> query(String prompt) {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled) {
            return CompletableFuture.completedFuture(null);
        }

        String endpoint = config.llmEndpoint != null ? config.llmEndpoint : "http://localhost:11434";
        String model = config.llmModel != null ? config.llmModel : "qwen2.5:1.5b";

        // P2.7: per-tier generation profile (was hardcoded 100 @ 0.3).
        GenParams gen = genParamsFor(model);
        StringBuilder opts = new StringBuilder(
            "\"num_predict\":" + gen.numPredict() + ",\"temperature\":" + gen.temperature());
        // Batch 1: forward GPU layer hint if configured (cpu -> 0 layers, -1 -> all)
        int layers = config.llmGpuLayers;
        if ("cpu".equalsIgnoreCase(config.llmGpuMode)) {
            opts.append(",\"num_gpu\":0");
        } else if (layers >= 0) {
            opts.append(",\"num_gpu\":").append(layers);
        }

        String json = String.format(
                "{\"model\":\"%s\",\"prompt\":\"%s\",\"stream\":false,\"options\":{%s}}",
                escapeJson(model), escapeJson(prompt), opts);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + "/api/generate"))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        return supplyTracked(() -> {
            // P1 TRUTH (1.3): breaker — fail fast while the endpoint is
            // presumed dead instead of stacking 3×30s retries.
            if (breakerOpen()) {
                VoidClientMod.LOGGER.debug(TAG + "circuit open — skipping query");
                return null;
            }
            // Batch 5 + P1 TRUTH: retry parity — HTTP 5xx/connection
            // failures now retry with the same backoff as IO errors.
            // 4xx (bad request) is a client bug: no retry.
            for (int attempt = 0; attempt < MAX_QUERY_ATTEMPTS; attempt++) {
                try {
                    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                    if (response.statusCode() == 200) {
                        // Warmup cache busts on any successful query
                        lastWarmupAt.set(System.currentTimeMillis());
                        recordBreakerSuccess();
                        return extractResponse(response.body());
                    }
                    int code = response.statusCode();
                    if (code >= 500) {
                        recordBreakerFailure();
                        VoidClientMod.LOGGER.warn(TAG + "HTTP " + code + " (attempt " + (attempt + 1) + ")");
                        if (attempt + 1 < MAX_QUERY_ATTEMPTS) {
                            Thread.sleep(RETRY_BACKOFF_MS[attempt]);
                            continue;
                        }
                        return null;
                    }
                    // 4xx: not retryable
                    VoidClientMod.LOGGER.warn(TAG + "HTTP " + code + ": " + response.body());
                    return null;
                } catch (IOException | InterruptedException e) {
                    recordBreakerFailure();
                    if (attempt + 1 < MAX_QUERY_ATTEMPTS) {
                        try {
                            Thread.sleep(RETRY_BACKOFF_MS[attempt]);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            return null;
                        }
                    } else {
                        VoidClientMod.LOGGER.debug(TAG + "Request failed after retries: " + e.getMessage());
                        return null;
                    }
                }
            }
            return null;
        });
    }

    /** Wrap the bounded, tracked executor in a CompletableFuture-shaped API. */
    private <T> CompletableFuture<T> supplyTracked(java.util.function.Supplier<T> body) {
        CompletableFuture<T> fut = new CompletableFuture<>();
        submitTracked(() -> {
            try {
                fut.complete(body.get());
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        return fut;
    }

    public CompletableFuture<Boolean> healthCheck() {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled) {
            return CompletableFuture.completedFuture(false);
        }

        String endpoint = config.llmEndpoint != null ? config.llmEndpoint : "http://localhost:11434";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + "/api/tags"))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();

        return supplyTracked(() -> {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                return response.statusCode() == 200;
            } catch (Exception e) {
                return false;
            }
        });
    }

    /**
     * Batch 5: warmup ping. Sends a tiny prompt and caches success for
     * WARMUP_TTL_MS. The first real query after launch often takes 10s+ as
     * Ollama loads the model into VRAM; this lets us warm it eagerly.
     */
    public CompletableFuture<Boolean> warmup() {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled) {
            return CompletableFuture.completedFuture(false);
        }
        long age = System.currentTimeMillis() - lastWarmupAt.get();
        if (age < WARMUP_TTL_MS) {
            return CompletableFuture.completedFuture(true);
        }
        String endpoint = config.llmEndpoint != null ? config.llmEndpoint : "http://localhost:11434";
        String model = config.llmModel != null ? config.llmModel : "qwen2.5:1.5b";
        String json = String.format(
                "{\"model\":\"%s\",\"prompt\":\"hi\",\"stream\":false,\"options\":{\"num_predict\":1}}",
                escapeJson(model));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + "/api/generate"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return supplyTracked(() -> {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    lastWarmupAt.set(System.currentTimeMillis());
                    // OBSIDIAN_HAND Wave 3 (ECHO): warmup-done chime so the
                    // player hears that the AI is now hot in VRAM.
                    try {
                        com.voidclient.ui.sound.SoundManager.getInstance().playWarmupDone();
                    } catch (Exception ignored) {}
                    return true;
                }
            } catch (Exception ignored) {}
            return false;
        });
    }

    /** Whether the warmup cache is fresh (last successful ping < TTL). */
    public boolean isWarm() {
        return System.currentTimeMillis() - lastWarmupAt.get() < WARMUP_TTL_MS;
    }

    /**
     * P2.6 (ONE BRAIN): Ollama SSE streaming. POSTs with stream:true and
     * invokes {@code onChunk} per JSON line (each carries a partial
     * "response"). Completes the future with the full concatenated text;
     * any failure completes null and the caller falls back to the
     * non-streaming query. Runs on the caller's thread pool via
     * supplyTracked (one worker — Ollama-friendly single-stream).
     */
    public CompletableFuture<String> queryStreaming(String prompt,
                                                    java.util.function.Consumer<String> onChunk) {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled) {
            return CompletableFuture.completedFuture(null);
        }
        String endpoint = config.llmEndpoint != null ? config.llmEndpoint : "http://localhost:11434";
        String model = config.llmModel != null ? config.llmModel : "qwen2.5:1.5b";
        GenParams gen = genParamsFor(model);

        String json = String.format(
            "{\"model\":\"%s\",\"prompt\":\"%s\",\"stream\":true,\"options\":{\"num_predict\":%d,\"temperature\":%s}}",
            escapeJson(model), escapeJson(prompt), gen.numPredict(), gen.temperature());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + "/api/generate"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        return supplyTracked(() -> {
            if (breakerOpen()) return null;
            try {
                HttpResponse<java.util.stream.Stream<String>> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofLines());
                if (response.statusCode() != 200) {
                    recordBreakerFailure();
                    return null;
                }
                StringBuilder full = new StringBuilder();
                // Each SSE line is one JSON object with a "response" field.
                response.body().forEach(line -> {
                    if (line == null || line.isBlank()) return;
                    try {
                        JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                        if (obj.has("response") && !obj.get("response").isJsonNull()) {
                            String chunk = obj.get("response").getAsString();
                            full.append(chunk);
                            if (onChunk != null) {
                                try { onChunk.accept(chunk); } catch (Exception ignored) {}
                            }
                        }
                        // "done":true terminates the stream.
                        if (obj.has("done") && obj.get("done").getAsBoolean()) return;
                    } catch (Exception ignored) {}
                });
                recordBreakerSuccess();
                lastWarmupAt.set(System.currentTimeMillis());
                String result = full.toString();
                return result.isEmpty() ? null : result;
            } catch (IOException | InterruptedException e) {
                recordBreakerFailure();
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                return null;
            }
        });
    }

    /**
     * Batch 4: list installed models on the Ollama endpoint. Returns a list of
     * model info strings ("name | size_bytes | modified_at | quantization"), or
     * an empty list if Ollama is unreachable.
     */
    public CompletableFuture<List<String>> getInstalledModels() {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled) {
            return CompletableFuture.completedFuture(new ArrayList<>());
        }
        String endpoint = config.llmEndpoint != null ? config.llmEndpoint : "http://localhost:11434";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + "/api/tags"))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        return supplyTracked(() -> {
            List<String> out = new ArrayList<>();
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) return out;
                // P1 TRUTH (1.3): Gson parse — the old indexOf scanner
                // misread blocks with escaped quotes.
                JsonObject body = JsonParser.parseString(response.body()).getAsJsonObject();
                if (!body.has("models") || !body.get("models").isJsonArray()) return out;
                for (var el : body.getAsJsonArray("models")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject m = el.getAsJsonObject();
                    String name = m.has("name") ? m.get("name").getAsString() : "?";
                    String sizeStr = "?";
                    if (m.has("size") && m.get("size").isJsonPrimitive()) {
                        try {
                            long bytes = m.get("size").getAsLong();
                            sizeStr = String.format("%.1f GB", bytes / 1e9);
                        } catch (NumberFormatException ignored) {}
                    }
                    String modStr = m.has("modified_at") ? m.get("modified_at").getAsString() : "?";
                    out.add(name + " | " + sizeStr + " | " + modStr);
                }
            } catch (Exception e) {
                VoidClientMod.LOGGER.debug(TAG + "getInstalledModels failed: " + e.getMessage());
            }
            return out;
        });
    }

    /**
     * P1 TRUTH (1.3): Gson-based extraction. The hand-rolled
     * indexOf parser broke on the first escaped quote inside the
     * response (returning a truncated string or null). Gson
     * handles all escapes (\n, \", \\, unicode) correctly.
     */
    private String extractResponse(String body) {
        try {
            JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
            if (obj.has("response") && !obj.get("response").isJsonNull()) {
                return obj.get("response").getAsString();
            }
            return null;
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug(TAG + "response parse failed: " + e.getMessage());
            return null;
        }
    }

    private String escapeJson(String input) {
        return input.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}