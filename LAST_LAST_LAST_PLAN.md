# Voidfall — AI & Launcher Polish Plan

Session: 2026-08-30 (Sat)
Branch: master
Status: **planning only — not yet executed**

---

## Context

We just shipped v4.1.0 (AI expansion: 17 actions, PLAN sub-task chains, 6 service classes, 5-model launcher list, 25 schematics with block data, 176 tests passing, full clean build green). User wants to round it out with:

1. **Ollama settings UI** — GPU backend toggle (no-GPU / CUDA / ROCm / Vulkan), in both in-game and launcher
2. **AI model options** — better launcher list, model-update flow, in-game model management
3. **General polish** — error UX, system prompt, command help
4. **Smart system prompt** — name the AI "Voidfall", tell it the active model, include player context + command help + behavior rules

User said: write the plan to this file. Don't run anything yet. They'll come back to it in a new session/model.

---

## What we have today (don't re-explore)

**Mod (Java):**
- `com.voidclient.ai.AiOrchestrator` — state machine, 17 actions, PLAN, tick-driven
- `com.voidclient.ai.AiAction` (enum) — 17 values
- `com.voidclient.ai.AiCommand` — JSON parser, `subActions` list for PLAN
- `com.voidclient.ai.CrafterService` — ~50 vanilla recipes
- `com.voidclient.ai.FollowService` — re-path to named player
- `com.voidclient.ai.FishService` — cast rod + recall
- `com.voidclient.ai.SleepService` — find bed, sleep
- `com.voidclient.ai.ArmorService` — equip best per slot
- `com.voidclient.ai.AnimalService` — breed nearest pair
- `com.voidclient.ai.BlueprintPlacer` — schematic placer with speed modes + undo
- `com.voidclient.ai.SchematicLibrary` — 35 metadata entries, 25 with block data
- `com.voidclient.ui.AiChatScreen` — in-game chat overlay, command history, persistence
- `com.voidclient.ui.BrowserOverlay` — MCEF browser
- `com.voidclient.config.VoidConfig` — JSON config (config.json)

**Launcher (Go):**
- `launcher/ai.go` — Ollama install/serve/pull, llm.json read/write
- `launcher/routes.go` — HTTP API for AI
- `launcher/ui/` — embedded HTML/CSS/JS for launcher UI

**Current GPU config:**
- `llm.json` has `noGpu: bool` (used to add `num_gpu: 0` to Ollama requests)
- `voidclient/config.json` does NOT have a GPU field — the mod's `LLMBridge` sends requests with no GPU hint
- Launcher invokes `ollama serve` with no env vars (defaults to whatever GPU is detected)

---

## Six batches, ordered by value

### Batch 1 — GPU backend + no-GPU toggle (~30 min)

**Mod side:**
- Add to `VoidConfig`:
  ```java
  public String llmGpuMode = "auto";  // "auto" | "cpu" | "cuda" | "rocm" | "vulkan"
  public int llmGpuLayers = -1;        // -1 = all, 0 = none, N = first N layers
  ```
- In `SettingsUI` Visuals tab, add an "LLM GPU" dropdown next to the AI section:
  - AUTO (recommended)
  - CPU ONLY (slow, no GPU)
  - NVIDIA CUDA
  - AMD ROCm
  - INTEL/AMD Vulkan
- The mod writes its selection to `config.json` (no mod-side GPU actually applied — just persisted for the launcher's reference)
- Add `POST /api/ai/gpu` to the launcher — sets the mod's GPU mode in `voidclient/config.json`

**Launcher side:**
- Add to `llm.json`:
  ```go
  type LLMConfig struct {
      ...
      GPUMode   string `json:"gpuMode"`   // "auto" | "cpu" | "cuda" | "rocm" | "vulkan"
      GPULayers int    `json:"gpuLayers"`
  }
  ```
- When launching `ollama serve`, set env vars based on the selection:
  - `cpu` → no env vars
  - `cuda` → `CUDA_VISIBLE_DEVICES=0`
  - `rocm` → `HSA_OVERRIDE_GFX_VERSION=10.3.0` (default for RDNA2)
  - `vulkan` → no env vars (Ollama picks Vulkan automatically when CUDA/ROCm absent)
- New API endpoint `POST /api/ai/gpu` with body `{mode, layers}` — saves to llm.json + applies to running Ollama if possible
- `GET /api/ai/gpu/detect` — runs `wmic` (Windows) or `lspci` (Linux) / `system_profiler` (mac) to detect GPU vendor, returns `{vendor, model, vram}`

**Settings UI (launcher):**
- Add GPU section to AI page with: detected GPU card, dropdown for backend, slider for layers-to-offload, "APPLY" button

### Batch 2 — Rich system prompt (~45 min)

**File:** `src/main/java/com/voidclient/ai/AiOrchestrator.java`, method `buildSystemPrompt()`.

Replace the current minimal prompt with:

```
You are Voidfall, the AI co-pilot for the Voidfall Minecraft mod.
You are running locally via Ollama using model {model_tag}.

# Player context
- Username: {player_name}
- Position: ({x}, {y}, {z}) in {dimension}
- Biome: {biome}
- Time of day: {time_of_day}
- Health: {hp}/{max_hp}  Hunger: {hunger}/20
- Currently: {on_server | in_singleplayer | in_combat | sleeping}
- Held item: {held_item}

# Available modules
[list from ModuleManager]
- KillAura (combat, power 0-5)
- Nuker (mining, power 0-5)
- VeinMiner (chops connected logs/ores)
- AutoTool (auto-equip best tool)
- Scaffold (walk-and-place)
- Freecam (camera detach)
- etc.

# Available schematics
[from SchematicLibrary.getNamesForPrompt()]

# Available recipes
[from CrafterService.RECIPES — names only]

# Commands the player can type
/voidfall ai on|off|cancel|status|ask|models|doctor
/voidfall browser open|close|navigate
/voidfall blueprint status|cancel
[;]              Open AI chat overlay (default key)
[B]              Open browser
[X]              Close browser
[G]              Cycle browser quality

# Behavior rules
- Respond with JSON only. No prose, no markdown, no explanation.
- Be concise. The player is in the middle of a game.
- For multi-step goals, use PLAN with a `steps` array.
- Confirm destructive actions ("break your castle") with ASK_CLARIFY first.
- If you don't know an answer, say ASK_CLARIFY. Never invent.
- You never act on the world directly; each action delegates to a module or service.
- Safety: refuse to fly/teleport/creative on multiplayer servers.

# Response format
Single action: {"action":"...","key":"value",...}
Plan:           {"action":"PLAN","steps":[{...},{...}]}
Clarification:  {"action":"ASK_CLARIFY","question":"..."}
Refusal:        {"action":"NO_OP","reason":"..."}
```

New helper `getPlayerContext()` that builds the player-context block.
Inject the model tag from `model` field in config.

### Batch 3 — Error UX + clipboard (~30 min)

**Mod side:**
- In `NotificationManager`, add `getLastErrors(int n)` returning the last N error messages
- In `AiChatScreen`, add a `/errors` slash command that shows recent errors
- Add a "Copy" button on each error toast
- New command `/voidfall ai doctor`:
  - Checks `LLMBridge` reachability (HTTP GET /api/tags)
  - Verifies the configured model is loaded
  - Reports: Ollama running (yes/no), Model loaded (yes/no), Last error, Network reachable, Module list, Schematic count
  - Outputs as a status table in chat

**Launcher side:**
- On every ERROR/FAIL log line, render a "COPY" button
- New endpoint `GET /api/logs/recent?level=ERROR&limit=20`
- LLM-doctor-equivalent in launcher: `GET /api/ai/doctor` returns same diagnostic as the mod, for the launcher status bar

### Batch 4 — Model management in-game + Ollama update (~45 min)

**Mod side:**
- New command `/voidfall ai models` — lists installed Ollama models (via HTTP GET /api/tags on the Ollama endpoint)
- `LLMBridge` exposes `getInstalledModels()` that hits `/api/tags`
- Command output: model name, size, modified date, quantization
- `/voidfall ai use <model>` — switches the active model and saves to config

**Launcher side:**
- `POST /api/ai/update-ollama`:
  - Windows: `winget upgrade Ollama.Ollama`
  - macOS: `brew upgrade ollama`
  - Linux: re-runs the install script
- Streams progress via SSE like the install endpoint
- After install, restarts the Ollama service
- On launcher startup, check Ollama version against latest; show "UPDATE AVAILABLE" pill if outdated

### Batch 5 — Retry + warmup (~20 min)

**Mod side:**
- `LLMBridge.query()` retries 3 times with exponential backoff (1s, 2s, 4s) on connection failure
- `LLMBridge.warmup()` sends a 1-token "ping" request, caches success for 5 minutes
- `AiOrchestrator.onChatMessage()` calls `warmup()` if cache is cold
- `NotificationManager` shows "Warming up AI (first request takes longer)..." toast

### Batch 6 — General polish (~30 min)

- **SettingsUI**: F1 key opens a keybind help overlay (modal with full list)
- **AiChatScreen**: word-wrap long messages instead of hard-truncating
- **BrowserOverlay**: show document title above the URL bar in small font
- **BlueprintPlacer**: render a thin progress bar (1px) at top of screen while running
- **HudOverlay**: show "AI: qwen2.5:1.5b" in the corner when orchestrator is enabled
- **NotificationManager**: all toasts get an "X" dismiss button
- **All null-unsafe paths**: recheck for missing null guards after the AI expansion

---

## File-by-file change list

| File | Batches | Change |
|---|---|---|
| `config/VoidConfig.java` | 1 | add `llmGpuMode`, `llmGpuLayers` |
| `ui/SettingsUI.java` | 1, 6 | GPU dropdown in Visuals; F1 keybind help overlay |
| `ai/LLMBridge.java` | 1, 5 | retry/backoff, warmup, GPU params in HTTP body |
| `ai/AiOrchestrator.java` | 2 | rewrite `buildSystemPrompt()`, add `getPlayerContext()` |
| `notification/NotificationManager.java` | 3, 6 | `getLastErrors()`, X-dismiss on toasts |
| `ui/AiChatScreen.java` | 3, 6 | `/errors` command, copy button, word-wrap |
| `command/VoidCommand.java` | 3, 4 | `/voidfall ai doctor`, `/voidfall ai models`, `/voidfall ai use` |
| `ui/BrowserOverlay.java` | 6 | document title in address bar |
| `ai/BlueprintPlacer.java` | 6 | thin progress bar in HUD |
| `ui/HudOverlay.java` | 6 | show "AI: <model>" in corner |
| `launcher/ai.go` | 1, 4 | GPU detection, gpu mode env vars, update-ollama endpoint |
| `launcher/routes.go` | 1, 4 | `/api/ai/gpu`, `/api/ai/gpu/detect`, `/api/ai/update-ollama` |
| `launcher/ui/index.html` | 1 | GPU section in AI page |
| `launcher/ui/app.js` | 1 | render GPU section, apply handler |
| `launcher/ui/app.css` | 1 | GPU section styles |

---

## Estimated total

- Batch 1: 30 min
- Batch 2: 45 min
- Batch 3: 30 min
- Batch 4: 45 min
- Batch 5: 20 min
- Batch 6: 30 min
- **Total: ~3.5h** if no surprises, ~5h with polish/debug

---

## Things explicitly out of scope

- **Voice input** (sending voice commands to the AI) — needs a STT dependency, not requested
- **Multi-language AI responses** — the LLM handles this, we just feed it the player's language
- **Cloud LLM backends** (OpenAI, Anthropic) — user previously said "Ollama only" for v4.0
- **Training/fine-tuning** — out of scope for a mod
- **Mod-side Ollama install** — would require bundling a ~1GB binary in the mod jar; keep install in launcher

---

## Risks

- **GPU detection on Linux/headless** is flaky — fallback to "auto" and let Ollama pick
- **Mod-side vs launcher-side config split** for GPU mode is awkward — pick one canonical home. Recommendation: **launcher is canonical**, mod reads from `voidclient/config.json` on launch
- **System prompt could exceed Ollama context window** with too much context. Monitor length; trim if needed
- **Ollama update via winget requires user to have winget** — check for winget first, fallback to manual download link

---

## Order to execute

1. Batch 2 first (system prompt) — biggest user-facing impact, touches one file
2. Batch 1 (GPU toggle) — biggest "user control" addition
3. Batch 5 (retry/warmup) — small, fixes a real UX bug
4. Batch 3 (error UX) — small, builds on existing toast system
5. Batch 4 (model management) — biggest surface area, most new code
6. Batch 6 (polish) — last, quick wins, ships the release
