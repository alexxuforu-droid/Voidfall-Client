# Voidfall — Status & Roadmap

_Last updated: 2026-09-02, early AM. Single source of truth: what's done, what broke, what's left, the tool-discipline contract, and the overnight run order. Phases are named by what they do — no codenames. All four skills consulted; their rules are cited inline as [skill: ...]._

---

## 1. Where we actually are

### Session scoreboard

| Item | Status |
|---|---|
| Native window (Phase A) | **DONE** — committed `ae04e82`, 5/5 gates passed |
| Settings deadlock fix | **DONE, COMMITTED** (`63d4428`) — the wedge that made "it doesn't work" real |
| Prepare pipeline | **VERIFIED** — 3,911/3,911 assets, client.jar, natives → `stage:ready` |
| Classpath natives-exclusion fix | **DONE** — committed in `63d4428`? **NO — see uncommitted list** |
| Fabric loader deps | **JUST FIXED, needs commit + verify** — see "The win" below |
| Launch gate (game boots) | **IN PROGRESS — one bug down, testing next** |

### The win of the night: the real launch-blocker, found and fixed

Three hypotheses were killed with evidence before the truth surfaced:

1. ~~LWJGL natives jars duplicate classes~~ — excluded natives from classpath (real bug, fixed, but not THE bug)
2. ~~cmd quoting mangles the classpath~~ — real too (every batch `%CP%` run showed the error; probe via other transports did too — all dead ends)
3. **THE BUG**: Knot's `verifyClasspath` (decompiled from the actual shipped `LoaderUtil.class` — bytecode, instruction by instruction) does TWO checks:
   - `FabricLoader.class` visible exactly once → we passed (probe: total=1)
   - `org/objectweb/asm/ClassReader.class` visible **exactly once** → we had it **ZERO times** → size 0 ≠ 1 → `IllegalStateException` with an **empty list** (hence the confusing "duplicate ASM classes found on classpath: " with nothing after it)

Root cause: our launcher ships `fabric-loader-0.16.5.jar` but **none of its runtime dependencies**. Fabric's own launch metadata (`meta.fabricmc.net/v2/versions/loader/1.21.1`) lists exactly what we're missing, with hashes:

```
org.ow2.asm:asm:9.10.1                  sha1=ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236
org.ow2.asm:asm-analysis:9.10.1          sha1=8d49f14d51f632cb1d87c88d1ceaf50db0d8af1b
org.ow2.asm:asm-commons:9.10.1          sha1=4229e4c55fd8e01c23f9fe9884075cc628aacc50
org.ow2.asm:asm-tree:9.10.1             sha1=e244332a17564c1d1572449399a842de35881be2
org.ow2.asm:asm-util:9.10.1             sha1=7bb9d450e8d4cbf9f9e04096c44bbfe7fba80b15
net.fabricmc:sponge-mixin:0.17.4+mixin.0.8.7  sha1=5f66cc9f59b8efaa942155a3d5a30599bf6640dd
```

**Fix implemented in `launcher/mojang.go`**: `downloadFabricLoaderDeps()` — fetches all six from `https://maven.fabricmc.net/` into `libraries/`, sha1-verified, idempotent, called from `ensureVersion()`. Builds + vets + tests green. Exe rebuilt. **NOT YET COMMITTED — commit it first thing.**

### The chain of dead-end evidence (so nobody re-walks it)

| Method tried | Result | Lesson |
|---|---|---|
| Batch `set CP="..."` + `%CP%` | duplicate-ASM error (consistent) | cmd quoting is a tar pit |
| `ProcessStartInfo.Arguments` with joined args | `HACKER\Void` main class not found | spaces split the `-cp` value |
| Java `@argfile` | `could not open Z:\Roblox` | argfiles also split on spaces inside unquoted lines |
| `CLASSPATH` env var | duplicate-ASM error (reproduced cleanly!) | — actually the real error all along |
| `CpProbe` (count resources on exact CP) | FabricLoader=1, ClassReader=0 | the smoking gun → zero ASM → size≠1 → crash |

### Tool-discipline failures of the night (contract violations to not repeat)

1. Em-dashes in PS scripts (`—`) broke parsing under PS 5.1 → **ASCII-only in all scripts** (already violated once more with `manual-launch.bat` writing `—` in output text; benign in output, fatal in code)
2. Nested parens in double-quoted PS strings (`("... ($var) ...")`) → parse errors → use string concatenation
3. `Start-Process -RedirectStandardError` + `WaitForExit(ms)` lost all async output on fast-exit processes → use full `ReadToEnd()` or file redirects
4. A bisect harness that only checked `-match "duplicate"` labeled the class-not-found failure as "OK" → **validate harnesses against a known-good and a known-bad case before trusting them**
5. Inlining JSON bodies into `powershell -Command` → write `.ps1` files (this rule saved hours once followed)

### Uncommitted work (commit order)

1. `launcher/mojang.go` — the fabric-loader deps fix (the win) + `launch.go` natives-exclusion (both build green)
2. `scripts/`: `manual-launch.ps1`, `boot-test.ps1`, `knot-bisect.ps1`, `cp-probe.ps1`, `cp-check.ps1`, `loader-deps.ps1` — the debug trail; keep the useful ones (`boot-test`, `loader-deps`), delete the dead ends
3. `launcher-data/*.txt` debug files — do NOT commit (add `launcher-data/` already gitignored? verify)
4. `STATUS_AND_ROADMAP.md` updates (this file)

---

## 2. Tool discipline — the binding contract

Every rule below is evidence-based on a failure that happened. Violating any costs the night.

1. **No inline PowerShell one-liners containing quotes, JSON, or more than one pipe.** Write a `.ps1` with the `write` tool, run with `-File`.
2. **ASCII-only in scripts.** No em-dashes, smart quotes, or unicode in PS1/BAT code (output strings OK if simple).
3. **Every command gets an explicit timeout.** Never the default.
4. **Two identical failures = change strategy.** Never a third retry.
5. **Never chain across toolchains** (`go test` from `launcher/`, `gradlew` from root; never `&&` between them).
6. **Every spawned process is tracked** (`-PassThru`, print PID, explicit cleanup in the same script).
7. **Request bodies in `.json` files**, never `-d '...'`.
8. **Use grep/read/edit tools, not `findstr`/`type`/`echo`.**
9. **Never delete files a build step just produced.**
10. **Poll loops print every iteration and have a hard deadline.**
11. **After every fix: rebuild → retest → commit.** No fix piles up unverified. [skill:e2e]
12. **Validate test harnesses against known-good AND known-bad before trusting them.**

---

## 3. Everything still to be done

### Phase B — Verify launch (in progress, closest gate first)

- [ ] **Commit the fabric-loader deps fix + natives fix** (build green, tests green)
- [ ] **GATE 5 — LAUNCH**: `scripts\boot-test.ps1` (ClassPath env variant) → but better: re-run the real launcher (`scripts\e2e-play.ps1 -Launch`). Evidence: java alive 45s+, MC window title, `game status:running`, then `tasklist` clean after kill
- [ ] If the ASM jars download + launch succeeds: **fix the hardcoded `--version "Voidfall-4.0.0"`** in `launch.go:147` → derive from the jar (it's cosmetic — the game version string in the crash report)
- [ ] If any new failure: capture full stderr to file (the launcher pipes game logs via `/api/logs` — use `scripts\e2e-logs.ps1`)
- [ ] Fault injection [skill:e2e #4], each must surface plain words + one-click recovery:
  - [ ] Assets dir renamed → re-download
  - [ ] Java path invalid → "Find Java"
  - [ ] Corrupt one library → sha1 catches, re-downloads
  - [ ] Mod jar missing → block PLAY with "Build the mod" fix-chip
  - [ ] Kill mid-download → resume on restart
- [ ] Process-tree [skill:e2e #5]: kill launcher → game cleaned; kill game → state truthful; double-launch yields; `tasklist` clean
- [ ] State reconciliation [skill:e2e #6]

### Phase C — Make it easy (~3h)

- [ ] First-run wizard, 3 screens (system check + one-button instance download w/ real per-stage progress; account; AI toggle with "Not now")
- [ ] Home status board: PLAY only when green; every missing piece = fix-chip with a working action [skill:desktop-app: no dead ends]
- [ ] "Repair instance" — hash-verify every stage, re-download only what's broken (reuses Phase B's recovery verbs)
- [ ] RAM auto-suggest `min(8GB, sysRAM/2)`
- [ ] Designed empty/error states on every new panel [skill:desktop-app]

### Phase D — AI control center (~6h; anatomy order [skill:ai-studio])

- [ ] **D1 Status row**: dot+word, endpoint, Start/Stop/Restart, auto-start toggle, memory, diagnostics btn
- [ ] **D2 Setup hero** (runtime missing only): ONE Install button — winget, progress, auto-serve, verified. Never a URL/terminal [skill:ai-studio #1]
- [ ] **D3 Model manager**: friendly-name cards (tier badge, Set active / Delete-confirm / Test→playground), curated 5, custom pull queue w/ cancel + resume [skill:ai-studio #3]
- [ ] **D4 Playground**: the game's EXACT pipeline (endpoint/model/prompt builder) — [skill:ai-studio #4: different code path = "works in launcher, broken in game"] — tok/sec + ms per reply, collapsible system-prompt preview, throwaway history, in-thread errors with Retry
- [ ] **D5 Instructions editor**: textarea + 2000-char counter (over-cap disables Save), preset chips, instant playground preview; `llm.json` `userPreamble` [skill:ai-studio #5]
- [ ] **D6 Tier badges + diagnostics**: tooltips say what's unlocked + what the next tier needs [skill:ai-studio #6]; per-check rows label→status→fix; `/api/ai/capability`
- [ ] Mod-side hook: `LlmPromptBuilder` appends `# Player instructions` from `llm.json` (~10 lines)
- [ ] Routes: `/api/ai/server`, `/api/ai/delete-model`, `/api/ai/chat`, `/api/ai/prompt-preview`, `/api/ai/instructions`, `/api/ai/capability`
- [ ] DoD: an Ollama-never-heard user installs, pulls, chats, sets instructions, sees tiers — all inside the AI page, hand-verified

### Phase E — Design rebuild (~6h; migration order is law [skill:ui-visual-audit])

- [ ] **E1 Tokens**: 4 surfaces (bg/s1/s2/s3), 3 text levels, one accent with EXACTLY four jobs (primary btn, focus rings, active nav, progress), ok/err/warn w/ shape redundancy, one line color. **Acceptance: ≤10 hex literals in the entire app.css, ≤6 font sizes, ≤3 radii (8/6/999), 4px spacing grid**
- [ ] **E2 Components**: ALL six states each (default/hover/active/focus-visible 2px accent/disabled 50%/loading skeleton) [skill:desktop-app: not done without all six]: btn ×4, card, field (label above, 8px gap, 32-36px), switch, chip, table-row (40-44px, hover actions), progress, toast, empty-state, skeleton
- [ ] **E3 Views**: PLAY (hero: one headline, one line, THE primary button — the only saturated pixel + status chips), LIBRARY (cards w/ icons), ACCOUNT, AI STUDIO, SETTINGS (real form), LOGS. Sidebar 200px accent left-bar. Max-width ~900px. **Delete: starfield, vignette, every `.chamfer`, every letter-spaced ALL-CAPS micro-label**
- [ ] **E4 Motion**: 150/250/400ms only; `prefers-reduced-motion` collapses all; no animated backgrounds [skill:desktop-app]
- [ ] **E5 ID_CONTRACT.md**: all 73 app.js-referenced ids preserved (starfield/welcome-* die WITH their JS handlers removed in the same commit; ~20 new Studio ids added); guard test diffs contract vs HTML
- [ ] **E6 Guard tests**: no `.chamfer`; focus-visible count ≥ interactive elements; font sizes ≤6; hex ≤10; zero letter-spacing >10px; reduced-motion present; ID-contract coverage
- [ ] **Manual click-through** every view in the real window at 100%/125% (the contract test asserts presence, not behavior)

### Phase F — Installer (~2h, strictly last)

- [ ] Inno Setup → `%LOCALAPPAPPDATA%\Voidfall` (per-user, no admin), replaces the broken desktop shortcut, Start Menu, uninstaller, embedded icon/version
- [ ] Portable zip; CI builds both artifacts
- [ ] E2E the installer [skill:e2e]: install → working shortcut → our window; uninstall removes everything

---

## 4. Polish mega-list

### Launcher correctness
1. ~~`--version "Voidfall-4.0.0"` hardcoded~~ → derive from jar (scheduled in Phase B post-launch)
2. `versionInfo` mojibake (`1.21.1 A■ Fabric`) — encoding of the separator
3. `window.json` `maximized` never captured
4. Stale-lock UX: second launch should focus the first window, not exit silently
5. `server-out.log` (junk) — remove or gitignore
6. `launcher.log` rotation at 1MB × 3
7. Crash reporting: a panic should write a crash dialog/log entry, not vanish
8. WebView2 runtime detection + friendly install prompt on old Win10
9. Tray integration while game runs (state + Kill Game) — deferred from Phase A
10. `findModArtifact` warns but launches modless — block PLAY with a fix-chip
11. Mods staging: verify SHA mismatch never orphans a stale jar
12. Offline detection: Mojang unreachable + cached assets complete → "offline launch" button

### Launcher UX
13. Wizard reuses Phase B recovery verbs (no duplicate fix paths)
14. Skin head in the account card
15. Server address favorites + ping display
16. Disk-space pre-check before wizard download
17. Download ETA (bytes/sec rolling average)
18. Window title shows mod build (`Voidfall Launcher — b113`)
19. Keybind cheatsheet export (exists in-game as docs)
20. App auto-update pill (pieces exist from the Ollama flow)

### Game-side (deferred)
21. SettingsUI widget refactor (29 hit-test boxes → declarative rows; pin geometry first)
22. `VoidCommand` registrar split (1,700 lines → per-family; introspector as contract)
23. In-game smoke checklist: browser click/type, toast dismiss/copy, mentor round-trip, fontScale, colorblind, docs match help, four easter eggs, one blueprint→replay cycle

### Test & repo hygiene
24. e2e scripts checked in (`e2e-play.ps1`, `boot-test.ps1`, `loader-deps.ps1`); delete dead-end scripts
25. Go source-scan guard: no route handler may call an `a.mu`-locking helper while holding `a.mu` (the deadlock class)
26. Plan files (`*_PLAN.md`) → archive to `docs/plans/` or delete
27. Root `VoidfallLauncher.exe` → move to `dist/` (build output, not repo root)
28. `launcher-data/` verified gitignored (debug .txt files must not leak into commits)

---

## 5. Overnight execution order (the loop to run until dawn)

**After every fix: rebuild (`go build ./... && go vet && go test` from `launcher/`) → re-verify → commit. [skill:e2e]**

1. **Commit the fabric-loader deps fix** (already built + tested green)
2. **Gate 5 LAUNCH**: run `scripts\e2e-play.ps1 -Launch` (the real launcher path). If green:
   - kill game + launcher, verify `tasklist` clean
   - fix the hardcoded `--version` string, rebuild, quick re-verify, commit
3. **Phase B remainder**: fault injection → process-tree → state reconciliation; each fix committed
4. **Phase C** wizard + status board (commit)
5. **Phase D** AI control center in anatomy order D1→D2→D3→D4→D5→D6 (commit per layer; routes + mod-side hook first, then UI)
6. **Phase E** design rebuild: E1 commit → E2 commit → E3+E5+E6 commit → manual click-through
7. **Phase F** installer, then e2e the installer
8. Polish items land in their owning phase; remainder as a final commit
9. **Update this file** with per-gate PASS/FAIL + evidence as each phase completes

**Morning report format** [skill:e2e]: per-gate PASS/FAIL with evidence (log excerpts over adjectives), fault-injection table, process-tree results, remaining risks, commit list, hand-verified vs. remaining, and any finding that changed this plan.

**Priority when time runs short**: B (launch) > C (easy) > E1-E3 (visible design) > D (studio) > E4-E6 (motion+guards) > F (installer). A launcher that launches with a plain UI beats a beautiful wedge.
