# Voidfall — Status & Roadmap

_Last updated: 2026-09-02, end of overnight session. Single source of truth: per-gate verdicts with evidence, what remains, and the tool-discipline contract. Phases are named by what they do._

---

## 1. Morning report — overnight session results

### Per-gate verdicts

| Gate | Verdict | Evidence |
|---|---|---|
| Prepare pipeline | **PASS** (pre-existing) | 3,911/3,911 assets, client.jar, natives → `stage:ready` |
| **Gate 5 LAUNCH** | **PASS** | `e2e-launch-full.ps1`: `status=running stage=in game`, window `[Minecraft* 1.21.1]`, java alive 20s+, `PROCESS TREE CLEAN` after stop. Re-verified twice more after later changes (18:20, 18:22 runs) |
| Fault injection (5) | **PASS 5/5** | `e2e-faults.ps1` matrix: assets-renamed → re-downloads (1m13s); invalid java → plain `configured java not found` error; corrupt lib → sha1 catch + re-download; mod missing → blocked with build guidance; launcher killed mid-game → game dies too |
| Process-tree | **PASS** | Game is killed with the launcher on force-kill (Job Object with verified `IsProcessInJob` membership + a self-watchdog process as belt-and-suspenders because this system's EDR neutralizes job membership) |
| Design contract (E6) | **PASS** | `design-guard.ps1`: 104/104 ID contract, 6 font sizes, 2 hex literals outside `:root`, 12 focus-visible rules, no chamfer/starfield/an animated backgrounds, reduced-motion collapse |
| UI smoke | **PASS** | All new AI-studio endpoints HTTP 200; UI serves; screenshot at `launcher-data/ui-smoke/01-play.png` — **human visual review still pending** |
| Mod compile | **PASS** | `gradlew compileJava` green with the `llmUserPreamble` hook |
| Installer e2e (F) | **PASS** | `e2e-installer.ps1`: silent install exit 0, exe + loader libs present, Start Menu + desktop shortcuts, INSTALLED launcher serves api/state HTTP 200, silent uninstall exit 0, install dir + Start Menu fully removed |

### The two launch-blockers that died tonight

1. **Fabric loader deps** (previous session): Knot's `verifyClasspath` needs ASM jars exactly once; we shipped zero. Fixed in `downloadFabricLoaderDeps()`.
2. **Intermediary mappings** (this session): mods reference `net.minecraft.class_2960`; the client runs obfuscated (`fgo.<init>` in the 05:25 crash). Knot needs `intermediary-1.21.1.jar` on the classpath to runtime-remap. Added as a seventh dep, sha1 `4b96f586…` verified against maven.fabricmc.net.

### Commits (this session)

- `b5de59f` repo hygiene: plans → `docs/plans/`, `launcher-data/` + downloaded content gitignored, dead-end scripts deleted, `KeybindHelpScreen` deletion closed
- `5c45967` Gate 5: intermediary + derived `--version` — **the game boots**
- `b16b5ce` fault injection 5/5 + orphan-game guard (Job Object + watchdog) + java-path honesty fix
- `85b924c` Phases C+D+E: "The Void" design rebuild (deleted UI, rebuilt from the design skill), AI control center D1–D6, first-run wizard, fix-chips, repair verb, RAM auto-suggest, mod-side instructions hook
- `7b693ad` Phase F: per-user Inno Setup installer + portable zip, e2e verified
- (uncommitted) log rotation 1MB×3, e2e wait hardening

### Known caveats / hand-verified vs remaining

- **Visual review of the new UI is NOT done** — screenshot exists (`launcher-data/ui-smoke/01-play.png`); contract tests assert structure, not beauty. First thing in the morning: open the launcher and click through every view at 100%/125%.
- AI Studio DoD ("an Ollama-never-heard user installs, pulls, chats, sets instructions, sees tiers") is implemented but was NOT hand-verified end-to-end — no clean-machine test was possible (Ollama absent here; `where ollama` empty). The one-button install path is wired per D2.
- Watchdog is Windows-only; on macOS/Linux the game relies on process-group signaling (untested on those platforms).
- The e2e stop-check once showed a false leftover (watchdog polling lag); harness wait hardened to 6s.

---

## 2. Tool discipline — the binding contract

Every rule is evidence-based on a failure that happened. Violating any costs the night.

1. **No inline PowerShell one-liners containing quotes, JSON, or more than one pipe.** Write a `.ps1` with the `write` tool, run with `-File`.
2. **ASCII-only in scripts and process-visible error strings** (a mojibake em-dash appeared in a launcher error string this session — rule now covers Go error text too).
3. **Every command gets an explicit timeout.** Never the default.
4. **Two identical failures = change strategy.** Never a third retry.
5. **Never chain across toolchains** (`go test` from `launcher/`, `gradlew` from root; never `&&` between them).
6. **Every spawned process is tracked** (PID printed, explicit cleanup in the same script).
7. **Request bodies in `.json` files**, never `-d '...'`.
8. **Use grep/read/edit tools, not `findstr`/`type`/`echo`.**
9. **Never delete files a build step just produced.**
10. **Poll loops print every iteration and have a hard deadline.**
11. **After every fix: rebuild → retest → commit.** No fix piles up unverified.
12. **Validate test harnesses against known-good AND known-bad before trusting them** (two harness bugs this session: wrong JSON field name `java` vs `javaPath`; size assertion `>1000KB` vs actual 712KB).

---

## 3. What's left (post-overnight)

### Morning (in order)

- [ ] **Visual click-through** of the new UI in the real window at 100%/125% — every view, every state; screenshot only proves it renders
- [ ] Verify wizard flow on a wiped `localStorage` (`voidfall:wizardDone` key)
- [ ] AI Studio DoD hand-run: one-button install → model pull → playground chat → instructions → tiers (needs Ollama or a clean machine)
- [ ] Rebuild `dist\` artifacts with the log-rotation binary (`scripts\build-dist.ps1`), re-run `e2e-installer.ps1`

### Game-side (deferred, unchanged)

- [ ] SettingsUI widget refactor (29 hit-test boxes → declarative rows)
- [ ] `VoidCommand` registrar split (1,700 lines → per-family)
- [ ] In-game smoke checklist: browser click/type, toast dismiss/copy, mentor round-trip, fontScale, colorblind, docs match help, four easter eggs, one blueprint→replay cycle

### Test & repo hygiene (small)

- [ ] Go source-scan guard: no route handler may call an `a.mu`-locking helper while holding `a.mu`
- [ ] Root `VoidfallLauncher.exe` → `dist/` as the canonical home (currently both exist; `.gitignore` covers the pattern)
- [ ] CI wiring for both artifacts (build-dist + build-portable on tag)

### Polish backlog (nice-to-have, each <30min)

- [ ] Skin head in the account card (mc-heads already used for MSA)
- [ ] Server address favorites + ping display
- [ ] Disk-space pre-check before wizard download
- [ ] Download ETA (bytes/sec rolling average)
- [ ] Window title shows mod build (`Voidfall — b113`)
- [ ] Stale-lock UX: second launch focuses the first window
- [ ] `window.json` maximized capture
- [ ] Crash reporting: a launcher panic writes a crash dialog/log entry
- [ ] WebView2 runtime detection + friendly prompt on old Win10
- [ ] Tray integration while game runs (deferred from Phase A)
- [ ] Offline detection → "offline launch" button when Mojang is unreachable but assets are cached

---

## 4. Priority when time runs short

Launch (done) > hand-verify UI > AI DoD hand-run > CI > polish backlog. A launcher that launches with an unreviewed-but-contract-tested UI beats a beautiful wedge.
