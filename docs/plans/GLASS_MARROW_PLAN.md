# Voidfall — "GLASS MARROW" Polish Plan (v2 of OBSIDIAN HAND)

Session: 2026-08-31 (Sun)
Branch: master @ 13d5485 (last commit before this plan)
Status: **planning only — not yet executed**

> Codename: **GLASS MARROW** — v2 of the polish wave. OBSIDIAN HAND
> was about *visible* polish. GLASS MARROW is about *invisible*
> polish: the things you only notice when they're missing.

---

## Context

OBSIDIAN HAND covered the things players see. GLASS MARROW covers
the things players *feel* but can't articulate:

1. **Latency** — every input takes a few ticks too long
2. **Consistency** — same action behaves slightly differently in
   different places
3. **Error recovery** — when something fails, the path back is
   not obvious
4. **Data hygiene** — we keep state in 4+ places (config.json,
   module_settings.json, llm.json, in-memory); they drift
5. **Accessibility** — colorblind users, low-vision users, and
   non-English readers are second-class
6. **Telemetry** — we have *zero* idea if anything crashes in the
   wild; the only signal is the user complaining
7. **Modularity** — there are 2-3 places where we copy-pasted
   logic; we should consolidate
8. **Build hygiene** — gradle takes 18s cold, Go rebuilds fully
   every time

The OBSIDIAN HAND plan covers all the "things you'd notice in
day 1." GLASS MARROW covers "things you'd notice in week 2."

User asked: write the plan. Don't run anything yet.

---

## Eight "veins", ordered by technical debt-vs-impact

### Vein 1 — "WHISPER" Latency pass (~2 h)

Every interaction has a perceptible delay. Profile + fix:

- **Cold-start**: `onInitializeClient` registers 8 mixins + 6
  event handlers serially. Parallelize the cheap ones
  (HotkeyManager, ModuleManager registration)
- **Settings save**: every settings change calls `config.save()`
  which is a blocking JSON write. Add a 200ms debounce
- **HudOverlay.render()**: every frame calls `mc.player.*` 8+
  times. Cache `player.getMaxHealth()`, `getHungerManager()`,
  `getArmor()` once per tick, not once per render call
- **BrowserOverlay** title reflection (`getMethod("getTitle")`) —
  resolve once via `MethodHandle`, not every frame
- **NotificationManager.render()** — `mc.getWindow().getScaledWidth()`
  is called per notification. Hoist
- **AiOrchestrator.tick()** — runs every game tick, even when
  state is IDLE. Add an early-return when nothing is pending
- **ModuleListUI** — the filter input fires on every keystroke;
  debounce 80ms
- **`/api/state` launcher** — reads 8+ files. Add a 500ms cache
- **Goal**: p99 input-to-render latency < 50ms

### Vein 2 — "MIRROR" Consistency sweep (~2.5 h)

Same action, different paths, slightly different results:

- **Module toggle sound**: `VoidRender.toggle()` plays click,
  `Module.enable()` plays nothing, command path plays toggle,
  HUD click plays click. Pick one canonical sound per action
- **Notification styling**: `§7i` in chat, `i` glyph in toast,
  `INFO` in logs. Standardize to glyph-only in toast + log
- **Color use**: `VoidRender.OK` vs `0xFF00E676` vs `var(--green)`
  appear interchangeably in 14 files. Sweep
  *(OBSIDIAN HAND Wave 2 covers this in part; GLASS MARROW
  extends to the launcher)*
- **Help text**: "Press F1 for help" vs "Press F1 to view
  keybinds" vs "F1 = keybind help overlay". Standardize on
  one canonical phrasing
- **Number formatting**: `String.format("%.1f", x)` vs
  `DecimalFormat` vs raw `x + ""` — pick one for HP, FPS, etc
- **Tooltip placement**: top of cursor, bottom of cursor, side
  of cursor. Pick one
- **Empty-state messages**: "No modules" vs "(no modules)" vs
  "nothing here". Use one template per surface

### Vein 3 — "HOLLOW" Error recovery (~2 h)

When something breaks, the user is lost:

- **`CrashRecoveryScreen`** — show a friendly message + the
  full crash trace (collapsible) + "Restart" / "Quit" buttons.
  Replaces the raw stack trace dump
- **Auto-quit-on-corruption**: if `config.json` fails to parse
  on load (already backs up corrupted file but keeps default),
  also show the player what was wrong + offer to load the
  backup or wipe
- **`/voidfall doctor`** — extend the existing AI doctor to a
  general "system health" check: GPU available, mod loaded,
  config valid, keybinds registered, no orphan module references
- **Recovery from "/voidfall stop" mid-build**: if a blueprint
  placer was running, the block-by-block undo stack is wiped.
  Auto-save the undo stack to `voidclient/blueprint_undo.json`
  on every Nth block placed (default N=10)
- **Tracker for "broken state"**: if `ModuleManager` has >0
  modules in ERROR state (e.g., dependency check failed), show
  a persistent warning in the HUD until acknowledged
- **OOM safety**: cap `LLMBridge.executor` queue at 8 (see
  OBSIDIAN HAND Vein 5); if exceeded, cancel oldest + show toast
- **Auto-recovery on hot-reload** (LiveEdit / dev mode): if the
  config version changes mid-session, migrate in-place + toast

### Vein 4 — "TIDE" Data hygiene (~2 h)

Four config files, in-memory state, no canonical source of truth:

- **Single config root**: `voidclient/` should hold *everything*
  related to the mod. Audit:
  - `config.json` (VoidConfig) — yes
  - `module_settings.json` — merge into config.json under a
    `moduleSettings` sub-object
  - `llm.json` — **stays separate** (shared with launcher; can't
    merge without breaking the contract). But document this
  - `ai_chat_history.txt` — leave as-is (binary blob, not config)
  - `blueprint_undo.json` (new from Vein 3) — goes in `voidclient/`
  - `.onboarded` (from OBSIDIAN HAND Wave 4) — move to
    `voidclient/preferences.json`
- **Migration tool**: `/voidfall config import <file>` and
  `/voidfall config export <file>` — backup/restore the full
  state in one tarball
- **Schema versioning**: bump to v5, drop legacy `visuals.*`
  fields that have been no-ops since v3.4
- **Doc**: `docs/config-layout.md` describing every persisted
  field

### Vein 5 — "PALM" Accessibility (~1.5 h)

The mod is pretty but not accessible:

- **Colorblind palette**: 8% of male players can't distinguish
  red/green. Add a `ColorblindSafe` theme that swaps:
  - OK green → teal (#00C8B4)
  - ERROR red → magenta (#FF6F91)
  - WARN yellow → orange (#FF9F1C)
- **SettingsUI → Display** section: theme dropdown includes
  "Colorblind-safe (Deuteranopia)" and "High contrast"
- **Font scaling**: `VoidConfig.uiScale` already exists; add
  `fontScale` (0.8..1.5) that affects `mc.textRenderer`
- **Sticky keybinds**: a player with one hand can remap
  everything; **add a "left-hand mode"** that swaps some
  defaults (e.g., `;` → `J`, `B` → `K`)
- **Screen reader**: Minecraft itself doesn't support SR, but
  we can ensure every screen has a meaningful `super(title)`
  (mostly done) and every toast has both color AND icon (done)
- **Localization scaffolding**: extract all hardcoded English
  in `VoidUI`/`SettingsUI`/`KeybindHelpScreen`/`OnboardingScreen`
  to a `lang/en_us.json` + a `LanguageManager` that can load
  `lang/<locale>.json`. Ship `en_us` only; structure for future

### Vein 6 — "RIBBON" Telemetry (~2 h)

Zero observability. We ship blind.

- **`Telemetry.java`** (new) — opt-in, off by default. When
  enabled (`/voidfall telemetry on`), collects:
  - Anonymous install ID (random UUID, persisted)
  - Crash stack traces (caught by a global handler)
  - Feature usage counts ("AI chat opened: 12 times today",
    "blueprint started: 3 times today")
  - Performance metrics (avg tick time, avg render time)
- **Storage**: `voidclient/telemetry.jsonl` (append-only, capped
  at 1000 lines, oldest dropped)
- **Opt-out is the default** — must explicitly enable. First-run
  prompt in OnboardingScreen (OBSIDIAN HAND Wave 4)
- **`/voidfall telemetry show`** — print the local telemetry log
  so the user can see what's collected
- **`/voidfall telemetry clear`** — wipe the local log
- **NEVER PII**: no usernames, no UUIDs, no IPs, no coordinates
- **No network calls** — purely local. Future versions may add
  a "submit" button; that needs a separate plan + privacy review

### Vein 7 — "WELD" Modularity consolidation (~1.5 h)

Three places where logic is duplicated:

- **`formatHp(x)`**: lives in `HudOverlay.renderStats`,
  `ModuleListUI` tooltip, and `AiOrchestrator.getPlayerContext`.
  Extract to `VoidFormat.hp(float)` (new util class)
- **Path validation** (`isValidName`, `isValidPath`): lives in
  the launcher and the mod. Extract to a shared spec doc
- **"is server context" check**: `AiOrchestrator.isServerContext()`
  vs `VoidConfig.automation.antiDetection` toggle vs the per-module
  `power level cap`. Make a single `SafetyContext` class that
  owns all three
- **`applySpeedMode()` in BlueprintPlacer**: duplicated logic for
  the three modes (SLOW/NORMAL/FAST). Consolidate
- **`CommandHelpGenerator`**: command tree rendering is inlined in
  `VoidCommand.showHelp()` + duplicated in OBSIDIAN HAND Wave 6's
  `docs/commands.md` generator. Extract a `CommandIntrospector`
  that walks the dispatcher

### Vein 8 — "PRISM" Build hygiene (~1 h)

The build is slow for no good reason:

- **Gradle**: enable configuration cache, parallel test execution,
  daemon reuse. Target: cold build < 12s, incremental < 3s
- **Go**: introduce `//go:build` tags to split the launcher into
  `core` + `ui`. UI rebuilds shouldn't recompile crypto
- **Pre-commit hook**: `./scripts/lint.sh` that runs
  `gradlew check -x test` + `go vet` + `goimports`. Add
  `.git/hooks/pre-commit` via `scripts/install-hooks.sh`
- **CI**: GitHub Actions matrix (linux/macos/windows) that
  runs build + tests on every PR. Cache gradle + go modules.
  *(config only; runs are free)*
- **Binary size budget**: launcher binary should be < 25MB.
  Use `go build -ldflags="-s -w"` and `upx` (optional) to
  hit it

---

## File-by-file change list

| File | Veins | Change |
|---|---|---|
| `VoidClientMod.java` | 1 | Parallelize init, cache `mc` |
| `ui/SettingsUI.java` | 1, 5, 8 | Debounce save, colorblind dropdown, font scale |
| `ui/HudOverlay.java` | 1, 2 | Cache player refs, color sweep |
| `ui/ModuleListUI.java` | 1, 2 | Debounce filter, color sweep |
| `ui/AiChatScreen.java` | 1 | Cache tr |
| `ui/BrowserOverlay.java` | 1 | Resolve `getTitle` once |
| `ui/notification/NotificationManager.java` | 1, 2 | Hoist scale, color sweep |
| `ui/HelpOverlay.java` (from OBSIDIAN HAND) | 2 | phrasing sweep |
| `ui/CrashRecoveryScreen.java` | 3 | new file |
| `command/VoidCommand.java` | 3, 4, 6, 8 | doctor, config import/export, telemetry |
| `ai/AiOrchestrator.java` | 1, 7 | early-return idle, SafetyContext |
| `ai/LLMBridge.java` | 1, 6 | bounded queue |
| `ai/BlueprintPlacer.java` | 3, 7 | undo autosave, speedMode consolidate |
| `core/SafetyContext.java` | 7 | new file: single safety source |
| `core/VoidFormat.java` | 7 | new file: formatters |
| `core/CommandIntrospector.java` | 7 | new file: command tree walker |
| `telemetry/Telemetry.java` | 6 | new file |
| `config/VoidConfig.java` | 4, 5, 6 | schema v5, uiScale, telemetry enabled |
| `i18n/LanguageManager.java` | 5 | new file |
| `i18n/lang/en_us.json` | 5 | new file: all extracted strings |
| `lang/en_us.json` | 5 | new file: launcher side |
| `launcher/main.go` | 1, 8 | state cache, build tags |
| `launcher/ui/app.js` | 2, 6 | color tokens, telemetry |
| `launcher/ui/app.css` | 2 | token renames |
| `launcher/STYLE.md` | 2 | update with new tokens |
| `docs/config-layout.md` | 4 | new file |
| `docs/latency-budget.md` | 1 | new file |
| `scripts/lint.sh` | 8 | new file |
| `scripts/install-hooks.sh` | 8 | new file |
| `.github/workflows/build.yml` | 8 | new file |

---

## Estimated total

- Vein 1 (WHISPER): 2.0 h
- Vein 2 (MIRROR): 2.5 h
- Vein 3 (HOLLOW): 2.0 h
- Vein 4 (TIDE): 2.0 h
- Vein 5 (PALM): 1.5 h
- Vein 6 (RIBBON): 2.0 h
- Vein 7 (WELD): 1.5 h
- Vein 8 (PRISM): 1.0 h
- **Total: ~14.5 h** of focused work

---

## Order to execute

1. **Vein 1 (WHISPER)** — every other improvement is more
   pleasant if the input feels snappy first
2. **Vein 7 (WELD)** — refactoring first means later veins can
   reuse the new helpers
3. **Vein 4 (TIDE)** — data hygiene before adding telemetry
   (so telemetry has a clean schema to read)
4. **Vein 3 (HOLLOW)** — error recovery depends on the clean
   data model
5. **Vein 6 (RIBBON)** — telemetry built on top of clean data
6. **Vein 2 (MIRROR)** — consistency sweep touches many files;
   better to do it after behavior changes settle
7. **Vein 5 (PALM)** — accessibility last; localized strings
   become stable after MIRROR
8. **Vein 8 (PRISM)** — build hygiene is the capstone; doesn't
   change behavior

---

## Things explicitly out of scope

- **Cloud telemetry submission** — Vein 6 is local-only. Network
  submission needs a separate privacy plan
- **Plugin/macro system** — separate plan; risk of becoming a
  triggerbot
- **Account binding** (config follows the player across devices) —
  separate plan; needs OAuth
- **Per-server profiles** — separate plan
- **Modpack packaging** — separate plan
- **Skin / cosmetic module** — separate plan
- **Custom schematics builder UI** — separate plan
- **Schema-less JSON / protobufs** — would be a huge change;
  punt to v5.0 if at all

---

## Risks

- **Vein 1's debouncing changes behavior subtly** — a player
  who toggles 5 settings rapidly might be confused that the
  1st one didn't save. Solution: explicit "SAVED" toast on each
  actual write, not on each click
- **Vein 3's crash screen assumes Minecraft didn't *itself*
  crash** — if the JVM dies, our screen can't render. We can
  only catch the `Throwable` from our code paths
- **Vein 4's config merge is irreversible** — keep one full
  release with `@Deprecated` aliases before deleting legacy
  fields
- **Vein 5's localization scaffolding** is a slippery slope;
  ship `en_us` only and document the escape hatch for future
  locales, but don't add the translator pipeline yet
- **Vein 6's telemetry** is opt-in but the *option* is itself
  a UX choice. Default to OFF, label clearly, never auto-prompt
  twice. Players have been burned before
- **Vein 7's `SafetyContext` refactor** could subtly change
  anti-detection behavior. Add a test that pins the current
  `power level cap` behavior before refactoring
- **Vein 8's pre-commit hook** can be bypassed by `--no-verify`.
  Acceptable; the goal is "catch careless commits", not
  "enforce policy"

---

## Relationship to OBSIDIAN HAND

This is **complementary, not duplicative**:

| OBSIDIAN HAND | GLASS MARROW |
|---|---|
| Keycaps on buttons | Latency of button clicks |
| Color tokens | Consistency of color use across launcher+mod |
| Procedural sounds | Format consistency (HP, time, etc.) |
| Onboarding tour | Error recovery when onboarding fails |
| Race fix in GPU toggle | Race fix in SafetyContext consolidation |
| Docs for users | Docs for contributors |
| Confirmation modal | Telemetry on confirm-cancel patterns |
| Easter eggs | Build hygiene so easter eggs ship reliably |

Both plans total ~28 h. Together they should yield a release
that feels like a different product.

---

## Definition of done

- All 8 veins shipped, each in its own commit
- `gradlew compileJava` + `gradlew test` (≥ 184 tests, +8 new
  from OBSIDIAN HAND + ≥ 6 new from GLASS MARROW) green
- `go build` + `go test` clean
- Manual smoke: launch mod + launcher, exercise each vein's
  primary feature
- CHANGELOG.md entry: `## v4.3.0 — GLASS MARROW polish`
- Latency probe shows p99 input < 50ms
- Telemetry off-by-default verified
- CI green on a fresh clone