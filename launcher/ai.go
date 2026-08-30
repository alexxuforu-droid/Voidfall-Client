package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"time"
)

// ============================== llm.json (mod contract) ==============================

type LLMConfig struct {
	Enabled   bool   `json:"enabled"`
	Model     string `json:"model"`
	Endpoint  string `json:"endpoint"`
	NoGPU     bool   `json:"noGpu"`     // legacy single-bit toggle
	GPUMode   string `json:"gpuMode"`   // "auto" | "cpu" | "cuda" | "rocm" | "vulkan"
	GPULayers int    `json:"gpuLayers"` // -1 = all, 0 = none, N = first N
}

func readLLMConfig() LLMConfig {
	cfg := LLMConfig{Enabled: false, Model: "qwen2.5:1.5b", Endpoint: "http://localhost:11434", NoGPU: false, GPUMode: "auto", GPULayers: -1}
	_ = loadJSON(llmConfigPath(), &cfg)
	// Migrate legacy noGpu -> gpuMode=cpu
	if cfg.GPUMode == "" {
		if cfg.NoGPU {
			cfg.GPUMode = "cpu"
		} else {
			cfg.GPUMode = "auto"
		}
	}
	return cfg
}

func writeLLMConfig(enabled bool, model string, noGPU bool) error {
	if model == "" {
		model = "qwen2.5:1.5b"
	}
	cfg := readLLMConfig()
	cfg.Enabled = enabled
	cfg.Model = model
	cfg.NoGPU = noGPU
	if noGPU {
		cfg.GPUMode = "cpu"
	}
	return saveJSON(llmConfigPath(), cfg)
}

func writeLLMGPUConfig(mode string, layers int) error {
	cfg := readLLMConfig()
	cfg.GPUMode = mode
	cfg.GPULayers = layers
	cfg.NoGPU = (mode == "cpu")
	return saveJSON(llmConfigPath(), cfg)
}

// ============================== ollama ==============================

type aiStatusOut struct {
	OllamaRunning bool      `json:"ollamaRunning"`
	Endpoint      string    `json:"endpoint"`
	Models        []string  `json:"models"`
	LLM           LLMConfig `json:"llm"`
	CliPath       string    `json:"cliPath,omitempty"`
}

func aiStatus() aiStatusOut {
	llm := readLLMConfig()
	out := aiStatusOut{Endpoint: llm.Endpoint, Models: []string{}, LLM: llm}
	if models, err := ollamaModels(); err == nil {
		out.OllamaRunning = true
		out.Models = models
	}
	out.CliPath = findOllamaCLI()
	return out
}

func ollamaBase() string {
	cfg := readLLMConfig()
	if cfg.Endpoint != "" {
		return cfg.Endpoint
	}
	return "http://localhost:11434"
}

func ollamaModels() ([]string, error) {
	client := &http.Client{Timeout: 5 * time.Second}
	resp, err := client.Get(ollamaBase() + "/api/tags")
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	var tags struct {
		Models []struct {
			Name string `json:"name"`
		} `json:"models"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&tags); err != nil {
		return nil, err
	}
	out := make([]string, 0, len(tags.Models))
	for _, m := range tags.Models {
		out = append(out, m.Name)
	}
	return out, nil
}

func aiTest(model string) map[string]interface{} {
	if model == "" {
		model = readLLMConfig().Model
	}
	start := time.Now()
	options := map[string]interface{}{"num_predict": 24}
	cfg := readLLMConfig()
	switch strings.ToLower(cfg.GPUMode) {
	case "cpu":
		options["num_gpu"] = 0
	case "auto", "":
		// let Ollama pick
	default:
		if cfg.GPULayers >= 0 {
			options["num_gpu"] = cfg.GPULayers
		}
	}
	body := map[string]interface{}{
		"model":   model,
		"prompt":  "Reply with exactly: VOIDFALL ONLINE",
		"stream":  false,
		"options": options,
	}
	b, err := postJSONRaw(ollamaBase()+"/api/generate", body)
	ms := time.Since(start).Milliseconds()
	if err != nil {
		return map[string]interface{}{"ok": false, "ms": ms, "error": err.Error()}
	}
	var out struct {
		Response string `json:"response"`
	}
	_ = json.Unmarshal(b, &out)
	return map[string]interface{}{"ok": true, "ms": ms, "reply": strings.TrimSpace(out.Response)}
}

func findOllamaCLI() string {
	if pth, err := exec.LookPath("ollama"); err == nil {
		return pth
	}
	cands := []string{
		filepath.Join(os.Getenv("LOCALAPPDATA"), "Programs", "Ollama", "ollama.exe"),
		filepath.Join(os.Getenv("ProgramFiles"), "Ollama", "ollama.exe"),
	}
	for _, c := range cands {
		if _, err := os.Stat(c); err == nil {
			return c
		}
	}
	return ""
}

func ollamaUnavailable() bool {
	if findOllamaCLI() == "" {
		return true
	}
	_, err := ollamaModels()
	return err != nil
}

func aiPull(model string, a *App) {
	if !validModelName(model) {
		a.slog("ERROR", "invalid Ollama model name")
		return
	}
	cli := findOllamaCLI()
	if cli == "" {
		a.slog("ERROR", "ollama CLI not found — install from https://ollama.com/download")
		return
	}
	cmd := exec.Command(cli, "pull", model)
	stdout, err := cmd.StdoutPipe()
	if err != nil {
		a.slog("ERROR", "pull: "+err.Error())
		return
	}
	hideWindow(cmd)
	if err := cmd.Start(); err != nil {
		a.slog("ERROR", "pull start: "+err.Error())
		return
	}
	a.slog("INFO", "ollama pull "+model+" started")
	sc := bufio.NewScanner(stdout)
	sc.Buffer(make([]byte, 1<<16), 1<<20)
	for sc.Scan() {
		line := sc.Text()
		var st struct {
			Status string `json:"status"`
			Done   int64  `json:"completed"`
			Total  int64  `json:"total"`
		}
		if json.Unmarshal([]byte(line), &st) == nil && st.Total > 0 {
			pct := int(st.Done * 100 / st.Total)
			a.hub.pub("ai-pull", map[string]interface{}{
				"model": model, "percent": pct, "status": st.Status,
			})
			continue
		}
		a.slog("INFO", truncate(line, 200))
	}
	_ = cmd.Wait()
	a.hub.pub("ai-pull", map[string]interface{}{"model": model, "done": true})
	a.slog("OK", "ollama pull "+model+" finished")
}

func validModelName(model string) bool {
	if len(model) < 1 || len(model) > 100 {
		return false
	}
	for _, c := range model {
		if (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || strings.ContainsRune("._:-/", c) {
			continue
		}
		return false
	}
	return true
}

// ensureOllama provisions the official Ollama package, starts its local service,
// and pulls the requested model. It never downloads an arbitrary executable.
func ensureOllama(model string, a *App) error {
	if !validModelName(model) {
		return fmt.Errorf("invalid model name")
	}
	cli := findOllamaCLI()
	if cli == "" {
		if runtime.GOOS != "windows" {
			return fmt.Errorf("Ollama is not installed; install it from ollama.com/download")
		}
		cmd := exec.Command("winget", "install", "--id", "Ollama.Ollama", "-e", "--accept-package-agreements", "--accept-source-agreements")
		hideWindow(cmd)
		a.slog("WARN", "Ollama not found — installing the official package via winget")
		if out, err := cmd.CombinedOutput(); err != nil {
			return fmt.Errorf("Ollama install failed: %s", truncate(string(out), 240))
		}
		cli = findOllamaCLI()
		if cli == "" {
			return fmt.Errorf("Ollama installed; restart the launcher to detect it")
		}
	}
	if _, err := ollamaModels(); err != nil {
		serve := exec.Command(cli, "serve")
		hideWindow(serve)
		if err := serve.Start(); err != nil {
			return fmt.Errorf("could not start Ollama: %w", err)
		}
		deadline := time.Now().Add(20 * time.Second)
		for time.Now().Before(deadline) {
			if _, err := ollamaModels(); err == nil {
				break
			}
			time.Sleep(500 * time.Millisecond)
		}
	}
	if _, err := ollamaModels(); err != nil {
		return fmt.Errorf("Ollama service did not start")
	}
	go aiPull(model, a)
	return nil
}

// postJSONRaw posts without treating >=400 as fatal parse-wise.
func postJSONRaw(url string, body interface{}) ([]byte, error) {
	b, _ := json.Marshal(body)
	req, err := http.NewRequest("POST", url, bytes.NewReader(b))
	if err != nil {
		return nil, err
	}
	req.Header.Set("Content-Type", "application/json")
	client := &http.Client{Timeout: 90 * time.Second}
	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	data, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, err
	}
	if resp.StatusCode >= 400 {
		return data, fmt.Errorf("HTTP %d: %s", resp.StatusCode, truncate(string(data), 200))
	}
	return data, nil
}

// RecommendedModel: a single recommended Ollama model for the Voidui AI orch.
// Each entry has a stable id, display label, the exact model tag Ollama uses,
// a size hint in GB, a one-line description, and a recommended default flag.
type RecommendedModel struct {
	ID          string `json:"id"`
	Label       string `json:"label"`
	Tag         string `json:"tag"`
	SizeGB      int    `json:"sizeGB"`
	Description string `json:"description"`
	Default     bool   `json:"default"`
}

// RecommendedAIModels: the curated list of Ollama models the launcher offers.
// Ordered roughly from smallest (best for weak hardware / first install) to
// largest (best quality for complex multi-step plans).
var RecommendedAIModels = []RecommendedModel{
	{ID: "qwen25-15b",    Label: "Qwen 2.5 1.5B (fast, weak hardware)",  Tag: "qwen2.5:1.5b",      SizeGB: 1, Description: "Default. Tiny, runs on anything. Good for simple commands; weak at multi-step planning.", Default: true},
	{ID: "qwen25-7b",     Label: "Qwen 2.5 7B (balanced, 8 GB RAM)",    Tag: "qwen2.5:7b",        SizeGB: 5, Description: "Best balance for most players. Handles PLAN sub-task chains and structured JSON well."},
	{ID: "llama31-8b",    Label: "Llama 3.1 8B (broad knowledge, 16 GB)", Tag: "llama3.1:8b",      SizeGB: 5, Description: "Strong general reasoning. Larger context window for long plans; slower on weak CPUs."},
	{ID: "qwen25-coder-7b", Label: "Qwen 2.5 Coder 7B (best JSON)",      Tag: "qwen2.5-coder:7b", SizeGB: 5, Description: "Code-tuned. Strictest JSON output, best for reliable action parsing."},
	{ID: "mistral-nemo",  Label: "Mistral Nemo 12B (highest quality, 24 GB)", Tag: "mistral-nemo",  SizeGB: 7, Description: "Largest listed. Best quality for complex multi-step plans; needs 16+ GB RAM."},
}

// recommendedAIModelsHandler returns the curated list as JSON for the launcher UI.
func recommendedAIModelsHandler() []RecommendedModel {
	out := make([]RecommendedModel, len(RecommendedAIModels))
	copy(out, RecommendedAIModels)
	return out
}
