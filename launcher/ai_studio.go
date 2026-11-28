package main

import (
	"encoding/json"
	"fmt"
	"net/http"
	"regexp"
	"strings"
	"time"
)

// Phase D: AI control-center routes. These sit on top of the existing
// ollama helpers in ai.go and reuse them exactly - the playground uses the
// same endpoint, model, and prompt-construction the game uses, so a model
// that works here works in-game (and vice versa).

// llmUserPreambleMax matches the mod-side LlmPromptBuilder cap.
const llmUserPreambleMax = 2000

// GET /api/ai/server - D1 status row data: dot+word, endpoint, memory,
// version, model count. One call paints the whole status row.
func aiServerHandler(a *App, w http.ResponseWriter, r *http.Request) {
	llm := readLLMConfig()
	st := aiStatus()
	running := st.OllamaRunning
	word := "OFFLINE"
	if running {
		if llm.Enabled {
			word = "RUNNING"
		} else {
			word = "IDLE"
		}
	}
	writeJSON(w, 200, map[string]interface{}{
		"word":     word,
		"endpoint": llm.Endpoint,
		"enabled":  llm.Enabled,
		"model":    llm.Model,
		"models":   st.Models,
		"version":  st.OllamaVersion,
		"latest":   st.OllamaLatestVersion,
		"update":   st.OllamaUpdateAvail,
		"cliPath":  st.CliPath,
		"gpuMode":  llm.GPUMode,
		"autostart": llmAutoStart(),
	})
}

// POST /api/ai/server - D1 Start/Stop/Restart verbs + auto-start toggle.
func aiServerControlHandler(a *App, w http.ResponseWriter, r *http.Request) {
	var req struct {
		Action string `json:"action"` // start|stop|restart
	}
	if err := readBody(r, &req); err != nil || req.Action == "" {
		writeJSON(w, 400, map[string]string{"error": "action required"})
		return
	}
	switch req.Action {
	case "start":
		if _, err := ollamaModels(); err == nil {
			writeJSON(w, 200, map[string]interface{}{"ok": true, "already": true})
			return
		}
		go func() {
			if err := ensureOllama(readLLMConfig().Model, a); err != nil {
				a.slog("ERROR", "AI start: "+err.Error())
			}
		}()
		writeJSON(w, 202, map[string]string{"status": "starting"})
	case "restart":
		go func() {
			if err := restartOllama(a); err != nil {
				a.slog("ERROR", "AI restart: "+err.Error())
			}
		}()
		writeJSON(w, 202, map[string]string{"status": "restarting"})
	case "stop":
		cmd, _ := runningOllama.snapshot()
		if cmd != nil && cmd.Process != nil {
			_ = cmd.Process.Kill()
			runningOllama.clear()
			writeJSON(w, 200, map[string]bool{"ok": true})
			return
		}
		// Not ours to kill (user-started service): say so plainly.
		writeJSON(w, 409, map[string]string{"error": "Ollama was not started by the launcher; stop it from its tray icon"})
	default:
		writeJSON(w, 400, map[string]string{"error": "action must be start|stop|restart"})
	}
}

// POST /api/ai/autostart - toggle "start Ollama with the launcher".
func aiAutoStartHandler(a *App, w http.ResponseWriter, r *http.Request) {
	var req struct {
		Enabled bool `json:"enabled"`
	}
	if err := readBody(r, &req); err != nil {
		writeJSON(w, 400, map[string]string{"error": err.Error()})
		return
	}
	llm := readLLMConfig()
	llm.AutoStart = req.Enabled
	if err := saveJSON(llmConfigPath(), llm); err != nil {
		writeJSON(w, 500, map[string]string{"error": err.Error()})
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func llmAutoStart() bool {
	return readLLMConfig().AutoStart
}

// DELETE-less env: POST /api/ai/delete-model with {"model": tag}
func aiDeleteModelHandler(a *App, w http.ResponseWriter, r *http.Request) {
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
	if _, err := ollamaModels(); err != nil {
		writeJSON(w, 503, map[string]string{"error": "Ollama is offline"})
		return
	}
	if err := ollamaDeleteModel(req.Model); err != nil {
		writeJSON(w, 502, map[string]string{"error": err.Error()})
		return
	}
	// If the deleted model was the active one, fall back to the default.
	llm := readLLMConfig()
	if llm.Model == req.Model {
		llm.Model = "qwen2.5:1.5b"
		_ = saveJSON(llmConfigPath(), llm)
	}
	a.slog("OK", "deleted model "+req.Model)
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// POST /api/ai/chat - D4 playground. Uses the game's EXACT pipeline:
// endpoint from llm.json, model from llm.json, prompt shape from
// LlmPromptBuilder (mirrored server-side in playgroundPrompt).
func aiChatHandler(a *App, w http.ResponseWriter, r *http.Request) {
	var req struct {
		Message string `json:"message"`
		Model   string `json:"model"` // optional override for "Test" flows
	}
	if err := readBody(r, &req); err != nil || strings.TrimSpace(req.Message) == "" {
		writeJSON(w, 400, map[string]string{"error": "message required"})
		return
	}
	llm := readLLMConfig()
	model := req.Model
	if model == "" {
		model = llm.Model
	}
	if !validModelName(model) {
		writeJSON(w, 400, map[string]string{"error": "invalid model name"})
		return
	}
	prompt := playgroundPrompt(req.Message)
	start := time.Now()
	body := map[string]interface{}{
		"model":  model,
		"prompt": prompt,
		"stream": false,
		"options": map[string]interface{}{
			"num_predict": 128,
		},
	}
	if strings.ToLower(llm.GPUMode) == "cpu" {
		body["options"].(map[string]interface{})["num_gpu"] = 0
	}
	raw, err := postJSONRaw(llm.Endpoint+"/api/generate", body)
	ms := time.Since(start).Milliseconds()
	if err != nil {
		writeJSON(w, 200, map[string]interface{}{"ok": false, "ms": ms, "error": plainOllamaError(err.Error())})
		return
	}
	var out struct {
		Response string `json:"response"`
	}
	_ = jsonDecodeBytes(raw, &out)
	writeJSON(w, 200, map[string]interface{}{
		"ok": true, "ms": ms, "reply": strings.TrimSpace(out.Response),
		"tokens": approximateTokens(out.Response), "model": model,
	})
}

// GET /api/ai/prompt-preview - D4/D5: exactly what the game will send.
func aiPromptPreviewHandler(a *App, w http.ResponseWriter, r *http.Request) {
	llm := readLLMConfig()
	writeJSON(w, 200, map[string]interface{}{
		"systemPrompt": buildGameSystemPrompt(),
		"userPreamble": llm.UserPreamble,
		"model":        llm.Model,
		"endpoint":     llm.Endpoint,
	})
}

// GET+POST /api/ai/instructions - D5 user preamble editor.
func aiInstructionsHandler(a *App, w http.ResponseWriter, r *http.Request) {
	llm := readLLMConfig()
	if r.Method == http.MethodPost {
		var req struct {
			UserPreamble string `json:"userPreamble"`
		}
		if err := readBody(r, &req); err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		if len(req.UserPreamble) > llmUserPreambleMax {
			writeJSON(w, 400, map[string]string{"error": fmt.Sprintf("instructions exceed %d characters", llmUserPreambleMax)})
			return
		}
		llm.UserPreamble = req.UserPreamble
		if err := saveJSON(llmConfigPath(), llm); err != nil {
			writeJSON(w, 500, map[string]string{"error": err.Error()})
			return
		}
		a.slog("OK", "player instructions saved ("+itoa(len(llm.UserPreamble))+"/2000 chars)")
		writeJSON(w, 200, map[string]interface{}{"ok": true, "chars": len(llm.UserPreamble)})
		return
	}
	writeJSON(w, 200, map[string]interface{}{
		"userPreamble": llm.UserPreamble,
		"max":          llmUserPreambleMax,
	})
}

// GET /api/ai/capability - D6 tier badges + diagnostics rows.
//
// P2.3 (ONE BRAIN): reads the mod's exported tiers.json (the single
// source of truth) and computes the tier with the SAME regexes the
// in-game ModelQualityGate uses. The old substring table disagreed
// with the in-game gate (a 70b model read VERIFIER in-game, "T3 top
// tier" here). Falls back to the embedded mirror when the mod hasn't
// exported yet (fresh install, game never booted).
func aiCapabilityHandler(a *App, w http.ResponseWriter, r *http.Request) {
	llm := readLLMConfig()
	st := aiStatus()

	tiers := loadTiersTable()
	tier := tierForModel(llm.Model, tiers)
	unlocks := tierUnlocks(tier, tiers)
	next := tierNext(tier, tiers)

	writeJSON(w, 200, map[string]interface{}{
		"tier": tier,
		"unlocks":   unlocks,
		"nextTier":  next,
		"checks": []map[string]interface{}{
			{"label": "Ollama service", "ok": st.OllamaRunning, "fix": "Start it from the status row above"},
			{"label": "Model installed", "ok": len(st.Models) > 0, "fix": "Install a curated model below"},
			{"label": "Active model selected", "ok": llm.Model != "", "fix": "Pick a model"},
			{"label": "AI enabled in game", "ok": llm.Enabled, "fix": "Toggle ENABLED on"},
		},
	})
}

// tierTable is the parsed tiers.json — the mod's exported tier table.
type tierTable struct {
	Tiers []struct {
		ID      string   `json:"id"`
		Name    string   `json:"name"`
		Regexes []string `json:"regexes"`
		Unlocks []string `json:"unlocks"`
	} `json:"tiers"`
}

// embeddedTiers mirrors the mod's ModelQualityGate table for the
// no-export-yet fallback. Must stay in sync — the ModTiersContractTest
// (mod side) + gate_all.py pin the file shape.
func embeddedTiers() *tierTable {
	return &tierTable{Tiers: []struct {
		ID      string   `json:"id"`
		Name    string   `json:"name"`
		Regexes []string `json:"regexes"`
		Unlocks []string `json:"unlocks"`
	}{
		{"KNOWLEDGE", "Knowledge", []string{".*"}, []string{"component mechanics", "circuit library", "chat", "mentor"}},
		{"VERIFIER", "Verifier", []string{".*(7b|8b|9b|10b).*", ".*:(7|8|9|10)b?.*"}, []string{"everything in Knowledge", "circuit inspection (INSPECT_CIRCUIT)"}},
		{"DESIGNER", "Designer", []string{".*(12b|13b|14b).*", ".*nemo.*", ".*70b.*"}, []string{"everything in Verifier", "template-matched circuit design (BUILD_CIRCUIT)"}},
	}}
}

// loadTiersTable reads the mod's tiers.json; falls back to the embedded
// mirror when missing/corrupt.
func loadTiersTable() *tierTable {
	var t tierTable
	if err := loadJSON(tiersConfigPath(), &t); err != nil || len(t.Tiers) == 0 {
		return embeddedTiers()
	}
	return &t
}

// tierForModel maps a model tag to the highest tier whose regexes match.
// Order: last tier in the table wins (the table is ascending).
func tierForModel(model string, t *tierTable) string {
	m := strings.ToLower(strings.TrimSpace(model))
	tier := "KNOWLEDGE"
	for _, tr := range t.Tiers {
		for _, rx := range tr.Regexes {
			re, err := regexp.Compile("(?i)" + rx)
			if err != nil {
				continue
			}
			if re.MatchString(m) {
				tier = tr.ID
				break
			}
		}
	}
	return tier
}

func tierUnlocks(tier string, t *tierTable) []string {
	for _, tr := range t.Tiers {
		if tr.ID == tier && len(tr.Unlocks) > 0 {
			return tr.Unlocks
		}
	}
	return []string{"Basic chat + mentor tips"}
}

func tierNext(tier string, t *tierTable) string {
	idx := -1
	for i, tr := range t.Tiers {
		if tr.ID == tier {
			idx = i
			break
		}
	}
	switch {
	case idx >= 0 && idx < len(t.Tiers)-1:
		next := t.Tiers[idx+1]
		return "Install a model matching " + strings.Join(next.Regexes, " or ") + " to unlock " + next.ID
	default:
		return "Top tier - everything unlocked"
	}
}

// plainOllamaError strips connection-refused noise into a human sentence.
func plainOllamaError(s string) string {
	if strings.Contains(s, "connection refused") {
		return "Ollama is not running - start it from the status row"
	}
	return s
}

func approximateTokens(s string) int {
	return len(s) / 4
}

func jsonDecodeBytes(b []byte, v interface{}) error {
	return json.Unmarshal(b, v)
}

// playgroundPrompt mirrors the game-side LlmPromptBuilder flow: system
// prompt + optional user preamble + the player's message.
func playgroundPrompt(message string) string {
	llm := readLLMConfig()
	sb := strings.Builder{}
	sb.WriteString(buildGameSystemPrompt())
	if strings.TrimSpace(llm.UserPreamble) != "" {
		sb.WriteString("\n\n# Player instructions\n")
		sb.WriteString(strings.TrimSpace(llm.UserPreamble))
	}
	sb.WriteString("\n\nPlayer: ")
	sb.WriteString(message)
	return sb.String()
}

// buildGameSystemPrompt is a faithful server-side mirror of the opening
// block LlmPromptBuilder sends (see mod source). Kept in one place so the
// playground preview is the game's prompt, not an approximation.
func buildGameSystemPrompt() string {
	return "You are the Voidfall assistant inside a Minecraft client. Answer short and concrete. Prefer JSON actions from the documented schema when the player asks you to do something."
}
