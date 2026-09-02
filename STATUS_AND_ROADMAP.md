# Voidfall — Status & Roadmap

_Last updated: end of session 2026-09-01. Single source of truth for what's done, what broke, what's left, and the polish backlog. Phases are named by what they do — no codenames._

**Skill consult (all four, this session):** `e2e-verification` → Phase B's procedure & output format. `desktop-app-design` + `ui-visual-audit` → Phase E's acceptance criteria and migration order. `ai-studio-design` → Phase D's page anatomy, cut order, and DoD. Their rules are cited inline as `[skill: ...]`.

---

## 1. Where we actually are

### Done and verified this session

**Native window (committed `ae04e82`)**

The launcher was literally a browser tab (`main.go` ran `cmd /c start <url>`). Now:
- Real desktop window owned by our process: taskbar entry, window handle, "Voidfall Launcher" title, our multi-size icon embedded via `.syso`
- Size persisted to `launcher-data/window.json` (verified: `{"width":1280,"height":800}`)
- External links route to the OS browser via an injected bridge
- Five gates executed and passed: window alive, server responds, graceful close releases the lock, geometry persists, double-launch yields

**The big find — the settings deadlock (fixed, uncommitted)**

`routes.go`'s settings handler holds `a.mu`, then calls `a.javaExe()`, which **also locks `a.mu`**. Go mutexes are not reentrant → the handler goroutine deadlocks holding the lock → every later request touching `a.mu` (state, logs, settings) hangs forever.

**This is almost certainly why it felt like "the launcher doesn't work":** the moment anyone hit SAVE in settings, the whole app wedged silently. Fixed by making `javaExe` lock-free (`findJava` helper). All probe endpoints now return 200.

**Prepare pipeline verified working**

Full e2e prepare from the real API: manifest → libraries → **3,911/3,911 assets** → client jar → natives → state reached `idle / stage:ready`. The download machinery works.

### The one unresolved event (check first thing next session)

During the e2e poll, ~10s after prepare completed, `/api/state` stopped responding (the process exited). Two hypotheses:
1. **The window was closed by hand** mid-test → clean exit → designed behavior. `launcher.log` tail will show `window closed — shutting down`.
2. **A real crash** after prepare completion → log shows a panic or nothing.

**Overnight action #1: read `launcher-data/launcher.log` tail.** Then re-run prepare with the window left open, and proceed to the LAUNCH gate regardless.

### My own bugs this session (all fixed, worth remembering)

| Bug | Cause | Fix |
|---|---|---|
| Window loaded a dead page | `runNativeWindow` blocked the main thread **before** `server.Serve` — server never started | Server moved to a goroutine; window owns the main thread (WebView2 requires it) |
| Lock file survived close | `os.Exit` skips `defer` | Explicit `releaseInstanceLock()` before exit |
| WM_CLOSE didn't exit | `Shutdown` blocked forever on live SSE streams | 2-second capped shutdown context |
| Geometry never persisted | Reading the HWND after `Run()` returns is garbage (window destroyed) | 2s background geometry poll; persist last-good on exit |

---

## 2. Tool discipline — the no-more-stuck contract

This session lost more time to tool failures than code failures. Every rule below is evidence-based on a failure that actually happened. Binding for all overnight work:

1. **No inline PowerShell one-liners containing quotes, JSON, or more than one pipe.** Write a `.ps1` with the `write` tool, run with `-File`. *(Evidence: four separate `\"`-escaping failures this session.)*
2. **Every command gets an explicit timeout.** Never ride the default. *(Evidence: the e2e poll hung on the default timeout and looked identical to a working run.)*
3. **Two identical failures = change strategy.** Never a third retry of the same command. *(Evidence: `CGO_ENABLED` syntax tried three ways.)*
4. **Never chain across toolchains.** `go test` runs from `launcher/`, `gradlew` from the repo root; never `&&` them together. *(Evidence: `gradlew test && go test` from root failed with a module-path error.)*
5. **Every spawned process is tracked.** `Start-Process -PassThru`, print the PID, explicit cleanup in the same script. *(Evidence: stale-lock confusion from un-killed launchers poisoned two test runs.)*
6. **Request bodies go in `.json` files**, never `-d '...'` strings.
7. **Use the built-in grep/read/edit tools instead of `findstr`/`type`/`echo`.**
8. **Never delete files a build step just produced.** *(Evidence: I deleted the launcher exe I'd just built with a stray `del` in a chained command.)*
9. **Poll loops print a line every iteration and have a hard deadline.** Silent polls are how a hung run looks identical to a working one.
10. **After every fix: rebuild → retest → commit.** No fix piles up unverified. *(From e2e skill: fixes get re-verified from a clean state — the fix may only work with leftover state.)*

---

## 3. Everything still to be done

### Phase B — Verify launch (in progress, ~3h left)

*[skill:e2e] The prime directive: never claim a flow works without having executed it. "The server starts" ≠ "the launcher launches the game." Each gate below is executed one by one; a broken gate is fixed and re-verified from clean state before the next can be trusted.*

- [ ] **Gate 0**: Read `launcher.log` tail → classify the mid-poll exit (window-closed vs crash) → fix if it's a crash
- [ ] **Gate 5 — LAUNCH** (the one that matters; gates 1–4 passed): `POST /api/game/launch` → Minecraft 1.21.1 + Voidfall b113 actually boots. Evidence required: java process alive, game log lines streaming, `game status:running`, game window visible
- [ ] Fix on the way: `launch.go:147` hardcodes `--version "Voidfall-4.0.0"` while the mod ships 4.6.0 — derive from the jar/gradle.properties
- [ ] **Fault injection** [skill:e2e #4] — each must surface plain words + a one-click recovery that restores a playable state:
  - [ ] Assets dir renamed → "Re-download assets" button
  - [ ] Java path invalid → "Find Java" (auto-detect + install hint)
  - [ ] Corrupt one library → hash check catches it, re-downloads that file
  - [ ] Mod jar missing from `build/libs` → block PLAY with a "Build the mod" fix-chip [skill:desktop-app — no dead ends]
  - [ ] Kill launcher mid-download → resume on restart works
- [ ] **Process-tree verification** [skill:e2e #5]: kill launcher → game child cleaned up (tree-kill verified); kill game → state truthful (`idle` + exit code); double-launch → yields; `tasklist` shows no zombies/leaked ports at the end
- [ ] **State reconciliation** [skill:e2e #6]: displayed status matches reality after every path; any SSE/poll drift is a finding
- [ ] Output in the skill's format: per-gate PASS/FAIL with evidence, fault-injection table, process-tree results, remaining risks (MS device-flow untestable without an account → listed, never silently skipped)

### Phase C — Make it easy (~3h)

- [ ] First-run wizard, 3 screens: system check (Java/disk/GPU) + one-button instance download with real per-stage progress; account (Microsoft/Offline/skip); AI toggle with "Not now" equally prominent
- [ ] Home status board: PLAY only when green; every missing piece = fix-chip with a working one-click action [skill:desktop-app #1: no dead ends, ever]
- [ ] "Repair instance" — verify every stage hash, re-download only what's broken (reuses Phase B's recovery verbs one-to-one — no duplicate fix paths)
- [ ] RAM auto-suggest `min(8GB, sysRAM/2)`
- [ ] Empty/error states for every list and panel on the new screens [skill:desktop-app: sentence + action button, never "(empty)"]

### Phase D — AI control center (~6h)

*[skill:ai-studio] Page anatomy, top to bottom. The build order matches the anatomy: each layer proves the one above it. **Corrected cut order** — the playground must exist before the instructions editor can live-preview into it:*

- [ ] **D1 Status row**: server dot+word (never dot-only), endpoint, Start/Stop/Restart, auto-start toggle, memory used, diagnostics button [skill:ai-studio #2]
- [ ] **D2 Setup hero** (only when Ollama missing): ONE Install button — winget, progress, auto-serve, verified. Never a URL, never a terminal instruction [skill:ai-studio #1]
- [ ] **D3 Model manager**: installed cards (friendly name primary — "Qwen 2.5 — fast, runs on anything", tag as metadata; tier badge; Set active / Delete-confirm with the model name in the modal + active-model warning; Test→playground), curated 5 with honest hardware notes, custom pull with **queue**: independent progress bars, cancel, resume-on-restart [skill:ai-studio #3]
- [ ] **D4 Playground**: runs the game's EXACT pipeline (same endpoint/model/prompt builder — [skill:ai-studio #4, the #1 anti-pattern: a different code path is how you get "works in launcher, broken in game"]), tok/sec + ms per reply, collapsible live system-prompt preview, throwaway history with clear (labeled as such), model errors render as plain text in-thread with Retry — never a modal mid-chat
- [ ] **D5 Instructions editor**: textarea + 2000-char counter (over-cap disables Save, count red), preset chips, instant playground preview, "how this reaches the game" one-liner; saved to `llm.json` as `userPreamble` [skill:ai-studio #5]
- [ ] **D6 Tier badges + diagnostics**: tier tooltips say what's unlocked and what the next tier needs [skill:ai-studio #6: never guess]; diagnostics = per-check rows (label → status → fix button if failed); `/api/ai/capability` mirrors the in-game table
- [ ] Mod-side hook: `LlmPromptBuilder` appends `# Player instructions` from `llm.json` (~10 lines)
- [ ] New routes: `/api/ai/server`, `/api/ai/delete-model`, `/api/ai/chat`, `/api/ai/prompt-preview`, `/api/ai/instructions`, `/api/ai/capability`
- [ ] DoD [skill:ai-studio]: a user who never heard of Ollama can install, pull, chat, set instructions, and see tiers — all inside the AI page, hand-verified

### Phase E — Design rebuild (~6h)

*[skill:ui-visual-audit] Migration order is law: **tokens first, then components, then screens.** Never screen-by-screen ad-hoc. The measured audit findings become the literal acceptance criteria.*

- [ ] **E1 Tokens** — new `app.css`: 4 elevation surfaces (bg/surface-1/surface-2/surface-3, flat), 3 text levels (primary/secondary/muted — muted never for body copy), **one accent with exactly four jobs** (primary button, focus rings, active nav, progress — count them, >4 roles = accent inflation), ok/err/warn with shape redundancy for colorblind, one line color. **Acceptance: ≤10 hex literals in the entire file, ≤6 font sizes, ≤3 radii (8px cards / 6px inputs / 999px chips), all spacing on the 4px grid**
- [ ] **E2 Components** — with ALL six states each (default/hover/active/focus-visible 2px accent ring/disabled 50%/loading skeleton — [skill:desktop-app: a design without all six is not done]): btn (4 variants), card, field (label above, 8px gap, 32-36px), switch (not checkboxes), chip, table-row (40-44px, hover actions, no vertical lines), progress, toast, empty-state, skeleton
- [ ] **E3 Views** — rebuilt on the components: PLAY (hero: one headline, one supporting line, THE one primary button — the only saturated pixel [skill:desktop-app #2] + status chips), LIBRARY (cards with icons), ACCOUNT, AI STUDIO (D), SETTINGS (real form), LOGS. Sidebar 200px, accent left-bar active state (never glow), version at bottom muted. Content max-width ~900px centered. **Delete: starfield, vignette, every `.chamfer`, every letter-spaced ALL-CAPS micro-label**
- [ ] **E4 Motion** — 150ms hovers / 250ms panels / 400ms max; `prefers-reduced-motion` collapses everything to opacity-only. No animated backgrounds in a launcher, period [skill:desktop-app]
- [ ] **E5 Selector contract** — `ID_CONTRACT.md` listing all 73 app.js-referenced `id=`s (starfield/welcome-* die WITH their JS handlers removed in the same commit; ~20 new Studio IDs added); a guard test diffs the contract against the HTML
- [ ] **E6 Guard tests** [skill:ui-visual-audit: end with pinned assertions]: no `.chamfer` anywhere; `:focus-visible` count ≥ interactive-element count; font-size count ≤6; hex-literal count ≤10; zero `letter-spacing` on elements >10px; `prefers-reduced-motion` present; ID-contract coverage
- [ ] **Manual click-through** of every view in the real window at 100%/125% — the contract test asserts presence, not behavior; rotted handlers only surface by hand

### Phase F — Installer (~2h, strictly last)

- [ ] Inno Setup script → `%LOCALAPPDATA%\Voidfall` (per-user, no admin), replaces the broken desktop shortcut, Start Menu entry, uninstaller, embedded icon/version
- [ ] Portable zip alongside; CI builds both artifacts
- [ ] E2E the installer itself [skill:e2e]: install → working shortcut → our window; deliberately uninstall → shortcuts, files, and lock state all gone

---

## 4. The polish mega-list

### Launcher correctness
1. `--version "Voidfall-4.0.0"` hardcoded in launch args — derive from the jar
2. `versionInfo` mojibake (`1.21.1 A■ Fabric`) — encoding of the separator broke somewhere
3. `window.json` `maximized` field never captured (poll tracks size only)
4. Stale-lock UX: second launch should bring the first window to front, not just exit silently
5. `server-out.log` (98 bytes, junk) — remove the creator or gitignore it
6. `launcher.log` grows forever — rotation at 1MB with 3 backups
7. Crash reporting: a Go panic should write a crash dialog/log entry, not vanish
8. WebView2 runtime detection with a friendly install prompt on old Win10
9. Tray integration while the game runs ("Game running" state + Kill Game from tray) — planned in the window phase, deferred
10. `findModArtifact` warns but launches modless — should block PLAY with a "Build the mod" fix-chip
11. Instance mods staging only picks the newest jar — verify SHA mismatch never orphans a stale jar (the old same-size bug class)
12. Offline detection: if Mojang is unreachable AND cached assets are complete → offer an "offline launch" button

### Launcher UX
13. Wizard reuses Phase B's recovery verbs one-to-one (no duplicate fix paths)
14. Skin head rendering in the account card
15. Server address favorites + ping display on the PLAY screen
16. Disk-space pre-check before the wizard's download (fail early with numbers)
17. Download ETA on progress (bytes/sec rolling average)
18. Window title shows the mod build (`Voidfall Launcher — b113`)
19. Keybind cheatsheet export from the launcher (already exists in-game as docs)
20. App auto-update check with a pill (the pieces exist from the Ollama update flow)

### Game-side (the deferred half)
21. SettingsUI widget refactor (29 hand-written hit-test boxes → declarative rows) — pin the geometry with tests first, refactor until the pins stay green
22. `VoidCommand` registrar split (1,700 lines → per-family registrars, the introspector as the contract)
23. The in-game smoke checklist the seal wave deferred: browser click/type, toast dismiss/copy, mentor panel round-trip, fontScale drag, colorblind toggle, docs match help, all four easter eggs, one full blueprint→replay cycle

### Test & repo hygiene
24. Deterministic e2e scripts checked in (`scripts/e2e-play.ps1`, `e2e-probe.ps1` exist — keep, version them)
25. A Go source-scan guard pinning the settings-deadlock class: no route handler may call an `a.mu`-locking helper while holding `a.mu` (same pattern as the mixin guard)
26. Untracked plan files (`*_PLAN.md`) — archive into `docs/plans/` or delete; stop tripping over them
27. `.gitignore`: the root `VoidfallLauncher.exe` is now an intentional build output — route it to a `dist/` folder and un-ignore that, so the root stays clean

---

## 5. Overnight execution order

1. **`launcher.log` tail** → classify the exit → fix if it's a crash
2. **Finish Phase B**: LAUNCH gate (the game actually boots), then fault injection, tree-kill, state reconciliation. Commit per fix. [skill:e2e: the E2E run happens LAST in any session that changed launch-path code — so after Phase B's fixes, the golden path re-runs clean before moving on]
3. **Phase C** (wizard + status board) — commit
4. **Phase D** (AI control center, in the corrected anatomy order: status → setup → models → playground → instructions → diagnostics) — commit per layer
5. **Phase E** (design rebuild: tokens commit → components commit → views + guards commit)
6. **Phase F** (installer) — last, then e2e the installer itself
7. Polish items land inside their owning phase where possible; the rest as a final polish commit

Every commit builds (`go build`, `go vet`, `go test` from `launcher/`) before it lands. The golden path re-runs after the LAUNCH gate passes and after Phase F's installer. Tool-contract rules from section 2 apply to every single command.

**Morning report format** [skill:e2e]: per-gate PASS/FAIL with evidence (log excerpts over adjectives), fault-injection table, process-tree results, remaining risks, the commit list, what's hand-verified vs. remaining, and any finding that changed this plan.
