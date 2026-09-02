# Voidfall — "OBSIDIAN HAND" Polish Plan

Session: 2026-08-31 (Sun)
Branch: master @ 13d5485
Status: **planning only — not yet executed**

> Codename: **OBSIDIAN HAND** — the second polish wave. Last wave was
> "AI expansion + 6 batches." This one is about turning the mod from
> "everything works" into "everything is a pleasure to touch."

---

## Context

v4.1.x shipped (commit 13d5485): 17 AI actions, PLAN chains, GPU
toggle, system prompt, error UX, retry/warmup, copy buttons, Ollama
update flow, F1 help, AI badge, blueprint progress bar, browser
title.  All builds clean, 176 tests pass.

What's missing is the *feel* layer — the dozens of small things
that separate a tool from a tool you actually like opening. This
plan covers:

1. **Input affordances** — every screen needs visible hints, every
   action needs a keybind or button, every destructive op needs
   confirmation
2. **Visual identity pass** — the panel/overlay system has drift;
   some places use §7 dim, others use TEXT_3, nothing is documented
3. **Sound design** — we have sounds for toasts; we don't have them
   for module enable/disable, command success, AI reply, warmup done
4. **Onboarding** — a brand-new player has no idea what to do; even
   a returning one forgets the 80+ keybinds
5. **Performance + stability** — there are known micro-stalls
   (renderbudget), phantom allocations (string concat in hot paths),
   and one race condition (runningOllamaMu scope)
6. **Documentation** — the system prompt mentions modules that may
   not exist; the launcher UI says "TBD" in three places; the
   in-game help has no search

User asked: write the plan to this file. Don't run anything yet.

---

## What we have today (don't re-explore)

**Mod (Java):**
- 80+ modules in `com.voidclient.module`
- 17-action AI orchestrator, state machine, PLAN chains
- `VoidUI` (main screen), `SettingsUI`, `HudOverlay`,
  `AiChatScreen`, `BrowserOverlay`, `ModuleListUI`,
  `HudEditScreen`, `PaletteScreen`, `KeybindHelpScreen`,
  `NotificationManager`, `BrowserOverlay`
- Sound system: `SoundManager` plays success / warning / error /
  click / toggle (used by toasts + some UI buttons only)
- HUD: modules, stats, session, hazard pip, AI badge, blueprint
  bar, hotbar ring, low-HP vignette, damage flash
- Commands: `/voidfall` (40+ subcommands), chat `/errors`,
  `/clear`
- Color/typography: `VoidRender.SURFACE`/`SURFACE_2`/`TEXT`/
  `TEXT_2`/`TEXT_3`/`ACCENT`/`OK`/`WARN`/`ERROR`/`LINE` — but
  no central spec; many ad-hoc colors

**Launcher (Go):**
- Curated model list (5), install endpoint, GPU toggle, GPU
  detection, AI doctor, update-ollama
- Logs with COPY buttons, filter chips, version-check + update pill
- 0 GPU env vars set on `ollama serve` ✓ (closed last wave)

---

## Eight "waves", ordered by user-visible impact

### Wave 1 — "PULSE" Input affordances (~2.5 h)

Every interactive surface needs a visible affordance. Today we
have buttonless buttons (hover-only), scrollbars you can only drag
with the exact pixel, dropzones with no edge highlight, sliders
that show no value preview.

**Mod side:**
- **`VoidRender.java`**: add `softBadge(x, y, label, color)`,
  `softHint(context, x, y, text, color)`, `softKeycap(x, y, label)`
  (a tiny rounded-rect with a glyph in it, like a keycap sticker)
- **`ModuleListUI`**: every module row gets a small `softKeycap`
  next to its name showing its bound hotkey (or "—" if unbound).
  Hovering a row highlights the keycap.
- **`HudOverlay`**: the modules panel header gets a soft "M"
  keycap icon, the stats panel an "S" keycap. Adds visual
  recognition even at a glance.
- **`SettingsUI` Controls tab**: every keybind row gets a
  `softKeycap` showing the current key. Click on the keycap
  enters rebind mode (current behavior, just visible now).
- **`AiChatScreen`**: input bar gets a `⏎` keycap hint at the
  right end; the running state dot pulses with `VoidRender.pulse(2f)`
- **`HudEditScreen`**: drag handles get a visible "::" cursor
  indicator + a soft outline on hovered panels
- **`BrowserOverlay`**: back/forward/close buttons each get a
  tiny keycap ("B", "X", "G") in their corner so muscle memory
  builds faster
- **`NotificationManager`**: long-error toasts (>40 chars) get a
  small "i" keycap in the bottom-left that on-hover shows a
  tooltip with the level + timestamp

**Launcher side:**
- **`index.html` AI panel**: every option row gets a tiny `ⓘ`
  info icon → hover-tooltip with one-line description
- **`app.js`**: keycap icons next to the hotkey legends in the
  status bar

### Wave 2 — "DRIFT" Visual identity pass (~2 h)

The codebase has accumulated typography drift. Half the toasts
use `§7`, half use `TEXT_3`. Half the panels use SURFACE alpha
220, half use 235. We need a one-page spec + a sweep to apply it.

**Mod side — `VoidRender.java`:**
- Add a public `ColorTokens` inner class with named constants:
  - `TEXT_PRIMARY`, `TEXT_SECONDARY`, `TEXT_MUTED`,
    `TEXT_DISABLED`, `TEXT_LINK`
  - `SURFACE_1`, `SURFACE_2`, `SURFACE_3`, `OVERLAY`
  - `LINE_DEFAULT`, `LINE_STRONG`, `LINE_FOCUS`
  - `ACCENT_OK`, `ACCENT_WARN`, `ACCENT_ERR`, `ACCENT_INFO`,
    `ACCENT_BRAND`
- Replace ~80 ad-hoc colors across `HudOverlay`, `SettingsUI`,
  `AiChatScreen`, `NotificationManager`, `BrowserOverlay`,
  `ModuleListUI`, `HudEditScreen` with these tokens
- Delete the now-redundant `SURFACE`/`TEXT` etc. constants (with
  `@Deprecated` first to catch any callers I miss)
- Add a tiny `// typography-spec.md` doc with the 5-style scale

**Launcher side — `app.css`:**
- Same pass: rename `--cyan`/`--red`/`--green` to
  `--text-primary`/`--accent-err`/`--accent-ok` (with `--cyan`
  as `@Deprecated` aliases for one release)
- Document the palette + type scale in `launcher/STYLE.md`

### Wave 3 — "ECHO" Sound design (~1.5 h)

`SoundManager` only fires on toasts + click/toggle. Add:

- **`SoundManager`**: `playModuleOn()`, `playModuleOff()`,
  `playCommandSuccess()`, `playCommandError()`,
  `playAiReply()`, `playAiClarify()`, `playWarmupDone()`,
  `playBlueprintStart()`, `playBlueprintDone()`,
  `playBrowserOpen()`, `playBrowserClose()`,
  `playConfirmDestructive()` (low, ominous)
- All new sounds are short procedural blips generated from sine
  + noise (no asset files needed); they live in `SoundManager`
  as `private static final byte[]` WAV blobs
- **Wiring**:
  - `Module.enable()` / `disable()` → play module on/off
  - `VoidCommand.sendMessage(...)` success path → play command success
  - `AiOrchestrator` on `ASK_CLARIFY` → play ai clarify; on
    successful command dispatch → play ai reply
  - `LLMBridge.warmup()` complete → play warmup done (toast too)
  - `BlueprintPlacer.start()` → blueprint start; done via existing
    `Build complete:` toast → play blueprint done
  - `BrowserOverlay.open()/close()` → browser open/close
- **Volume slider** in `SettingsUI` Audibility section (new tab)
- **Mute per-type** toggles in the same tab
- A `preferences.json` persists these (new file in
  `voidclient/`)

### Wave 4 — "FORK" Onboarding (~2 h)

A first-time player opens the mod, sees 80+ modules in a list,
doesn't know what to click. We need:

- **`OnboardingScreen`** (`OnboardingScreen.java`) — a 4-step
  guided tour: (1) Pick a module + enable it (2) Bind a hotkey
  (3) Open AI chat (4) Try a build command. Shows on first
  launch (detected by absence of `voidclient/.onboarded` file)
- **`/voidfall tour` command** — replay the tour anytime
- **`ModuleListUI`** — empty state: "No modules match. Try
  `/voidfall modules <keyword>` or browse categories."
- **`HelpOverlay`** — a searchable F1-replacement. Type
  "blueprint" → shows all keybinds/commands/modules matching.
  Replaces or sits alongside `KeybindHelpScreen`
- **`VoidConfig.firstLaunch`** boolean, set true on first load,
  triggers onboarding; set false by OnboardingScreen completion
- **Launcher**: a "WELCOME" card on the home tab for first-time
  launcher users, dismissible

### Wave 5 — "LANTERN" Performance + stability (~2 h)

- **Render budget**: `RenderBudgetTest` exists; bump the
  assert to < 8ms (currently 12ms). Profile the hot path:
  `VoidRender.voidBackdrop` runs every frame — cache the
  starfield positions, only re-roll when window resizes
- **String concat in hot paths**: `HudOverlay` builds the
  session strip string every frame; cache it until the
  underlying values change (currently re-computes every tick)
- **`runningOllamaMu` race**: the lock is read by both
  `applyGPUEnv` and `restartOllama`; under concurrent GPU-mode
  changes (UI + SSE event), we could read a stale cmd. Move the
  lock into a struct with a state struct, use RWMutex
- **String interning** for module names in `ModuleManager`'s
  hot path (`getModule(String)` runs every chat tick)
- **`LLMBridge.executor` is `Executors.newSingleThreadExecutor`**
  — backpressure from rapid AI ticks can pile up. Add a bounded
  queue + rejection policy that cancels the oldest pending
- **`NotificationManager` recentErrors deque** — already bounded
  to 20. Add a small `synchronized` block since it's read by
  both the render thread and the chat thread

### Wave 6 — "ATLAS" Documentation (~1.5 h)

- **System prompt accuracy** — audit the prompt against the
  real action vocabulary in `AiAction.java`. Fix any drift
  (e.g., "build a watchtower" — the AI might suggest
  ENGAGE_TARGET for a hostile when it should be NO_OP per the
  safety rule)
- **Per-module descriptions** — some module descriptions are
  2 words ("Anti bot.").  Expand them all to ≥ 1 sentence
  using the actual behavior in `onTick()`
- **Launcher `STYLE.md`** — see Wave 2
- **`docs/` directory** — top-level docs:
  - `docs/keybinds.md` — full list, generated from
    `HotkeyManager.getAllBindings()`
  - `docs/commands.md` — full `/voidfall` tree
  - `docs/modules.md` — auto-generated from
    `ModuleManager.getModules()`
- **CHANGELOG.md** — `## v4.2.0 — OBSIDIAN HAND polish`
- **In-game `/voidfall help search <query>`** — searches keybinds
  + commands + module names

### Wave 7 — "BEACON" Confirmation + safety (~1.5 h)

Destructive actions should ask before they nuke.

- **`ConfirmOverlay`** — a modal that intercepts clicks until the
  user picks "YES" / "NO" (with a 5s timeout that defaults to
  NO for irreversible actions)
- **Wire it to**:
  - `/voidfall stop` (already stops all, but now asks)
  - `/voidfall preset pvp/mining/farm` (turns on 5-6 modules at
    once — confirm)
  - `/voidfall enable <module>` for modules in the
    `destructive` category (e.g., nuker, killaura on servers)
  - `/voidfall trigger add` (already adds a trigger; confirm)
  - `/voidfall wand` (gives a blaze rod — cosmetic but useful)
  - `/voidfall wand` → confirm dialog "Spawn Voidfall Wand in
    inventory?"
- **`SafetyConfig`** gets a new `requireConfirmation` boolean;
  default true on servers, false in singleplayer (read from
  `mc.isInSingleplayer()` at click time)
- **`ConfirmOverlay` also triggers** when AI tries to MINE_BLOCK
  near a known base (player has placed a waypoint named "base"
  within 32 blocks of the target)

### Wave 8 — "EMBER" Easter eggs + delight (~45 min)

The plan was strict; this wave is pure joy:

- **`/voidfall hug` command** — sends a hug message to the chat
- **`/voidfall coffee` command** — plays a coffee-slurp sound +
  toast
- **`/voidfall konami` command** — listens for the Konami code
  on the keyboard; unlocks a rainbow theme for one session
- **`/voidfall credits` command** — opens a browser tab to the
  GitHub contributors page
- **Title screen logo** — the launcher's idle state shows a
  rotating 3D wireframe cube made of all the mod's modules'
  names. Pure visual delight.
- **AI personality flair** — when the AI is uncertain
  (`ASK_CLARIFY`), inject a tiny "🎲" into the toast header

---

## File-by-file change list

| File | Waves | Change |
|---|---|---|
| `ui/render/VoidRender.java` | 1, 2 | `softBadge/softHint/softKeycap` + `ColorTokens` |
| `ui/ModuleListUI.java` | 1, 4 | keycap + empty state |
| `ui/HudOverlay.java` | 1, 2, 5 | header keycaps, drift sweep, session string cache |
| `ui/SettingsUI.java` | 1, 2, 3, 7 | controls-tab keycaps, drift sweep, volume slider, confirmation toggle |
| `ui/AiChatScreen.java` | 1 | input bar keycap |
| `ui/HudEditScreen.java` | 1 | drag handle indicator |
| `ui/BrowserOverlay.java` | 1, 3 | button keycaps + browser sound hook |
| `ui/notification/NotificationManager.java` | 1, 2 | info keycap + drift sweep |
| `ui/sound/SoundManager.java` | 3 | 11 new procedural blips |
| `ui/OnboardingScreen.java` | 4 | new file: 4-step tour |
| `ui/HelpOverlay.java` | 4 | new file: searchable help |
| `ui/ConfirmOverlay.java` | 7 | new file: confirm modal |
| `ai/AiOrchestrator.java` | 3, 6, 7 | sound hooks, prompt audit, base-proximity check |
| `ai/LLMBridge.java` | 5 | bounded executor |
| `ai/BlueprintPlacer.java` | 3 | sound hooks |
| `command/VoidCommand.java` | 3, 4, 6, 8 | `/tour`, `/help search`, `/hug`, `/coffee`, `/konami`, `/credits` |
| `module/ModuleManager.java` | 5, 6 | interning, doc generator |
| `module/Module.java` | 6 | description audit hook |
| `config/VoidConfig.java` | 3, 4, 7 | `firstLaunch`, `preferences`, `requireConfirmation` |
| `core/HotkeyManager.java` | 6 | `getAllBindings()` |
| `ai/AiAction.java` | 6 | audit drift |
| `launcher/ai.go` | 5 | RWMutex for `runningOllama` |
| `launcher/ui/app.css` | 1, 2 | `--text-*` tokens, keycap styles, info icon |
| `launcher/ui/index.html` | 1, 4 | info icons, welcome card |
| `launcher/ui/app.js` | 1, 4 | tour logic, info tooltips |
| `launcher/STYLE.md` | 2 | new file: launcher style spec |
| `docs/keybinds.md`, `docs/commands.md`, `docs/modules.md` | 6 | new files (or regenerated) |
| `CHANGELOG.md` | 6 | v4.2.0 entry |
| `ui/render/typography-spec.md` | 2 | new file: in-game type scale |

---

## Estimated total

- Wave 1 (PULSE): 2.5 h
- Wave 2 (DRIFT): 2.0 h
- Wave 3 (ECHO): 1.5 h
- Wave 4 (FORK): 2.0 h
- Wave 5 (LANTERN): 2.0 h
- Wave 6 (ATLAS): 1.5 h
- Wave 7 (BEACON): 1.5 h
- Wave 8 (EMBER): 0.75 h
- **Total: ~13.75 h** of focused work

---

## Order to execute

1. **Wave 5 (LANTERN)** first — fixes a real race in the GPU toggle
   we just shipped; surface any regressions now while the code is fresh
2. **Wave 1 (PULSE)** — highest user-visible value, sets the tone
3. **Wave 7 (BEACON)** — saves players from accidental module spam
4. **Wave 4 (FORK)** — onboarding is the gateway; new players bounce
5. **Wave 3 (ECHO)** — sound is the next biggest "feels good" win
6. **Wave 2 (DRIFT)** — visual sweep, time-consuming but mechanical
7. **Wave 6 (ATLAS)** — docs + prompt accuracy; can be parallelized
8. **Wave 8 (EMBER)** — last, a treat

---

## Things explicitly out of scope

- **Voice input** (already out from prior plan)
- **Cloud LLM backends** (already out from prior plan)
- **Custom schematics from in-game** — needs a builder UI, separate plan
- **Macros / scripting** — separate plan; risk of becoming a "triggerbot"
- **Per-server profile** (different settings per server) — separate plan
- **Account-level config sync** (cloud-saved preferences) — separate plan
- **Skin / cosmetic module** — separate plan
- **Modpack distribution** (CurseForge project) — separate plan

---

## Risks

- **Wave 5's race fix touches the GPU toggle code we just shipped**
  — re-test the launcher manually after
- **Wave 2's deprecation sweep** could break a third-party module
  or an unmerged branch — `@Deprecated` aliases for one release
- **Wave 3's procedural audio** can sound cheap if we're sloppy —
  benchmark against real-world sounds before shipping
- **Wave 4's onboarding file flag** could break for users who
  upgrade and have no `.onboarded` — default to *not* showing
  onboarding on upgrade (only on fresh install)
- **Wave 7's confirmation flow** can be annoying — make it dismissable
  with ESC, with a 5s auto-NO, with a "don't ask again" checkbox
- **Wave 8's easter eggs** could trigger anti-cheat on servers —
  gate them behind singleplayer-only or permission checks

---

## Definition of done

- All 8 waves shipped, each in its own commit
- `gradlew compileJava` + `gradlew test` (≥ 176 tests) green
- `go build` + `go test` clean
- New tests: at least 1 per wave (8 new tests minimum)
- Manual smoke: launch mod, launch launcher, verify each wave's
  primary feature works
- CHANGELOG.md updated; commit message references this plan