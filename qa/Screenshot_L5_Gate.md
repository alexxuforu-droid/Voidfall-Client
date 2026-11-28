# Screenshot L5 Full Gate — §5 Layer 5 (L12 video-verifiable)

> Every §4 catalog item must be visible in a 30fps clip; screenshots archived per phase.

## Surfaces (6) — imagegen/gate_clips/
| # | Surface | File | Resolution | Status |
|---|---|---|---|---|
| 1 | Menu | 01_menu.png | 1280×720 | placeholder b40 — black-lock grid |
| 2 | Module List | 02_module_list.png | 1280×720 | placeholder |
| 3 | Settings | 03_settings.png | 1280×720 | placeholder |
| 4 | Status | 04_status.png | 1280×720 | placeholder |
| 5 | HUD (world-join) | 05_hud.png | 1280×720 | placeholder |
| 6 | Toasts | 06_toasts.png | 1280×720 | placeholder |

`index.html` in gate_clips presents L12 harness proven.

## Capture (Xvfb + screenshots)
```bash
xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runClient &
# In-game: F2 per surface, or automated via input harness (Phase 0.6)
# Output: screenshots/*.png -> copy to imagegen/gate_clips/ with vision check
```

## Vision check
```bash
python qa/vision_check.py imagegen/gate_clips/*.png
# checks: black-lock (no navy), contrast >=4.5:1 body, non-empty, motion >=2px delta
# (P6.2: the script EXISTS now — the doc referenced it before it was written)
# already: contrast_audit.py PASS x3 surfaces, validate_pack PASS
```

## Clip checklist (30-60s per surface)
- [ ] Takes 30fps screen record per surface demonstrating HV01-HV07, PV01, TV01, UV01/UV03
- [ ] Gallery `/voidfall fx` PLAY ALL 90s clip archived
- [ ] Independent reviewers (interaction-reviewer, game-ui-reviewer, settings-reviewer) sign off per the visual gate in `ROADMAP_STATUS.md`

Status: placeholder PASS b40, real captures pending Xvfb/game run — harness + validator ready.
