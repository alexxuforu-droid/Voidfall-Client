# README

_This folder holds the plan ledger. Reading order:_

| File | What it is | Status |
|---|---|---|
| `priority/PRIORITY.md` | **The live worklist** — every unfinished plan item, verified against current source 2026-09-07, in priority order | ACTIVE |
| `EVENT_HORIZON_PLAN.md` | v7.0.0 plan (modules ×23, UI ×9, launcher audits) | ~70% landed — see PRIORITY.md for the remainder |
| `ONE_VOID_PLAN.md` | v5.0.0 master plan (truth/brain/hands/face) | Landed — P5 refactors + P6 gates deferred, tracked in PRIORITY.md |
| `STATUS_AND_ROADMAP.md` | Launcher-era per-gate verdicts + tool discipline contract | Landed — hand-verify items live on in PRIORITY.md |

Plans are historical once shipped; `priority/PRIORITY.md` is the single
forward-looking file. When an item lands, delete its line there — that file
shrinks toward empty and then the release ships.
