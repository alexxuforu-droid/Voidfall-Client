# PRIORITY — verified unfinished work

_Created 2026-09-07 during the root cleanup; P0 items landed the same day.
Every item below was verified against the CURRENT source by hand — not
copied from a plan. Plans live in `docs/plans/` (EVENT_HORIZON_PLAN.md =
7.0.0, ONE_VOID_PLAN.md = 5.0.0, STATUS_AND_ROADMAP.md = launcher). This
file is the honest remainder, in priority order. When something lands,
delete its line (don't check it off)._

## LANDED 2026-09-07 (P0 batch — guard: EventHorizonP0GuardTest)

- **P0.1 `/api/mod/build`** — implemented in `launcher/modbuild.go`:
  spawn `gradlew build -x test`, slog/SSE streaming, 409 on double-start,
  409 when no wrapper. UI surfaces the server's reason. Tests: modbuild_test.go.
- **P0.2 launcher root resolution** — `resolveRoot()` in main.go: upward
  probe from the exe dir for repo markers (2+ of build/libs, settings.gradle,
  gradlew, src), `--root` flag + `VOIDFALL_ROOT` env override, cwd fallback.
  Tests: roottest_test.go.
- **P0.3 dead internal "enabled" gates** — deleted from all 9 modules
  (AutoMiner, NoFall, AutoBlock, InstantMine, PacketMine, Nuker, VeinMiner,
  InventorySort, AutoTool). No module registers or reads one.
- **P0.4 fast-break dead gates** — PlayerInteractionManagerMixin deleted
  (its entire body was the dead gate); PlayerControllerMixin stripped to
  the live wand logic; InstantMine description tells the packet truth.
- **P0.6 safety cadence** — `tickEveryTick()` hook on Module; NoFall/
  AutoTotem/AutoHeal/AutoEat override it; the adaptive throttle no longer
  applies to them. CombatGuard already ticked unthrottled from the client loop.
- **P0.6b AutoMiner scanner** — scan via `WorldScanner.findBlocksCached`
  with an explicit SCAN_TARGETS registry (~72k reads → cached chunk reads),
  invalidateChunk on break, double-break fix (controller.breakBlock +
  attackBlock on the same tick → one attackBlock).

## P1 — modules rebuilt on paper only (Pillar 1 items still at v5.x behavior)

7. **AutoMiner is still not the flagship bot (P1.3 remainder).** The scanner
   cache landed (P0.6b), but there is no strip-mine fallback when no ore is in
   range, no tool-switch (`autoTool`/`switchToBestTool` absent), and no
   walk-to-ore pathing (`startPathing` absent); the settings are unchanged
   (scanRadius / maxBlocksPerTick / requireTool / avoidLava / priority / minValue).
   LANDED 2026-09-08: **InstantMine + PacketMine really are crosshair-first**
   (BreakMath vanilla pacing, START/ABORT/STOP, bedrock refusal, honest
   descriptions). This line claimed otherwise; the three source-pin guards
   that still described the v5.x shape were stale and are realigned.
8. **LANDED 2026-09-08 — Nuker shape modes.** Flat / Smash / Smart + a
   `vertical` radius + `protectOccupied` (never breaks under an entity) + the
   containers toggle are all live in `NukerModule.java`. Delete this line.
9. **LANDED 2026-09-08 — Goto stuck detection.** No-progress detection
   (`STUCK_TICKS` / `STUCK_EPSILON_SQ`) recalculates, then disables with a
   player-facing reason (`GotoModule.java`). Delete this line.
10. **ESP second wave not done**: no chams setting registered, block-entity
    scan only covers ores/debris/chests (no spawners/hoppers), passive-scan
    gating is partial (`ESPModule.java:111-115` landed items/xpOrbs).
11. **StructureRecognition**: settings for 12 structure types exist but
    detection is still the v1 heuristic sampler (surface-only samples,
    `StructureRecognitionModule.java:109-169`); heightmap fix, WaypointManager
    render, cache prune, and the 6 dead structure types from the plan are not
    implemented.
12. **Freecam still sets `player.noClip = true`** (`FreecamModule.java:59-60`)
    — the plan's "no noClip on the player" rebuild did not land; range checks
    remain doubled (`range * range` both sides).

## P2 — interface event horizon remainder

13. **The diamond identity (U3) is still unused** — `VoidGlyphs.G.DIAMOND` is
    built (`VoidGlyphs.java:181,286`) and referenced by NOTHING. No wordmark
    lockup, no onboarding step dots, no toast icon wells, no HUD empty state.
14. **Toast iconography (P2.6) not done** — toasts still render the `§7i`/`⧉`
    text glyphs (`NotificationManager.java:105,133`); no pixel-glyph icon wells
    or type stripes.
15. **ModuleListUI polish (P2.7) partial** — POWER row landed (5.1.0), but no
    sort chips (A-Z / POWER / STATE), favorites are still dead (no star toggle
    anywhere), empty-state diamond missing.
16. **Onboarding spotlight tour (P2.8) not done** — OnboardingScreen is still
    the OBSIDIAN_HAND 4-step modal panel (`OnboardingScreen.java:71-255`);
    no highlight rings on real surfaces, RSHIFT copy not fixed, step dots
    are squares not diamonds.
17. **SettingsUI declarative refactor (ONE_VOID P5.1, deferred item)** — the
    7.0.0 scroll landed on top of the old geometry; the 29 hand hit-tests and
    the `// rough offset` comment (`SettingsUI.java:656`) survive. 1,049 LOC.
18. **VoidCommand registrar split (ONE_VOID P5.2)** — still one 2,155-line
    file with a single register(); the CommandTreeIdentityTest snapshot guard
    (`qa/command-tree-snapshot.txt`) is in place, so the split is now safe to
    do mechanically.
19. **AiChatScreen still `extends Screen`** (ONE_VOID P5.3) — the only raw
    screen left; not migrated to VoidScreen/VoidRender.

## P3 — launcher repair remainder (beyond P0 above)

20. **Java-21 check (P3.4)** — no `java -version` probe anywhere in launcher;
    `/api/java` (routes.go:108) reports the path, not the version. No red
    fix-chip on wrong Java.
21. **External Modrinth-profile install (P3.3)** — no discovery of
    `%APPDATA%\ModrinthApp\profiles`, no copy-with-mismatch-warning flow.
22. **Artifact ordering by semver (P3.5)** — `findModArtifact()`
    (`launcher/mojang.go:112-146`) orders by build number then mtime, not
    semver→build→mtime; multiple versioned jars can pick the wrong one.
23. **Asset-index cache read / offline launch (P3.5)** — no offline detection
    path; every prepare hits the network when a cached index would do.
24. **AI Studio playground golden prompt is NOT embedded** (ONE_VOID P2.4) —
    `buildGameSystemPrompt()` (`launcher/ai_studio.go:382-384`) is still the
    one-sentence mirror; `qa/prompt-golden.json` exists (regenerated) but the
    launcher embeds nothing, so "the game's exact pipeline" is still ~150
    lines short of true. num_predict in the golden is still 100 (P2.7
    per-tier profiles landed mod-side only).
25. **Launcher-side autonomy switch (ONE_VOID P3.7)** — mod has NONE/MANUAL/
    FULL; launcher Settings has no equivalent control.

## P4 — QA gates that have never run (all three still pending game runs)

26. **Screenshot L5** — `qa/Screenshot_L5_Gate.md` "placeholder PASS b40,
    real captures pending". vision_check.py exists; no captures exist.
27. **Xvfb Spark** — `qa/Xvfb_Spark_Gate.md` "scaffolded b43 — live ms
    pending". parse_spark reports 0 samples.
28. **Mineflayer BypassSoak** — `qa/Mineflayer_L4_BypassSoak.md` "fixture
    provisioned 2026-08-26, EULA gate blocks". Paper+GrimAC fixture verified;
    live soak never started.
29. **CI does not run gate_all / design-guard / pack forge / installer e2e**
    — `.github/workflows/build.yml` runs gradle build + go test only. The
    "red build is actually possible" promise (ONE_VOID P6.4) is unmet. No
    dist/portable artifacts on tag.
30. **In-game smoke checklist** (browser click/type, toast dismiss/copy,
    mentor round-trip, fontScale, colorblind, docs-match-help, 4 easter eggs,
    blueprint→replay) — `e2e-qa-boot.ps1` + QaHarness automate selftest/
    moduletest; the human checklist items remain unsigned.
31. **Human click-through of the launcher UI at 100%/125%** — STATUS_AND_
    ROADMAP §3 first item; screenshot only proves it renders.

## P5 — polish backlog (unchanged from STATUS_AND_ROADMAP §3)

32. Skin head in the account card (mc-heads already used; UI has no img).
33. Server favorites + ping display.
34. Disk-space pre-check before wizard download.
35. Download ETA (rolling bytes/sec).
36. Window title shows mod build (currently static).
37. Stale-lock UX: second launch focuses the first window (lock errors out
    instead — `main.go:328-329`).
38. `window.json` maximized capture (state struct has the field; load never
    applies it).
39. Crash reporting: launcher panic → crash dialog/log entry.
40. WebView2 runtime detection + friendly prompt on old Win10.
41. Tray integration while game runs (deferred from Phase A).
42. Offline launch button when Mojang unreachable but assets cached.
43. Go source-scan guard: no route handler may call an a.mu-locking helper
    while holding a.mu (the Phase B deadlock class — javaExe was hand-fixed
    at main.go:452-461, the guard test was never written).

---

## Verification notes (what WAS found done, for the record)

So nobody re-audits: 5.0.0 (ONE_VOID) landed for real — ModuleNameResolver +
PhantomModuleGuardTest, ESPModule/StructureRecognition registered (ModuleManager
:108-109), presets fixed, selftest fixed, tiers.json exported + launcher reads
it (P2.3), rolling 6-turn memory (P2.5, AiOrchestrator), SSE streaming
typewriter (P2.6, LLMBridge:388+/AiChatScreen), autonomy ladder (P3.7 mod-side),
swarm as named goals + `/voidfall swarm add` (P3.5), wand + CopyPaste +
blueprint open (P3.4/P5.2), CommandTreeIdentityTest snapshot. 6.0.0 (SUPERNOVA)
landed — CombatPackets/CombatGuard/ProvingGround, Timer re-entrancy fix,
ApexProtocolTest pins it. 7.0.0 (EVENT_HORIZON) landed for: Placement helper,
InvOps (AutoTotem/AutoHeal/AutoEat/Elytra clicks), power ladders via
powerScale/powerInterval, VoidUI preset hitbox geometry (U1), SettingsUI
scrolling + fake-knob purge (U2), HUD power pips + ENGAGED chip (U3), NoSlow
for real (KeyboardInputMixin), Scaffold raycast/Expand/Tower, VeinMiner
rebuild, Fly anti-kick, Goto arrival+sprint, AutoBridge whitelist. Contrast
gate passes 3-surface; pack validates 5.1.0; full JUnit suite green (484
tests); gate_all 5/5 layers green as of this file's writing.
