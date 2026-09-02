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
	"strconv"
	"strings"
	"sync"
	"time"
)

// ============================== llm.json (mod contract) ==============================

// ollamaProc tracks the Ollama process spawned by ensureOllama so we can
// restart it when the user changes GPU mode via /api/ai/gpu (env vars only
// take effect on a fresh "ollama serve" invocation).
//
// Concurrency: both applyGPUEnv (read-only at call time, but called while
// another goroutine may be mutating the cmd) and restartOllama (writer) used
// to share a single Mutex; under concurrent GPU-mode changes (UI handler
// + SSE event) we could read a stale cmd pointer or race the
// runningOllamaCmd nil-out with restart's read. The fix is a single struct
// guarded by RWMutex: readers (applyGPUEnv, ensureOllama, aiStatus) take
// RLock; writers (restartOllama spawn/kill, ensureOllama spawn) take Lock.
type ollamaProc struct {
	mu   sync.RWMutex
	cmd  *exec.Cmd
	path string
}

var runningOllama ollamaProc

// snapshot returns the current (cmd, path) atomically.
func (o *ollamaProc) snapshot() (*exec.Cmd, string) {
	o.mu.RLock()
	defer o.mu.RUnlock()
	return o.cmd, o.path
}

// set replaces the current cmd+path atomically.
func (o *ollamaProc) set(cmd *exec.Cmd, path string) {
	o.mu.Lock()
	defer o.mu.Unlock()
	o.cmd = cmd
	o.path = path
}

// clear wipes cmd but keeps path (for restart from a known CLI).
func (o *ollamaProc) clear() {
	o.mu.Lock()
	defer o.mu.Unlock()
	o.cmd = nil
}

type LLMConfig struct {
	Enabled      bool   `json:"enabled"`
	Model        string `json:"model"`
	Endpoint     string `json:"endpoint"`
	NoGPU        bool   `json:"noGpu"`     // legacy single-bit toggle
	GPUMode      string `json:"gpuMode"`   // "auto" | "cpu" | "cuda" | "rocm" | "vulkan"
	GPULayers    int    `json:"gpuLayers"` // -1 = all, 0 = none, N = first N
	AutoStart    bool   `json:"autoStart,omitempty"`
	UserPreamble string `json:"userPreamble,omitempty"` // player instructions, <= 2000 chars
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
	OllamaRunning        bool      `json:"ollamaRunning"`
	OllamaVersion        string    `json:"ollamaVersion,omitempty"`
	OllamaLatestVersion  string    `json:"ollamaLatestVersion,omitempty"`
	OllamaUpdateAvail    bool      `json:"ollamaUpdateAvailable"`
	Endpoint             string    `json:"endpoint"`
	Models               []string  `json:"models"`
	LLM                  LLMConfig `json:"llm"`
	CliPath              string    `json:"cliPath,omitempty"`
}

func aiStatus() aiStatusOut {
	llm := readLLMConfig()
	out := aiStatusOut{Endpoint: llm.Endpoint, Models: []string{}, LLM: llm}
	if models, err := ollamaModels(); err == nil {
		out.OllamaRunning = true
		out.Models = models
	}
	out.CliPath = findOllamaCLI()
	out.OllamaVersion = ollamaLocalVersion()
	out.OllamaLatestVersion = ollamaLatestVersion()
	out.OllamaUpdateAvail = out.OllamaVersion != "" && out.OllamaLatestVersion != "" && versionLess(out.OllamaVersion, out.OllamaLatestVersion)
	return out
}

// ollamaLocalVersion runs `ollama --version` and extracts the leading semver-ish
// token. Returns "" if not installed or output unparseable.
func ollamaLocalVersion() string {
	cli := findOllamaCLI()
	if cli == "" {
		return ""
	}
	out, err := exec.Command(cli, "--version").Output()
	if err != nil {
		return ""
	}
	return parseOllamaVersion(strings.TrimSpace(string(out)))
}

// ollamaLatestVersion fetches the latest release tag from GitHub. Cached in-process
// for the lifetime of the launcher to avoid rate-limit spam.
var (
	latestVerMu  sync.Mutex
	latestVer    string
	latestVerAt  int64
)

func ollamaLatestVersion() string {
	latestVerMu.Lock()
	if time.Since(time.Unix(latestVerAt, 0)) < 6*time.Hour && latestVer != "" {
		v := latestVer
		latestVerMu.Unlock()
		return v
	}
	latestVerMu.Unlock()
	client := &http.Client{Timeout: 5 * time.Second}
	req, _ := http.NewRequest("GET", "https://api.github.com/repos/ollama/ollama/releases/latest", nil)
	req.Header.Set("Accept", "application/vnd.github+json")
	resp, err := client.Do(req)
	if err != nil {
		return ""
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		return ""
	}
	var body struct {
		TagName string `json:"tag_name"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&body); err != nil {
		return ""
	}
	v := parseOllamaVersion(body.TagName)
	if v != "" {
		latestVerMu.Lock()
		latestVer = v
		latestVerAt = time.Now().Unix()
		latestVerMu.Unlock()
	}
	return v
}

// parseOllamaVersion accepts "ollama version 0.3.10", "v0.3.10", "0.3.10"
// and returns the canonical "0.3.10". Strips suffixes like "rc1".
func parseOllamaVersion(s string) string {
	s = strings.TrimSpace(s)
	s = strings.TrimPrefix(s, "v")
	// Drop leading non-digits (e.g. "ollama ")
	for len(s) > 0 && (s[0] < '0' || s[0] > '9') {
		s = s[1:]
	}
	parts := strings.SplitN(s, ".", 4)
	if len(parts) < 2 {
		return ""
	}
	patch := "0"
	if len(parts) >= 3 {
		// Strip any suffix on the patch component ("10rc1" -> "10")
		num := parts[2]
		i := 0
		for i < len(num) && num[i] >= '0' && num[i] <= '9' {
			i++
		}
		if i > 0 {
			patch = num[:i]
		}
	}
	return parts[0] + "." + parts[1] + "." + patch
}

// versionParts splits "a.b.c" into ints, zero-filling missing components.
func versionParts(v string) [3]int {
	var out [3]int
	parts := strings.Split(v, ".")
	for i := 0; i < 3 && i < len(parts); i++ {
		n, _ := strconv.Atoi(parts[i])
		out[i] = n
	}
	return out
}

// versionLess returns true if a < b using simple major.minor.patch comparison.
func versionLess(a, b string) bool {
	pa := versionParts(a)
	pb := versionParts(b)
	for i := 0; i < 3; i++ {
		if pa[i] != pb[i] {
			return pa[i] < pb[i]
		}
	}
	return false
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

// ollamaDeleteModel removes a pulled model via the CLI (the HTTP API's
// DELETE /api/delete needs a request body, but the CLI is simpler and
// matches what the user would run themselves).
func ollamaDeleteModel(model string) error {
	cli := findOllamaCLI()
	if cli == "" {
		return fmt.Errorf("ollama CLI not found")
	}
	cmd := exec.Command(cli, "rm", model)
	hideWindow(cmd)
	out, err := cmd.CombinedOutput()
	if err != nil {
		return fmt.Errorf("%s", truncate(string(out), 200))
	}
	return nil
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
		applyGPUEnv(serve)
		hideWindow(serve)
		if err := serve.Start(); err != nil {
			return fmt.Errorf("could not start Ollama: %w", err)
		}
		runningOllama.set(serve, cli)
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

// applyGPUEnv mutates cmd.Env (inherited from parent + GPU-specific vars) so
// that the next "ollama serve" picks the right backend. "auto" passes through
// with no overrides and lets Ollama detect hardware. "cpu" forces CPU-only by
// suppressing all GPU libraries on Linux/Windows ROCm paths. "cuda" pins to
// GPU 0. "rocm" sets HSA_OVERRIDE_GFX_VERSION for RDNA2 (10.3.0). "vulkan"
// forces Vulkan detection (Ollama picks Vulkan when CUDA/ROCm libs are absent).
//
// IMPORTANT: env vars only take effect when Ollama starts. If the user changes
// the mode while Ollama is already running, the running process keeps its old
// env — callers must restart Ollama for the new mode to apply.
func applyGPUEnv(cmd *exec.Cmd) {
	cfg := readLLMConfig()
	mode := strings.ToLower(strings.TrimSpace(cfg.GPUMode))
	if mode == "" {
		mode = "auto"
	}

	// Start from parent env (so PATH etc. survive), then overlay.
	env := os.Environ()
	overlay := func(k, v string) {
		prefix := k + "="
		new := []string{}
		for _, e := range env {
			if !strings.HasPrefix(e, prefix) {
				new = append(new, e)
			}
		}
		if v != "" {
			new = append(new, k+"="+v)
		}
		env = new
	}

	switch mode {
	case "cpu":
		// Suppress GPU libs. CUDA + ROCm each have a visible-disable switch.
		overlay("CUDA_VISIBLE_DEVICES", "")
		overlay("HIP_VISIBLE_DEVICES", "")
		overlay("HSA_OVERRIDE_GFX_VERSION", "")
		overlay("OLLAMA_NUM_GPU", "0")
	case "cuda":
		overlay("CUDA_VISIBLE_DEVICES", "0")
		overlay("HIP_VISIBLE_DEVICES", "")
		overlay("HSA_OVERRIDE_GFX_VERSION", "")
		overlay("OLLAMA_NUM_GPU", "")
	case "rocm":
		overlay("CUDA_VISIBLE_DEVICES", "")
		overlay("HIP_VISIBLE_DEVICES", "0")
		// Default GFX version for RDNA2; user can override via /api/ai/gpu if needed.
		overlay("HSA_OVERRIDE_GFX_VERSION", "10.3.0")
		overlay("OLLAMA_NUM_GPU", "")
	case "vulkan":
		// Vulkan is the auto-fallback when CUDA/ROCm libs are missing.
		// Strip CUDA/ROCm hints so Ollama picks Vulkan.
		overlay("CUDA_VISIBLE_DEVICES", "")
		overlay("HIP_VISIBLE_DEVICES", "")
		overlay("HSA_OVERRIDE_GFX_VERSION", "")
		overlay("OLLAMA_NUM_GPU", "")
	case "auto":
		fallthrough
	default:
		// Pass through unchanged.
	}
	cmd.Env = env
}

// restartOllama kills the running Ollama (if it was spawned by us) and starts
// a fresh "ollama serve" with the current GPU env. No-op if Ollama wasn't
// started by us (e.g., user is running their own). Returns nil if Ollama
// comes back up within 20s.
func restartOllama(a *App) error {
	cmd, cli := runningOllama.snapshot()

	if cmd != nil && cmd.Process != nil {
		_ = cmd.Process.Kill()
		_, _ = cmd.Process.Wait()
		runningOllama.clear()
		a.slog("INFO", "restarting Ollama to apply new GPU env")
	} else {
		// Ollama may be running but not tracked by us — try to detect by CLI path.
		cli = findOllamaCLI()
		if cli == "" {
			return fmt.Errorf("Ollama not installed")
		}
		a.slog("WARN", "Ollama was not started by the launcher; user may need to restart it manually to pick up GPU env")
	}

	if _, err := ollamaModels(); err == nil {
		// Already up after the kill (or wasn't tracked). Don't double-spawn.
		return nil
	}

	serve := exec.Command(cli, "serve")
	applyGPUEnv(serve)
	hideWindow(serve)
	if err := serve.Start(); err != nil {
		return fmt.Errorf("could not restart Ollama: %w", err)
	}
	runningOllama.set(serve, cli)

	deadline := time.Now().Add(20 * time.Second)
	for time.Now().Before(deadline) {
		if _, err := ollamaModels(); err == nil {
			return nil
		}
		time.Sleep(500 * time.Millisecond)
	}
	return fmt.Errorf("Ollama did not come back up after restart")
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
