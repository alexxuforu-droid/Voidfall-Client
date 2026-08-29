# Voidfall Client - Current Handoff

Updated: 2026-08-27
Workspace: `Z:\Roblox HACKER\Void client`

This file is the current project-state record. The original
17-compiler-error recovery is complete; do not follow its stale instructions
to re-run intermediary-source recovery or initialize Git without reviewing the
existing working tree first.

## Canonical document map

- `PROJECT_STATE.md`: current context, verified environment, and next actions.
- `ROADMAP_STATUS.md`: completion inventory and live verification gates.
- `BACKLOG.md`: prioritized open work only.
- `roadmap_v4.md`: current implementation scope.
- `THEME.md` and `STYLE_GUIDE.md`: visual and interaction rules.
- `TEST_RESULTS.md`, `CHANGELOG.md`, and `DEVLOG.md`: evidence, release history,
  and chronological engineering notes.

## Current verified state

- Minecraft target: Fabric 1.21.1, Yarn build 3, Java 21-compatible codebase.
- Latest completed build: `build/libs/void-client-4.0.0-b94.jar`; `gradle.properties`
  has advanced `mod_build` to 95 for the next build.
- `gradlew cleanTest test --no-daemon`: passed; 145 JUnit tests passed with zero
  failures or errors.
- `gradlew build --no-daemon`: passed after the StatusUI/profile feedback slice.
- StatusUI now consumes immutable `ModuleSnapshot` values through `ModuleFacade`;
  PresetsUI reports failed saves/loads instead of showing false success.
- `python validate_pack.py`: passed; v4 resource pack, 55 ZIP entries, no
  backslash paths, and matching version stamps.
- `go test ./...` in `launcher`: passed, including the Windows lock-owner fix.
- `python qa/gate_all.py --no-build`: passed (77/77 QA, pack validation,
  contrast audit, Spark harness checks).
- Launcher integrity now uses a per-root lock, stale-PID recovery, SHA-256
  verification, atomic `.part` staging, and rollback backup.
- Module lookup/visibility now includes normalized names, command suggestions,
  filtered `/voidfall list|modules [query]`, and visible/active UI counts.
- No Chrome process was launched by the latest test; launcher browser opening is
  delegated to the operating system without a private browser profile.

## Latest local server/client test

- Paper `1.21.1-133` is pinned at `qa/paper/1.21.1/paper-1.21.1-133.jar`.
- Paper SHA-256: `39bd8c00b9e18de91dcabd3cc3dcfa5328685a53b7187a2f63280c22e2d287b9`.
- Stable GrimAC `2.3.73` is installed at
  `qa/paper/1.21.1/plugins/grimac-bukkit-2.3.73.jar`.
- GrimAC SHA-512 is recorded and verified in `qa/paper/grimac.json`.
- The fixture is localhost-only, offline-mode, and must not be exposed to a
  network or used to evade anti-cheat on third-party servers.
- Mineflayer observer smoke test: passed twice; latest run logged in, spawned,
  completed 5 seconds with 72 physics ticks, and disconnected cleanly.
- The Paper process was stopped afterward; port 25565 is free.
- `qa/paper/1.21.1/eula.txt` currently contains `eula=true`, accepted for the
  local fixture. Do not silently change or propagate this to production.

## Remaining work, in priority order

1. Finish the UI migration: move `ModuleListUI`'s legacy inspector/settings
   renderer onto snapshot/application values, then add a shared console model
   and state feed instead of growing direct registry access. HudOverlay and
   StatusUI already use the facade for their live module data.
2. Complete the launcher manual gates: isolated instance launch, latest
   artifact staging, resource-pack presence, optional-mod version matching,
   and the offline/local fixture flow. Never log or commit tokens.
3. Complete live-only visual gates: Spark p95 measurements, 30 fps capture,
   six-surface screenshot gate, and `/voidfall fx PLAY ALL`.
4. Add local fixture tests for module lifecycle, settings persistence,
   emergency stop, and launcher API validation. These are compatibility and
   regression checks, not anti-cheat evasion tests.
5. Before release, run the full build/QA suite again, inspect `git diff` for
   unrelated generated changes, and decide deliberately whether/how to commit.

Multiplayer cheat effectiveness, anti-cheat evasion, packet spoofing, target
automation against real players, and stealth tuning are not implementation or
verification targets for this project. Existing legacy code in those areas is
not evidence that those capabilities are supported or safe.

## Commands for the next operator

```powershell
# Start the bounded local server after reviewing the EULA.
powershell -ExecutionPolicy Bypass -File .\qa\start_paper_qa.ps1

# In another terminal, connect the independent observer.
node .\qa\mineflayer_bot.js --host 127.0.0.1 --port 25565 --username observer --duration 600

# Build and test source changes.
gradlew build --no-daemon
go test ./...
python .\qa\gate_all.py --no-build
```

Stop the exact Paper process after testing and verify that port 25565 is free.
Avoid launching Chrome, broad cleanup commands, Git reset/checkout, or any
third-party-server testing without explicit user direction.

## Local fixture testing boundary

Use Mineflayer only as a bounded observer for the localhost Paper fixture; do
not use it as a target for multiplayer cheat testing. Start the localhost
fixture, observe connection/lifecycle behavior, and reset the world/player
state between compatibility checks. Enumerate safe local modules from
`ModuleManager.getModules()` at runtime so new modules cannot be skipped.

For each module, record only objective local-server observations:

- module name and settings used
- test duration and action performed
- GrimAC violation/check messages
- rubberband or correction count
- kick/disconnect status
- client/server errors and TPS impact

Assign a defensive compatibility result only after the run:

- `HIGH`: one or more of 3-5 repetitions produces a GrimAC flag, correction,
  kick, disconnect, or severe repeatable server anomaly. Include the exact
  check/message and the repetition where it appeared.
- `MEDIUM`: no immediate kick, but a violation, correction, or abnormal server
  response repeats in at least one run or appears intermittently. Record the
  frequency and the action that preceded it.
- `LOW/UNCONFIRMED`: a single bounded run produces no recorded violation,
  correction, kick, or error, but the sample is too small to support a stable
  conclusion. This is not a guarantee of safety or non-detection.
- `VERY_LOW_OBSERVED_RISK`: 3-5 independent repetitions produce no recorded
  GrimAC violation, correction, kick, disconnect, or server anomaly under the
  documented fixture and settings. This means only that no signal was observed
  in those runs; it must never be described as `UNDETECTED`, safe, or freely
  usable outside the controlled test.
- `NOT TESTABLE`: the module needs an unavailable world, item, permission,
  target, input, or server condition. Explain the missing prerequisite rather
  than treating it as a clean result.

Never label a module `safe`, `undetectable`, or `use freely`, and never modify
timing/packet behavior to improve the result. This is a local compatibility
and false-positive test only. The previous GUI attempt reached Fabric startup
but was stopped before connection; it is not a module result.
