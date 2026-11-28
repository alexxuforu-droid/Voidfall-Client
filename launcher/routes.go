package main

import (
	"embed"
	"fmt"
	"io/fs"
	"net/http"
	"os"
	"os/exec"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"
)

func secureHandler(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("X-Content-Type-Options", "nosniff")
		w.Header().Set("X-Frame-Options", "DENY")
		w.Header().Set("Referrer-Policy", "no-referrer")
		w.Header().Set("Content-Security-Policy", "default-src 'self'; img-src 'self' https://mc-heads.net https://cdn.modrinth.com https://cdn-raw.modrinth.com https://edge.forgecdn.net; style-src 'self' 'unsafe-inline'; script-src 'self'; connect-src 'self'")
		next.ServeHTTP(w, r)
	})
}

//go:embed ui
var uiFS embed.FS

func registerRoutes(a *App, mux *http.ServeMux) {
	// static UI
	uiRoot, _ := fs.Sub(uiFS, "ui")
	mux.Handle("/", http.FileServer(http.FS(uiRoot)))
	registerModRoutes(a, mux)
	registerAIRoutes(a, mux)

	// state
	mux.HandleFunc("GET /api/state", func(w http.ResponseWriter, r *http.Request) { writeJSON(w, 200, a.snapshot()) })
	mux.HandleFunc("GET /api/events", a.sseHandler)
	// EVENT HORIZON P3.2: the mod-build recovery button. The UI has called
	// this since Phase D; the route now exists.
	mux.HandleFunc("POST /api/mod/build", func(w http.ResponseWriter, r *http.Request) { modBuildHandler(a, w, r) })
	mux.HandleFunc("GET /api/logs", func(w http.ResponseWriter, r *http.Request) {
		a.mu.Lock()
		logs := append([]string(nil), a.logs...)
		a.mu.Unlock()
		writeJSON(w, 200, logs)
	})
	// Batch 3: filtered recent logs (level + limit query params).
	mux.HandleFunc("GET /api/logs/recent", func(w http.ResponseWriter, r *http.Request) {
		level := strings.ToUpper(strings.TrimSpace(r.URL.Query().Get("level")))
		limitStr := strings.TrimSpace(r.URL.Query().Get("limit"))
		limit := 20
		if limitStr != "" {
			if n, err := strconv.Atoi(limitStr); err == nil && n > 0 && n <= 500 {
				limit = n
			}
		}
		a.mu.Lock()
		all := append([]string(nil), a.logs...)
		a.mu.Unlock()
		// Each log line is "LEVEL|msg" — we appended that way in slog().
		out := make([]string, 0, limit)
		// Walk newest -> oldest to honor "recent" semantics.
		for i := len(all) - 1; i >= 0 && out != nil; i-- {
			line := all[i]
			if level == "" || level == "ALL" || strings.HasPrefix(line, level+"|") {
				out = append(out, line)
				if len(out) >= limit {
					break
				}
			}
		}
		writeJSON(w, 200, out)
	})

	// settings
	mux.HandleFunc("POST /api/settings", func(w http.ResponseWriter, r *http.Request) {
		var s Settings
		if err := readBody(r, &s); err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		if s.RamMB == 0 {
			s.RamMB = 4096
		}
		a.mu.Lock()
		if s.CurseForgeAPIKey == "" {
			s.CurseForgeAPIKey = a.settings.CurseForgeAPIKey
		}
		if s.RamMB < 1024 {
			s.RamMB = 1024
		}
		if s.RamMB > 32768 {
			s.RamMB = 32768
		}
		a.settings = s
		err := saveJSON(settingsPath(), s)
		java, javaErr := a.javaExe()
		a.mu.Unlock()
		if err != nil {
			writeJSON(w, 500, map[string]string{"error": err.Error()})
			return
		}
		jstatus := "not found"
		if javaErr == nil {
			jstatus = java
		}
		writeJSON(w, 200, map[string]string{"java": jstatus})
	})
	mux.HandleFunc("GET /api/java", func(w http.ResponseWriter, r *http.Request) {
		a.mu.Lock()
		configured := a.settings.JavaPath
		a.mu.Unlock()
		java, err := a.javaExe()
		if err != nil {
			writeJSON(w, 200, map[string]string{"ok": "false", "path": ""})
			return
		}
		resp := map[string]string{"ok": "true", "path": java}
		// Fault-injection contract: a configured-but-missing java path is a
		// fault the user must SEE, not a silent PATH fallback. Surface it so
		// the UI can offer the Find Java fix-chip.
		if configured != "" && !strings.EqualFold(configured, java) {
			resp["fallback"] = "true"
			resp["configured"] = configured
		}
		writeJSON(w, 200, resp)
	})

	// accounts / auth
	mux.HandleFunc("GET /api/accounts", func(w http.ResponseWriter, r *http.Request) {
		a.mu.Lock()
		defer a.mu.Unlock()
		writeJSON(w, 200, map[string]interface{}{"accounts": a.accounts, "selected": a.selected, "authFlow": a.authFlow})
	})
	mux.HandleFunc("POST /api/auth/msa/start", func(w http.ResponseWriter, r *http.Request) {
		go a.msaDeviceFlow()
		writeJSON(w, 200, map[string]bool{"started": true})
	})
	mux.HandleFunc("POST /api/auth/cancel", func(w http.ResponseWriter, r *http.Request) {
		a.mu.Lock()
		a.authFlow = AuthFlow{Active: false}
		a.authCancel = true
		a.mu.Unlock()
		a.hub.pub("auth", a.authFlow)
		writeJSON(w, 200, map[string]bool{"cancelled": true})
	})
	mux.HandleFunc("POST /api/auth/offline", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Name string `json:"name"`
		}
		if err := readBody(r, &req); err != nil || len(req.Name) < 2 || len(req.Name) > 16 {
			writeJSON(w, 400, map[string]string{"error": "invalid name"})
			return
		}
		for _, c := range req.Name {
			ok := (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_'
			if !ok {
				writeJSON(w, 400, map[string]string{"error": "letters/digits/underscore only"})
				return
			}
		}
		acc := &Account{
			Type: "offline", Name: req.Name,
			UUID:      offlineUUID(req.Name),
			CreatedAt: time.Now().Format(time.RFC3339),
		}
		a.addAccount(acc)
		writeJSON(w, 200, acc)
	})
	mux.HandleFunc("POST /api/account/select", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			UUID string `json:"uuid"`
		}
		if err := readBody(r, &req); err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		a.mu.Lock()
		found := false
		for _, acc := range a.accounts {
			if acc.UUID == req.UUID {
				found = true
			}
		}
		if found {
			a.selected = req.UUID
		}
		a.mu.Unlock()
		if !found {
			writeJSON(w, 404, map[string]string{"error": "no such account"})
			return
		}
		a.persistAccounts()
		writeJSON(w, 200, map[string]bool{"ok": true})
	})
	mux.HandleFunc("POST /api/account/signout", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			UUID string `json:"uuid"`
		}
		_ = readBody(r, &req)
		a.mu.Lock()
		out := a.accounts[:0]
		for _, acc := range a.accounts {
			if acc.UUID != req.UUID {
				out = append(out, acc)
			}
		}
		a.accounts = out
		if a.selected == req.UUID {
			if len(a.accounts) > 0 {
				a.selected = a.accounts[0].UUID
			} else {
				a.selected = ""
			}
		}
		a.mu.Unlock()
		a.persistAccounts()
		writeJSON(w, 200, map[string]bool{"ok": true})
	})

	// game pipeline
	mux.HandleFunc("POST /api/game/prepare", func(w http.ResponseWriter, r *http.Request) {
		go func() {
			if err := a.ensureVersion(); err != nil {
				a.setGame(func(g *GameState) { g.Status, g.Err = "idle", err.Error() })
				a.slog("ERROR", "prepare failed: "+err.Error())
			} else {
				a.setGame(func(g *GameState) { g.Status, g.Stage = "idle", "ready" })
				a.slog("INFO", "version files ready")
			}
		}()
		writeJSON(w, 200, map[string]bool{"started": true})
	})
	mux.HandleFunc("POST /api/game/launch", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			ServerAddr string `json:"serverAddr,omitempty"`
			Fullscreen bool   `json:"fullscreen,omitempty"`
		}
		if err := readBody(r, &req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": err.Error()})
			return
		}
		serverAddr, err := normalizeServerAddr(req.ServerAddr)
		if err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": err.Error()})
			return
		}
		go func() {
			if err := a.launchGame(serverAddr, req.Fullscreen); err != nil {
				a.setGame(func(g *GameState) { g.Status, g.Err = "idle", err.Error() })
				a.slog("ERROR", "launch failed: "+err.Error())
			}
		}()
		writeJSON(w, 200, map[string]bool{"started": true})
	})
	mux.HandleFunc("POST /api/game/stop", func(w http.ResponseWriter, r *http.Request) {
		if err := a.stopGame(); err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		writeJSON(w, 200, map[string]bool{"ok": true})
	})

	// AI (Ollama / LLM toggle for the mod)
	mux.HandleFunc("GET /api/ai/status", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, aiStatus())
	})
	mux.HandleFunc("POST /api/ai/config", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Enabled bool   `json:"enabled"`
			Model   string `json:"model"`
			NoGPU   bool   `json:"noGpu"`
		}
		if err := readBody(r, &req); err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		if err := writeLLMConfig(req.Enabled, req.Model, req.NoGPU); err != nil {
			writeJSON(w, 500, map[string]string{"error": err.Error()})
			return
		}
		if req.Enabled && ollamaUnavailable() {
			go func() {
				if err := ensureOllama(req.Model, a); err != nil {
					a.slog("ERROR", err.Error())
				}
			}()
		}
		writeJSON(w, 200, map[string]bool{"ok": true})
	})
	mux.HandleFunc("POST /api/ai/test", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Model string `json:"model"`
		}
		if err := readBody(r, &req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": err.Error()})
			return
		}
		if !validModelName(req.Model) {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "valid model required"})
			return
		}
		if ollamaUnavailable() {
			go func() {
				if err := ensureOllama(req.Model, a); err != nil {
					a.slog("ERROR", err.Error())
				}
			}()
			writeJSON(w, http.StatusAccepted, map[string]interface{}{"ok": false, "installing": true})
			return
		}
		writeJSON(w, 200, aiTest(req.Model))
	})
	mux.HandleFunc("POST /api/ai/pull", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Model string `json:"model"`
		}
		if err := readBody(r, &req); err != nil || req.Model == "" {
			writeJSON(w, 400, map[string]string{"error": "model required"})
			return
		}
		if ollamaUnavailable() {
			go func() {
				if err := ensureOllama(req.Model, a); err != nil {
					a.slog("ERROR", err.Error())
				}
			}()
		} else {
			go aiPull(req.Model, a)
		}
		writeJSON(w, 200, map[string]bool{"started": true})
	})

	// Batch 1: GPU backend selection
	mux.HandleFunc("POST /api/ai/gpu", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Mode   string `json:"mode"`
			Layers int    `json:"layers"`
		}
		if err := readBody(r, &req); err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		mode := strings.ToLower(strings.TrimSpace(req.Mode))
		switch mode {
		case "auto", "cpu", "cuda", "rocm", "vulkan":
		default:
			writeJSON(w, 400, map[string]string{"error": "mode must be auto|cpu|cuda|rocm|vulkan"})
			return
		}
		if err := writeLLMGPUConfig(mode, req.Layers); err != nil {
			writeJSON(w, 500, map[string]string{"error": err.Error()})
			return
		}
		a.slog("INFO", "AI GPU mode set to "+mode+" layers="+itoa(req.Layers))
		// Restart Ollama so the new env vars take effect. Best-effort — if
		// it fails, the user sees a toast but the config still persisted.
		go func() {
			if _, err := ollamaModels(); err == nil {
				if err := restartOllama(a); err != nil {
					a.slog("WARN", "Ollama restart after GPU change failed: "+err.Error())
				}
			}
		}()
		writeJSON(w, 200, map[string]bool{"ok": true})
	})

	// Batch 1: detect GPU vendor (best effort, falls back to "unknown")
	mux.HandleFunc("GET /api/ai/gpu/detect", func(w http.ResponseWriter, r *http.Request) {
		vendor, model, vram := detectGPU()
		writeJSON(w, 200, map[string]interface{}{
			"vendor": vendor, "model": model, "vramGB": vram,
		})
	})

	// Batch 3: AI doctor (same diagnostic shape as the mod-side /voidfall ai doctor)
	mux.HandleFunc("GET /api/ai/doctor", func(w http.ResponseWriter, r *http.Request) {
		llm := readLLMConfig()
		st := aiStatus()
		doc := map[string]interface{}{
			"ollamaRunning":  st.OllamaRunning,
			"endpoint":       llm.Endpoint,
			"model":          llm.Model,
			"gpuMode":        llm.GPUMode,
			"gpuLayers":      llm.GPULayers,
			"installedCount": len(st.Models),
			"cliPath":        st.CliPath,
		}
		writeJSON(w, 200, doc)
	})

	// Batch 4: update Ollama to the latest version (winget on Windows)
	mux.HandleFunc("POST /api/ai/update-ollama", func(w http.ResponseWriter, r *http.Request) {
		go func() {
			a.hub.pub("ai-update", map[string]interface{}{"status": "starting"})
			var cmd *exec.Cmd
			switch runtime.GOOS {
			case "windows":
				if _, err := exec.LookPath("winget"); err != nil {
					a.slog("ERROR", "winget not found — install manually from ollama.com/download")
					a.hub.pub("ai-update", map[string]interface{}{"status": "error", "error": "winget not found"})
					return
				}
				cmd = exec.Command("winget", "upgrade", "Ollama.Ollama", "--accept-package-agreements", "--accept-source-agreements")
			case "darwin":
				cmd = exec.Command("brew", "upgrade", "ollama")
			default:
				cmd = exec.Command("bash", "-c", "curl -fsSL https://ollama.com/install.sh | sh")
			}
			hideWindow(cmd)
			out, err := cmd.CombinedOutput()
			if err != nil {
				a.slog("ERROR", "Ollama update failed: "+truncate(string(out), 240))
				a.hub.pub("ai-update", map[string]interface{}{"status": "error", "error": err.Error()})
				return
			}
			a.slog("OK", "Ollama update completed")
			a.hub.pub("ai-update", map[string]interface{}{"status": "done"})
		}()
		writeJSON(w, 200, map[string]bool{"started": true})
	})

	// Phase D: AI control center (status row, server verbs, model manager,
	// playground, instructions editor, tier/diagnostics).
	mux.HandleFunc("GET /api/ai/server", func(w http.ResponseWriter, r *http.Request) { aiServerHandler(a, w, r) })
	mux.HandleFunc("POST /api/ai/server", func(w http.ResponseWriter, r *http.Request) { aiServerControlHandler(a, w, r) })
	mux.HandleFunc("POST /api/ai/autostart", func(w http.ResponseWriter, r *http.Request) { aiAutoStartHandler(a, w, r) })
	mux.HandleFunc("POST /api/ai/delete-model", func(w http.ResponseWriter, r *http.Request) { aiDeleteModelHandler(a, w, r) })
	mux.HandleFunc("POST /api/ai/chat", func(w http.ResponseWriter, r *http.Request) { aiChatHandler(a, w, r) })
	mux.HandleFunc("GET /api/ai/prompt-preview", func(w http.ResponseWriter, r *http.Request) { aiPromptPreviewHandler(a, w, r) })
	mux.HandleFunc("GET /api/ai/instructions", func(w http.ResponseWriter, r *http.Request) { aiInstructionsHandler(a, w, r) })
	mux.HandleFunc("POST /api/ai/instructions", func(w http.ResponseWriter, r *http.Request) { aiInstructionsHandler(a, w, r) })
	mux.HandleFunc("GET /api/ai/capability", func(w http.ResponseWriter, r *http.Request) { aiCapabilityHandler(a, w, r) })
}

type snapshot struct {
	Settings    Settings    `json:"settings"`
	Accounts    interface{} `json:"accounts"`
	Selected    string      `json:"selected"`
	AuthFlow    AuthFlow    `json:"authFlow"`
	Game        GameState   `json:"game"`
	ModJar      string      `json:"modJar"`
	ModBuild    int         `json:"modBuild"`
	ModSHA256   string      `json:"modSha256,omitempty"`
	ModVerified bool        `json:"modVerified"`
	LLM         LLMConfig   `json:"llm"`
	Version     string      `json:"versionInfo"`
}

// GLASS_MARROW Vein 1 (WHISPER): /api/state cache. The UI polls every 4s
// and each snapshot() previously re-hashed the entire mod jar (sha256File
// over a multi-MB file) + re-read llm.json + re-scanned the mods dir. The
// hash changes only when the artifact changes, so cache the artifact
// triplet (path/build/hash) keyed on the jar's mtime+size — a stat() call
// per poll instead of a full hash.
var (
	snapArtifactMu   sync.Mutex
	snapArtifactAt   time.Time
	snapArtifactMod modArtifact
	snapArtifactHash string
)

func (a *App) snapshot() snapshot {
	a.mu.Lock()
	defer a.mu.Unlock()
	settings := a.settings
	settings.CurseForgeAPIKey = ""
	artifact := findModArtifact()
	llm := readLLMConfig()
	v := ""
	if artifact.Path != "" {
		v = base(artifact.Path)
	}
	modHash := a.cachedModHash(artifact)
	return snapshot{
		Settings: settings, Accounts: a.accounts, Selected: a.selected,
		AuthFlow: a.authFlow, Game: a.game, ModJar: v, ModBuild: artifact.Build,
		ModSHA256: modHash, ModVerified: modHash != "", LLM: llm,
		Version: mcVersion + " / Fabric " + loaderVer,
	}
}

// cachedModHash returns the SHA-256 of the artifact, recomputed only when
// the jar's mtime or size changed since the last computation. Results are
// valid for 500ms minimum, so bursts of /api/state calls coalesce.
func (a *App) cachedModHash(artifact modArtifact) string {
	if artifact.Path == "" {
		return ""
	}
	snapArtifactMu.Lock()
	defer snapArtifactMu.Unlock()
	now := time.Now()
	if now.Sub(snapArtifactAt) < 500*time.Millisecond &&
		snapArtifactMod.Path == artifact.Path &&
		snapArtifactMod.Build == artifact.Build {
		return snapArtifactHash
	}
	// Re-verify against the file's actual mtime+size: if the jar was
	// replaced since we hashed it, the cached hash is stale.
	if st, err := os.Stat(artifact.Path); err == nil {
		key := st.ModTime().UnixNano() ^ st.Size()
		if a.lastHashFileKey == key && snapArtifactMod.Path == artifact.Path && snapArtifactHash != "" {
			snapArtifactAt = now
			return snapArtifactHash
		}
		a.lastHashFileKey = key
	}
	h := sha256File(artifact.Path)
	snapArtifactMod = artifact
	snapArtifactHash = h
	snapArtifactAt = now
	return h
}

func (a *App) addAccount(acc *Account) {
	a.mu.Lock()
	replaced := false
	for i, e := range a.accounts {
		if e.UUID == acc.UUID || (e.Type == acc.Type && e.Name == acc.Name) {
			a.accounts[i] = acc
			replaced = true
		}
	}
	if !replaced {
		a.accounts = append(a.accounts, acc)
	}
	a.selected = acc.UUID
	a.authFlow = AuthFlow{Active: false, Account: acc}
	a.mu.Unlock()
	a.persistAccounts()
	a.hub.pub("auth", a.authFlow)
}

func (a *App) sseHandler(w http.ResponseWriter, r *http.Request) {
	fl, ok := w.(http.Flusher)
	if !ok {
		http.Error(w, "sse unsupported", 500)
		return
	}
	w.Header().Set("Content-Type", "text/event-stream")
	w.Header().Set("Cache-Control", "no-cache")
	w.Header().Set("X-Accel-Buffering", "no")
	ch := a.hub.sub()
	defer a.hub.unsub(ch)
	// initial ping so EventSource fires open immediately
	fmt.Fprint(w, ": hi\n\n")
	fl.Flush()
	for {
		select {
		case b := <-ch:
			_, _ = w.Write(append(append([]byte("data: "), b...), '\n', '\n'))
			fl.Flush()
		case <-r.Context().Done():
			return
		case <-time.After(20 * time.Second):
			fmt.Fprint(w, ": keepalive\n\n")
			fl.Flush()
		}
	}
}

// ============================== AI routes ==============================
//
// These complement the LLM status route. They let the launcher UI offer
// "Quick install" buttons for a curated set of Ollama models instead of
// making the user type names by hand.

func registerAIRoutes(a *App, mux *http.ServeMux) {
	mux.HandleFunc("GET /api/ai/models/recommended", func(w http.ResponseWriter, r *http.Request) {
		// Merge "default" flag against the currently-selected model so the UI
		// can highlight the active one.
		llm := readLLMConfig()
		out := recommendedAIModelsHandler()
		// Inject an "installed" field by calling ollamaModels in the background.
		// Best-effort: if Ollama is unreachable, leave installed=false.
		installed := map[string]bool{}
		if models, err := ollamaModels(); err == nil {
			for _, m := range models {
				installed[m] = true
			}
		}
		// Build a richer response so the UI can show labels + size + installed status.
		type row struct {
			RecommendedModel
			Installed   bool   `json:"installed"`
			Active      bool   `json:"active"`
		}
		rows := make([]row, len(out))
		for i, m := range out {
			rows[i] = row{
				RecommendedModel: m,
				Installed:        installed[m.Tag],
				Active:           llm.Model == m.Tag,
			}
		}
		writeJSON(w, 200, map[string]interface{}{"models": rows})
	})

	mux.HandleFunc("POST /api/ai/install", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Model string `json:"model"`
		}
		if err := readBody(r, &req); err != nil || req.Model == "" {
			writeJSON(w, 400, map[string]string{"error": "model required"})
			return
		}
		if !validModelName(req.Model) {
			writeJSON(w, 400, map[string]string{"error": "invalid model name"})
			return
		}
		// Ensure Ollama is installed + running, then pull in a goroutine so
		// the HTTP call returns immediately with progress streamed over SSE.
		go func() {
			if err := ensureOllama(req.Model, a); err != nil {
				a.slog("ERROR", "AI install failed: "+err.Error())
				a.hub.pub("ai-install", map[string]interface{}{
					"model":  req.Model,
					"status": "error",
					"error":  err.Error(),
					"done":   true,
				})
				return
			}
			a.slog("OK", "AI model installed: "+req.Model)
			a.hub.pub("ai-install", map[string]interface{}{
				"model":  req.Model,
				"status": "ready",
				"done":   true,
			})
			// Persist as the selected model
			llm := readLLMConfig()
			llm.Enabled = true
			llm.Model = req.Model
			_ = writeLLMConfig(llm.Enabled, llm.Model, llm.NoGPU)
		}()
		writeJSON(w, 202, map[string]string{"status": "started", "model": req.Model})
	})
}

// authCancel is polled by the device-flow loop; guarded by a.mu.

// detectGPU returns (vendor, model, vramGB). Best-effort across OSes. Always
// returns "unknown" rather than an error so the UI can still render the
// dropdown even on headless / unsupported systems.
func detectGPU() (string, string, int) {
	switch runtime.GOOS {
	case "windows":
		out, err := exec.Command("wmic", "path", "win32_VideoController", "get", "name,adapterram").Output()
		if err != nil {
			return "unknown", "", 0
		}
		line := ""
		for _, l := range strings.Split(string(out), "\n") {
			l = strings.TrimSpace(l)
			if l != "" && !strings.HasPrefix(l, "Name") && !strings.HasPrefix(l, "AdapterRAM") {
				line = l
				break
			}
		}
		if line == "" {
			return "unknown", "", 0
		}
		lower := strings.ToLower(line)
		vendor := "unknown"
		switch {
		case strings.Contains(lower, "nvidia"):
			vendor = "nvidia"
		case strings.Contains(lower, "amd"), strings.Contains(lower, "radeon"):
			vendor = "amd"
		case strings.Contains(lower, "intel"):
			vendor = "intel"
		}
		return vendor, line, 0
	case "linux":
		out, err := exec.Command("sh", "-c", "lspci | grep -i vga").Output()
		if err != nil {
			return "unknown", "", 0
		}
		line := strings.TrimSpace(strings.Split(string(out), "\n")[0])
		lower := strings.ToLower(line)
		vendor := "unknown"
		switch {
		case strings.Contains(lower, "nvidia"):
			vendor = "nvidia"
		case strings.Contains(lower, "amd"), strings.Contains(lower, "radeon"), strings.Contains(lower, "advanced micro"):
			vendor = "amd"
		case strings.Contains(lower, "intel"):
			vendor = "intel"
		}
		return vendor, line, 0
	case "darwin":
		out, err := exec.Command("sh", "-c", "system_profiler SPDisplaysDataType | grep 'Chipset Model' | head -1").Output()
		if err != nil {
			return "unknown", "", 0
		}
		line := strings.TrimSpace(strings.Split(string(out), ":")[1])
		return "apple", line, 0
	}
	return "unknown", "", 0
}

// itoa is a tiny strconv alternative to avoid an extra import in this file.
func itoa(n int) string {
	if n == 0 {
		return "0"
	}
	neg := n < 0
	if neg {
		n = -n
	}
	var b []byte
	for n > 0 {
		b = append([]byte{byte('0' + n%10)}, b...)
		n /= 10
	}
	if neg {
		b = append([]byte{'-'}, b...)
	}
	return string(b)
}
