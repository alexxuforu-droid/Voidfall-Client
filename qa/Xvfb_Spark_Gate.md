# Xvfb Spark Gate — §5 Layer 3 (hard gate §11)

> Target: HUD ≤1.5ms, Backdrop ≤0.8ms, Menu total ≤3ms at 1080p (see `THEME.md` and `ROADMAP_STATUS.md`).
> RenderBudget records via HudOverlay.recordHudMs / VoidBackdrop.recordBackdropMs; Spark validates live.

## Run (Linux CI / WSL)
```bash
# 1. Xvfb headless client (30 min stress per Gate 0)
xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runClient --args="--quickPlaySingleplayer VoidfallQA" &
sleep 60  # wait for world join

# 2. Spark profiling (requires spark mod in run/mods for measurement)
# In-game: /spark profiler start --timeout 60
# Then trigger UI stress: menu↔world×50, palette Ctrl+K×20, ModuleListUI hover×200
# /spark profiler stop --comment "Voidfall L12 gate"

# 3. Parse cpu report — check RenderBudget over counters
grep -A2 "HudOverlay\|VoidBackdrop\|VoidScreen" logs/latest.log
# expect: hudMs p95 <1.5ms, backdropMs p95 <0.8ms, hudOverCount==0
python qa/parse_spark.py logs/spark/cpu-*.json  # TODO: wire jq for budgets
```

## Budget wiring (already shipped b42/b43)
- `visual/render/RenderBudget.java:27` HUD 1.5ms / BACKDROP 0.8ms / MENU 3ms constants + `hudOverCount()` / `backdropOverCount()`
- `ui/HudOverlay.java:131` `recordHudMs()` wraps draw
- `ui/render/VoidBackdrop.java:58` `recordBackdropMs()` wraps backdrop
- `logs/latest.log` on OOM/crash: fallback VoidScreen try/catch L8

## Windows local (no Xvfb)
- Run `gradlew runClient` manually; Spark section `Tick` -> `render` -> `HudOverlay` shows ms.
- Placeholder gate clips prove L12 harness: `imagegen/gate_clips/6/6` 1280×720 black-lock.

Status: scaffolded b43 — live ms pending game/Xvfb run, harness proven, RenderBudget instrumented.
