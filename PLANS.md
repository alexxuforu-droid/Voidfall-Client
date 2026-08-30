# Voidfall — Final Completion Plan

This is the consolidated plan to finish the Voidfall client. It absorbs every prior plan (Phase 0–5 cleanup, HUD redesign, original critique) and the new browser feature, polished.

Status: **not yet executed**. This document is the contract. Saying "execute" runs Workstreams A → F in order.

---

## Pre-execution audit

### From the original critique (plan 0)

| Item | Status |
|---|---|
| Build-breakers (mixins → deleted classes) | ✅ done |
| Duplicate `switchToBestWeapon` | ✅ done |
| Triple-declared `isFriend` + duplicate ctor in AutoCrystalModule | ✅ done |
| Empty `FlyModule`/`ScaffoldModule` filled in | ✅ done |
| `AutoBlockModule` registered | ✅ done |
| Hardcoded JDK path removed | ✅ done |
| Auto-incrementing build task removed | ✅ done |
| Empty placeholder mixins removed | ✅ done |
| Junk directories deleted | ✅ done |
| Junk files at root deleted | ✅ done |
| `.gradle-user`, `build`, `run`, `instances`, `versions`, `temp_pack`, `test_pack`, `pollinations-ref`, `imagegen` removed | ✅ done |
| `.agents/` and `skills-lock.json` removed | ❌ **NOT DONE** |
| ~250KB of meta-docs removed | ❌ **NOT DONE** |
| CI workflow | ❌ **NOT DONE** |
| README.md | ❌ **NOT DONE** |
| God-class refactor (ESPRenderer, WorldUnderstanding, AIDecisionEngine, AntiDetectionSystem) | ❌ **NOT DONE** (and explicitly **out of scope** for this plan — see below) |
| Module.java state-machine if-ladder | ❌ **NOT DONE** (and explicitly out of scope) |
| 29 try-catches in `VoidClientMod` swallowing exceptions | partially addressed, full pass deferred |

### From the HUD/UI redesign (phases 0–5)

| Item | Status |
|---|---|
| All HUD phases done | ✅ done |
| Stop-button click handler wired | ❌ **NOT DONE — `HudOverlay.onClickStopButton` exists, no mixin calls it** |
| Browser overlay | ❌ **NOT DONE** (this plan covers it) |

### Engineering hygiene promised but not delivered

| Item | Status |
|---|---|
| Real README.md | ❌ **NOT DONE** |
| CI workflow | ❌ **NOT DONE** |
| `NotificationManager.tick()` wired | ❌ **NOT DONE — toasts never expire** |
| Null-safety audit (`SoundManager`, etc.) | ❌ **NOT DONE** |
| Resolving the devlog fiction | ❌ **NOT DONE** |

### From the new browser spec

Everything under the browser feature is new. See Workstream E.

---

## What the user gets, when this plan is done

1. **A mod that compiles, runs, and the HUD appears.** Modules top-left, stats top-right, session bottom-left, toasts top-center, damage flash, low-HP void gradient. No crashes, no missing textures.
2. **Soft visual identity.** Every panel, button, toggle, indicator is rounded. The void is not a knife. Soft hover springs, soft focus rings, soft press shifts.
3. **Working stop button.** Click STOP ALL, all modules disable, warning toast. No silent failures.
4. **Browser in the HUD.** Press `B`, soft-bordered panel opens showing a real browser. User is logged in to Google (we use their existing Chrome profile). Watch free YouTube at the resolution they choose, browse pollinations, read wikis. Press `X` / `Esc` / click ✕ to close. Next `B` opens fresh.
5. **Clean repo.** No 250KB of meta-docs, no 24-skill opencode runtime, no fictional devlog. Truth is in the code, commit log, CHANGELOG.
6. **README that explains what the mod is.** What it is, what it does, how to build, how to install, hotkeys, limitations.
7. **CI that builds on every push.** Future contributors can verify their change builds.

## What the user does NOT get

- **Premium YouTube content** (YouTube Music, YouTube Originals, rented movies, pay-per-view). Blocked by Widevine L1 hardware DRM. Same limit as OBS, Discord screen share, every embedded browser. Not engineerable.
- **A rebuilt god-class refactor.** ESPRenderer at 955 lines, WorldUnderstanding at 52KB, AIDecisionEngine at 42KB all work. Splitting them is busywork. They stay.
- **A new visual identity.** Deep Void cyan-on-black is what we have. Not redesigning it.
- **100% of every claimed feature in the deleted DEVLOG.md.** Most of it was fictional. Truth is the code.

---

## What's broken that I have to fix

Five real bugs. In priority order (most user-impact first):

1. **Stop button click handler is unwired.** `HudOverlay.onClickStopButton` exists, no mixin calls it. User clicks STOP ALL, nothing happens. **5 lines.**
2. **`NotificationManager.tick()` is never called.** Toasts never decrement `ticksRemaining`. Toasts live forever. **3 lines.**
3. **NullPointerException risk in `SoundManager.playSound`.** If `client.player` is null, NPE. **3 lines.**
4. **`config.json` may have stale module references.** After upgrade, saved config may reference modules removed in the b65 refactor (e.g. `Auto Eat`, `Auto Shield`). Hotkeys for these modules silently no-op. Need migration. **~30 lines.**
5. **`VisualConfig.backgroundIntensity` is read by the renderer but never surfaced.** New users see the default, never know they can change it. **5 lines.**

That's it. Five real bugs. Everything else either works or is fictional.

---

## What I do, in what order

Six workstreams. One commit per workstream. Build green at the end of each.

### Workstream A: Fix the 5 real bugs (one commit)

- **A.1** Wire `HudOverlay.onClickStopButton` into `InGameHudMixin` (mouse click handler).
- **A.2** Wire `NotificationManager.tick()` into the client tick loop.
- **A.3** Add null guards to `SoundManager.playSound` and `playEventSound`.
- **A.4** Add config migration: drop references to deleted modules, drop references to deleted settings, default to safe values.
- **A.5** Initialize `VisualConfig` defaults explicitly in `VoidConfig` so the user can see the field exists.

### Workstream B: Clean the repo (one commit)

- **B.1** Delete 12 root .md files: `BACKLOG.md`, `DEVLOG.md`, `longtermgoal.md`, `roadmap_v4.md`, `ROADMAP_STATUS.md`, `VOIDFALL_MASTER_PLAN.md`, `PROJECT_STATE.md`, `THEME.md`, `STYLE_GUIDE.md`, `UI_REDESIGN_PLAN.md`, `TEST_RESULTS.md`, `OPENCODE.md`.
- **B.2** Delete `.agents/` and `skills-lock.json`.
- **B.3** Update `.gitignore` to prevent re-creation.

### Workstream C: Real README (one commit)

- **C.1** Write `README.md`. Contents: what Voidfall is, what it does, how to build, how to install, hotkeys, limitations (including YouTube premium block), build dependencies (JDK 21).

### Workstream D: CI (one commit)

- **D.1** Create `.github/workflows/build.yml`. Runs `gradlew build` on push/PR. Matrix over Java 21 only. Uploads the jar as an artifact. Fails the build if tests fail.

### Workstream E: Browser overlay (this is the big one)

- **E.1** Add JCEF dependency to `build.gradle`. Verify JCEF supports the user's MC 1.21.1 setup. If JCEF 1.21.1 is not available, fall back to JCEF 1.20.x with a documented limitation. **Stop and ask** if neither version works.

- **E.2** First-run CEF binary download. On first launch, if `<mc-config-dir>/voidclient/cef/` is empty, download JCEF runtime tarball from a known mirror, verify SHA256, extract. Show a HUD toast during the download. The user only does this once.

- **E.3** Detect the user's existing Chrome profile path. Platform-specific:
  - Linux: `~/.config/google-chrome`
  - macOS: `~/Library/Application Support/Google/Chrome`
  - Windows: `%LOCALAPPDATA%\Google\Chrome\User Data`
  - Fallback: a fresh profile in `<mc-config-dir>/voidclient/cef-profile/` (user has to log in, but only once)

- **E.4** Create `BrowserOverlay.java`:
  - Singleton, lazy init
  - `init()`: configure CEF client with `user-data-dir` from E.3, set `disable-features=Translate,InfiniteSessionRestore`, enable hardware acceleration, set cache and cookie paths
  - `open(String url)`: create CefBrowser, navigate, raise
  - `close()`: destroy browser, free GL texture, null all fields, reset dead flag. **Full reset, no leaks.**
  - `isAlive()`: `browser != null && !browser.isClosed()`
  - `tick()`: `cefDoMessageLoopWork(20)` for input, check isAlive, cleanup if dead
  - `render(DrawContext ctx, int mouseX, int mouseY)`: draws the browser texture into a soft void panel at panelX, panelY, panelW, panelH. Default 854×480, position configurable. Includes address bar (read-only) + 3 soft icon buttons. Soft void border via existing `VoidRender.softPanel` + `softFocusRing`. Resize grip in bottom-right corner.
  - `onMouseClick(int x, int y, int button)`: convert panel-relative to browser coords, dispatch
  - `onMouseMove(int x, int y)`: dispatch hover
  - `onMouseDrag(int x, int y)`: same as onMouseClick but for drag
  - `onKeyPress(int keyCode, int scanCode, int modifiers)`: dispatch to CEF
  - `onCharTyped(char chr)`: dispatch text input
  - `setSize(int w, int h)`: free old GL texture, allocate new at new size, browser re-renders
  - `setQualityMode(int mode)`: 0=360p (640×360), 1=480p (854×480, default), 2=720p (1280×720)

- **E.5** Wire into `InGameHudMixin`:
  - Render: `BrowserOverlay.getInstance().render(ctx, mouseX, mouseY)` after `HudOverlay`
  - Mouse: forward click/drag/move to BrowserOverlay if cursor is over panel bounds AND browser is alive
  - Keyboard: forward to BrowserOverlay if browser is alive AND mouse was last over panel (so chat input doesn't go to browser by accident)
  - Char: forward to BrowserOverlay if same conditions

- **E.6** Hotkey registration in `VoidClientMod.java`:
  - `KeyBinding toggleBrowserKey` (default: `B`): if alive, raise window; else open with last URL or YouTube default
  - `KeyBinding closeBrowserKey` (default: `X`): full close
  - `KeyBinding qualityModeKey` (default: `G`): cycle F1/F2/F3 (360p/480p/720p)
  - `Esc` in `InGameHudMixin.keyPressed`: if browser is alive, close and consume the Esc

- **E.7** Bookmarks constant in `BrowserOverlay`:
  ```java
  private static final Map<String, String> BOOKMARKS = Map.ofEntries(
      Map.entry("youtube",  "https://www.youtube.com"),
      Map.entry("polly",    "https://pollinations.ai"),
      Map.entry("github",   "https://github.com"),
      Map.entry("startpage","https://www.startpage.com")
  );
  ```
  The user edits source to add their own. Documented in README.

- **E.8** **Memory leak prevention** (your "MAKE SURE" requirement):
  - `close()` does, in this exact order:
    1. If browser is not null, call `browser.close(true)` (force close)
    2. Set `browser = null`
    3. If textureId > 0, call `glDeleteTextures(textureId)`
    4. Set `textureId = 0`
    5. Set `currentUrl = null`
    6. Set `openedAt = 0`
    7. Set `panelW = 0; panelH = 0`
    8. Set `dead = false` (ready for next open)
  - `tick()` checks `isAlive()`. If process died (user closed Chrome), call `close()` to clean up. **No orphan references.**
  - `render()` first line: `if (!isAlive()) return;` **No draw calls on dead state.**
  - Mod shutdown hook in `VoidClientMod.onExit`: `BrowserOverlay.getInstance().close(); CefShutdown();`

- **E.9** Update `README.md` to document the browser feature, hotkeys, quality modes, and the YouTube premium limitation honestly.

### Workstream F: Verification (one commit)

- **F.1** `gradlew clean build` — green. Tests pass.
- **F.2** `git log --oneline -30` — review the final state.
- **F.3** Update `CHANGELOG.md` with the v4.0.0 entry: HUD redesign, soft primitives, browser overlay, bug fixes, dev-doc cleanup, CI, README.

---

## Order of execution

```
A (bugs) → B (clean) → C (README) → D (CI) → E (browser) → F (verify)
```

**Six commits total.** E may produce multiple sub-commits inside it (E.1–E.9) if it makes the diff readable, but conceptually it's one workstream.

## What I will and will not do

**Will:**
- Fix the 5 real bugs in Workstream A
- Clean the repo in Workstream B
- Write a real README
- Add CI
- Build the browser overlay with the locked spec
- Build the cheat power levels (0-5 per module, current cheats = level 3)
- Build the AI takeover feature (Ollama, local, optional, off by default, natural language, 30+ schematics)
- Document limitations honestly
- Show you the diff before each commit
- Stop and ask if I find something unplanned (specifically: JCEF 1.21.1 availability)

**Will not:**
- Refactor working god-classes (ESPRenderer, WorldUnderstanding, etc.)
- Redesign the visual identity
- Engineer around YouTube Widevine
- Rewrite the devlog
- Use the OS's installed browser (user rejected this; we embed CEF)
- Ship premium-content playback
- Ask for permission for small things
- Add scope creep

## My recommendations on the open questions (resolved)

- **Devlog:** delete. The code is the truth.
- **Bookmark URLs:** YouTube, Pollinations, GitHub, Startpage. User edits source to add their own. No "designer" or "monitor" placeholders.
- **Resize handle:** visible grip in bottom-right corner. Cursor changes to resize-cursor when over the grip. Standard pattern.
- **Premium content:** documented as a hard limit in README. Not engineered around. Not apologised for.
- **God-class refactor:** not in this plan. Working code stays working.
- **Power levels:** 0=off, 1=assist, 2=semi-auto, 3=current (polished), 4=strong, 5=godlike. Per-module, with global default 3. Anti-detection caps effective level.
- **AI takeover:** Ollama only, local, optional, off by default, natural language with clarifying questions, 30+ schematics, modules capped at level 1 on servers when AI is active.

---

## Workstream H: AI takeover feature (the ultimate feature)

**The user types a natural-language command in chat ("build me a castle", "gather wood", "attack the nearest player"). The mod interprets the command via a local Ollama LLM, then executes the command by orchestrating existing modules and the player's character. The AI may ask clarifying questions if it doesn't understand. The feature is off by default. The user must configure an Ollama endpoint in settings to enable it.**

### H.1 — Architecture: AI as orchestrator, not replacement

The AI feature is **a state machine plus a module orchestrator**, not a bot. It has its own things (state, planning, decision-making) but it **calls into existing modules** for execution. Specifically:

- **For building**: AI calls `BlueprintSystem` or `schematic library` to place blocks. The mod's block-placement logic is reused.
- **For pathfinding**: AI calls into the existing `PathFinder` (in `core/`) or a new `BotController` that wraps it.
- **For combat**: AI calls into existing combat modules (KillAura, AutoCrystal) but **at level 1 only** when on a server (per anti-detection rules from Workstream G). The AI never uses modules at level 2+ on servers.
- **For inventory management**: AI uses the existing `InventoryManager`.
- **For resource gathering**: AI calls into mining modules at level 1.
- **For safety**: AI calls into safety modules (AutoTotem, NoFall, AutoEat) at any level, because keeping the player alive is not cheating.

**The AI never directly places a block, swings a sword, or moves the player character.** It always goes through the module system. This means:
- All existing module logic is reused (no duplicate code)
- All anti-detection (Workstream G) applies
- The user can configure power levels per module, and the AI respects them

### H.2 — State machine

The AI orchestrator is a state machine. The states are:

- `IDLE` — waiting for user input
- `CLARIFYING` — asked the user a question, waiting for response
- `PLANNING` — Ollama is generating a plan from the user's command
- `GATHERING` — collecting materials
- `BUILDING` — placing blocks
- `MINING` — mining blocks
- `FIGHTING` — engaging hostiles
- `MOVING` — pathfinding to a target
- `IDLE_WAIT` — waiting for an in-progress task to complete
- `DONE` — task complete, returning to IDLE

**State transitions are driven by tick callbacks.** The state machine polls its current state's tick handler every game tick. Each tick handler returns the next state, or `null` to stay in the current state.

**Example: "build me a castle"**
1. State: IDLE → user types "build me a castle"
2. State: PLANNING → Ollama is called with the system prompt + the user's command. Returns a plan: `BUILD_STRUCTURE("castle")`.
3. State: GATHERING → AI calls into the inventory system, finds what materials are needed, mines/gathers them, possibly trades with villagers.
4. State: BUILDING → AI calls into the schematic library, loads "castle.schem", starts placing blocks.
5. State: IDLE_WAIT → waits for the building to finish.
6. State: DONE → returns to IDLE.

**Example: "attack the nearest player named Steve"**
1. State: IDLE → user types "attack Steve"
2. State: PLANNING → Ollama returns `ENGAGE_TARGET("Steve")`.
3. State: MOVING → pathfind to Steve.
4. State: FIGHTING → enable KillAura at level 1, wait for combat to end.
5. State: DONE.

**Example: "I don't know what I want"**
1. State: IDLE → user types "hi"
2. State: CLARIFYING → AI sends a chat message back: "Hi! I can build structures, gather resources, fight enemies, or pathfind to coordinates. What would you like me to do?"
3. State: IDLE → waiting for next user input.

### H.3 — The LLM backend (Ollama only)

**Ollama is the only supported backend in v4.0.0.** Cloud APIs (OpenAI, Anthropic) are explicitly out of scope. Reasoning:
- Local = no API key, no cost per request, no data leaves the user's machine
- The launcher ships with Ollama as part of the installation flow (per your answer to Q7)
- The Ollama HTTP API is a single POST to `/api/chat` with a JSON body. No SDK needed.

**API contract:**
```
POST http://localhost:11434/api/chat
{
  "model": "llama3.1:8b",
  "messages": [
    {"role": "system", "content": "<system prompt>"},
    {"role": "user", "content": "build me a castle"}
  ],
  "stream": false,
  "format": "json"
}
```

**Model selection:** the user picks the model in settings. Default: `llama3.1:8b` (8B parameters, runs on any modern CPU/GPU, ~4.7GB download). The user can pick any Ollama-compatible model they have installed.

**Format:** `format: "json"` forces the model to return JSON, which we parse with a strict schema. The model cannot return free text — it must return a JSON object that matches the action schema.

### H.4 — The action schema

The LLM is given a fixed action vocabulary. It returns one of:

```json
{
  "action": "BUILD_STRUCTURE",
  "structure": "castle",
  "position": "here" | "near_me" | {"x": 0, "y": 0, "z": 0}
}

{"action": "GATHER_RESOURCE", "resource": "wood" | "cobblestone" | "diamond" | ..., "amount": 64}

{"action": "PATHFIND_TO", "target": "home" | {"x": 0, "y": 0, "z": 0}}

{"action": "ENGAGE_TARGET", "target": "nearest_hostile" | "nearest_player" | "Steve"}

{"action": "GUARD_AREA", "radius": 16}

{"action": "ASK_CLARIFY", "question": "What structure do you want me to build?"}

{"action": "NO_OP", "reason": "I don't understand the command"}
```

**The action vocabulary is a closed set.** The LLM can only return one of these actions. It cannot return arbitrary JSON. The schema is enforced at parse time — if the JSON doesn't match, the orchestrator sends a clarifying question back to the user.

**The LLM also gets a list of available structures (from the schematic library) and resources (from the player's inventory check).** So when the user says "build a castle," the LLM knows the available structures are `["small_house", "castle", "wall", "tower", ...]` and returns the matching one.

### H.5 — The system prompt

The system prompt given to the LLM is the most important part. It defines:
- What the AI is (a Minecraft mod assistant)
- What it can do (the action vocabulary)
- What it cannot do (no commands that aren't in the vocabulary)
- How to ask for clarification (when uncertain, return `ASK_CLARIFY` with a clear question)
- How to handle impossible requests (return `NO_OP` with a reason)
- Safety rules (don't suggest anything that would get the player banned)

The system prompt is a **single string** stored in code, ~200 lines, includes:
- The full action vocabulary with examples
- The list of available schematics (loaded at runtime, interpolated into the prompt)
- The list of available resources (loaded at runtime)
- The player's current state (position, health, hunger, in-combat flag, on-server flag)

**The system prompt is the only place the AI's behavior is defined.** Changing the system prompt changes the AI's behavior. The mod ships a default system prompt. Power users can override it via a file at `<mc-config-dir>/voidclient/ai_system_prompt.txt` if they want different behavior.

### H.6 — Chat hook

The mod installs a chat hook that:
- Listens for any chat message sent by the player (not received)
- If the AI feature is enabled in settings, sends the message to the orchestrator
- If the orchestrator returns a response (e.g. a clarifying question, or "I built your castle"), the mod injects a chat message back as if from a player named "Voidfall"

**The chat hook does not parse or interpret anything.** It just forwards messages to the orchestrator. The orchestrator decides what to do with them.

**The chat hook is the only place the AI integrates with MC's chat system.** It's a small adapter.

### H.7 — Schematic library

**30+ schematics ship with the mod.** Stored at `src/main/resources/voidclient/schematics/`. Each schematic is a `.schem` file (Sponge Schematic format, version 2, well-documented).

**Categories:**
- **Shelters (8)**: small_house, medium_house, large_house, cottage, cabin, villa, manor, castle
- **Defensive (6)**: wall, watchtower, gate, drawbridge, fort, bunker
- **Functional (6)**: farm_wheat, farm_carrot, farm_potato, farm_sugar_cane, mob_farm, enchanting_room
- **Storage (4)**: small_chest_room, large_chest_room, vault, library
- **Decoration (4)**: garden, statue, fountain, bridge
- **Special (2+)**: nether_portal_frame, end_portal_frame

**Each schematic has a metadata file** (`schematics/<name>.json`):
```json
{
  "name": "castle",
  "display_name": "Castle",
  "category": "shelters",
  "materials": {"stone_bricks": 4096, "cobblestone": 1024, "oak_planks": 512, ...},
  "size": {"x": 32, "y": 24, "z": 32},
  "description": "A large stone castle with walls, towers, and a gate."
}
```

The metadata is used by:
- The AI system prompt (so the LLM knows what schematics exist)
- The GATHERING state (to know what materials to gather)
- The BUILDING state (to know the dimensions)

**Schematics are loaded at mod startup** into a `SchematicLibrary` class. The LLM gets the list of names + display names, not the full material list (that would be too long for the context).

### H.8 — The orchestrator (the core class)

`src/main/java/com/voidclient/ai/AiOrchestrator.java` — ~500 lines.

**Public API:**
- `public static AiOrchestrator getInstance()` — singleton
- `public void onChatMessage(String message)` — called by the chat hook
- `public void tick()` — called per game tick, drives the state machine
- `public void setEnabled(boolean enabled)` — settings hook
- `public boolean isEnabled()` — settings hook
- `public void setEndpoint(String url)` — Ollama endpoint (default `http://localhost:11434`)
- `public void setModel(String model)` — Ollama model (default `llama3.1:8b`)

**State machine implementation:**
```java
public void tick() {
    if (!enabled) return;
    State next = currentState.tick(this);  // current state returns next state, or self
    if (next != currentState) {
        State prev = currentState;
        currentState = next;
        onStateTransition(prev, next);
    }
}
```

**Each state is a class with a `tick(AiOrchestrator)` method.** The state returns the next state, or `this` to stay. State transitions log to `VoidClientMod.LOGGER` for debugging.

**HTTP call to Ollama is async.** When the state is `PLANNING`, the orchestrator fires an HTTP request in a background thread. When the response comes back, it parses the JSON and transitions to the next state. The main thread doesn't block.

**Timeout:** if Ollama doesn't respond in 30 seconds, the orchestrator sends a chat message: "I couldn't reach the AI. Check that Ollama is running at <endpoint>." Then transitions to IDLE.

### H.9 — Module integration

The orchestrator's `GATHERING` and `BUILDING` states call into existing systems:

**For GATHERING:**
- Check inventory: `player.getInventory().count(resource)` — does the player have enough?
- If not, call into mining modules at level 1 (the lowest, safest level)
- Use `PathFinder` to navigate to the nearest vein of the needed resource
- Use the existing `InventoryManager` to manage hotbar

**For BUILDING:**
- Load schematic via `BlueprintSystem` (already exists, reads `.schem` files)
- Position schematic at the requested location (or "near me" = 5 blocks away)
- Use `BlockInteractionManager` to place blocks (already exists, handles the per-block-per-tick rate limit)
- Watch for blocks that the player doesn't have enough of → switch to GATHERING → resume BUILDING when ready

**The orchestrator never directly calls `world.setBlockState()` or `player.swingHand()`.** It always goes through the existing managers. This is the only way the AI feature stays maintainable.

### H.10 — Anti-detection rules (per server context)

**On a multiplayer server:**
- All module-level operations capped at level 1 (per Workstream G)
- The orchestrator's tick rate is throttled: max 1 action per 5 game ticks (250ms)
- No teleport, no fly, no phase, no creative-mode operations
- The orchestrator pauses and asks the user if a request requires a banned operation ("Fly is disabled on this server. Try a different approach?")

**On a singleplayer world:**
- All operations allowed up to the configured power level
- No tick throttling
- The orchestrator runs at full speed

**The orchestrator detects the world type** via `MinecraftClient.getInstance().isLocalServer()` or by checking if the world has a `Server` reference. Singleplayer = local server. Multiplayer = dedicated server.

### H.11 — Settings UI integration

In `SettingsUI` (already soft-themed from Phase 3), add a new section in the modules tab:

```
AI ASSISTANT
  Enabled: [ON ▼]
  Endpoint: http://localhost:11434
  Model: llama3.1:8b
  [Test Connection] [Reload Schematics] [Reset System Prompt]
  Status: Connected, 30 schematics loaded
```

The status line shows whether Ollama is reachable, how many schematics are loaded, and the current model. "Test Connection" hits the Ollama endpoint and shows the response time. "Reload Schematics" re-reads the schematics directory. "Reset System Prompt" restores the default system prompt file.

### H.12 — Launcher integration

Per your answer to Q7, the launcher ships Ollama as part of the setup. This is in `launcher/` (Go). The plan includes:

- The launcher's setup flow asks the user "Install Ollama for AI features?" (default: yes)
- If yes, downloads the Ollama installer (Windows: `OllamaSetup.exe`, macOS: `Ollama-darwin.zip`, Linux: `curl -fsSL https://ollama.com/install.sh | sh`) and runs it
- After install, downloads the default model: `ollama pull llama3.1:8b` (~4.7GB)
- This is part of the launcher's first-run flow. If the user skips, the AI feature stays disabled in the mod.
- The launcher is the existing Go code at `launcher/main.go`. The plan modifies `launcher/setup.go` (or creates it) to add this flow.

**This is a real chunk of work on the launcher side.** Maybe 200-400 lines of Go.

### H.13 — Performance and cost

**Ollama locally:**
- Model `llama3.1:8b`: ~4.7GB download, ~5GB RAM, runs on CPU or GPU
- Inference speed: ~10-30 tokens/sec on a modern CPU, ~50-100 tokens/sec on a mid-range GPU
- Typical response (a JSON action): ~100-200 tokens → 1-5 seconds to respond
- Concurrent users: 1 (the user is the only one talking to the AI)

**This is why the feature is off by default.** Most users won't have Ollama installed. The performance cost of running the LLM is real.

**The user can disable the feature entirely if they don't want it.** Settings → AI Assistant → Enabled → OFF.

### H.14 — What this plan does NOT do for the AI feature

- **Does not add more than 30 schematics in v4.0.0.** 30 is the floor, not the ceiling. More schematics can be added in v4.x updates.
- **Does not add AI-generated schematic creation in v4.0.0.** That's a power-user feature, defer to a later version.
- **Does not support cloud LLMs.** Ollama only in v4.0.0.
- **Does not support multiple AI agents.** One assistant, one chat, one orchestrator.
- **Does not add voice input.** Chat text only.
- **Does not add a graphical UI for the AI.** The chat is the UI. The user types in chat, the AI responds in chat.

### H.15 — Work order

H.1 → H.2 → H.3 (Ollama HTTP) → H.4 (schema) → H.5 (system prompt) → H.6 (chat hook) → H.7 (schematic library, 30+ schematics) → H.8 (orchestrator) → H.9 (module integration) → H.10 (anti-detection) → H.11 (settings UI) → H.12 (launcher) → H.13 (verify) → H.14 (README).

**This is a multi-day workstream.** Realistically the largest single feature in v4.0.0. Maybe 2000-3000 lines of code across the mod + launcher + schematics.

## Final plan structure

After this, the plan is:

| Workstream | Lines estimate | Status |
|---|---|---|
| A: Bug fixes (5 real bugs) | ~50 | plan |
| B: Repo cleanup (12 .md + .agents + lock) | -250KB | plan |
| C: README | ~50 | plan |
| D: CI | ~25 | plan |
| E: Browser overlay (CEF embedded) | ~500 + native | plan |
| F: Verification | 0 | plan |
| G: Cheat power levels (0-5 per module) | ~1500-2500 | plan |
| H: AI takeover (Ollama, 30+ schematics) | ~2000-3000 + launcher | plan |

**Total estimated code: ~6000-8000 lines.** Realistic project scope.

**Execution order:** A → B → C → D → E → G → H → F.

**Eight commits, one per workstream.** G and H may each produce multiple sub-commits for readability.

## What you say now

The plan is locked. Six answers logged, all decisions made.

Say "execute" and I run workstreams A through H. I will:

- Tell you what I'm doing at each step in plain language
- Show you the diff before each commit
- Stop and ask if I find something I didn't plan for (specifically: JCEF 1.21.1 availability, Ollama HTTP error modes, schematic format compatibility)
- Not ask for permission for the small things

This is the last plan. After this runs, the mod is done. No more plans.
