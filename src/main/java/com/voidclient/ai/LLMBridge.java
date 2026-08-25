package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LLMBridge {

    private static final String TAG = "[LLMBridge] ";
    private static LLMBridge instance;
    private final HttpClient httpClient;
    private final ExecutorService executor;

    private LLMBridge() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Voidfall-LLM-Bridge");
            t.setDaemon(true);
            return t;
        });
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

        String json = String.format(
                "{\"model\":\"%s\",\"prompt\":\"%s\",\"stream\":false,\"options\":{\"num_predict\":100,\"temperature\":0.3}}",
                escapeJson(model), escapeJson(prompt)
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + "/api/generate"))
                .timeout(Duration.ofSeconds(2))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    return extractResponse(response.body());
                } else {
                    VoidClientMod.LOGGER.warn(TAG + "HTTP " + response.statusCode() + ": " + response.body());
                    return null;
                }
            } catch (IOException | InterruptedException e) {
                VoidClientMod.LOGGER.debug(TAG + "Request failed (LLM offline?): " + e.getMessage());
                return null;
            }
        }, executor);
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

        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                return response.statusCode() == 200;
            } catch (Exception e) {
                return false;
            }
        }, executor);
    }

    private String extractResponse(String body) {
        int responseIdx = body.indexOf("\"response\":\"");
        if (responseIdx == -1) return null;
        responseIdx += 12;
        int endIdx = body.indexOf('"', responseIdx);
        if (endIdx == -1) return null;
        String response = body.substring(responseIdx, endIdx);
        return response.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private String escapeJson(String input) {
        return input.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}