# Voidfall Config Layout

GLASS_MARROW Vein 4 (TIDE) — every persisted field, where it lives, and
who owns it. Schema version: **5** (`configVersion` in config.json).

---

## Schema history

| Version | Change |
|---|---|
| 1 → 2 | added `hudPanelPositions` |
| 2 → 3 | added `moduleHotkeys` |
| 3 → 4 | added the visual-signal controls (`visuals.*`) |
| 4 → 5 | **TIDE**: `moduleSettings` merged from the legacy `module_settings.json` into `config.json`; legacy file deleted after merge |

## `voidclient/config.json` — the mod config (schema v5)

| Field | Type | Default | Meaning |
|---|---|---|---|
| `configVersion` | int | 5 | schema stamp; drives migrations |
| `enabled` | bool | true | master kill-switch |
| `showNotifications` | bool | true | toast rendering |
| `showHud` | bool | true | HUD overlay rendering |
| `visuals` | object | — | reduced-motion/glow/particles, high-contrast, background & starfield intensity, uiScale (0.75–1.5) |
| `packetDisablerEnabled` … `spoofedBrand` | bool/str | off / "vanilla" | Phase 2 bypass toggles (all default OFF, zero overhead) |
| `llmEnabled` / `llmModel` / `llmEndpoint` | bool/str | false / qwen2.5:1.5b / http://localhost:11434 | AI orchestrator connection (the mod-side mirror; `llm.json` remains the launcher-shared contract) |
| `llmGpuMode` / `llmGpuLayers` | str/int | "auto" / -1 | GPU backend preference; read by the launcher |
| `swarmEnabled` + 4 swarm ints | — | off | Phase 4C swarm (opt-in) |
| `theme` | object | — | ThemeConfig (colors, opacity) |
| `safety` | object | — | lava/fall/mob checks, healthThreshold, autoEat/autoTotem, **requireConfirmation**, **skipConfirmations** (BEACON) |
| `automation` | object | — | antiDetection, humanLikeTiming, min/maxDelay, autoSwapTools, defaultPowerLevel |
| `moduleHotkeys` | map str→int | {} | module name → GLFW keycode |
| `browserPanel` / `browserQualityMode` | int[4] / int | null / 1 | browser overlay geometry + quality |
| `modulePowerLevels` | map str→int | {} | per-module power cap 0–5 |
| `hudPanelPositions` | map str→int[2] | {} | draggable panel positions |
| `moduleSettings` | map str→object | {} | **NEW v5**: per-module setting blocks (was the legacy file) |

## Other persisted files

| Path | Contents |
|---|---|
| `voidclient/preferences.json` | SoundPreferences — volume, enabled, 5 per-type mute flags (ECHO) |
| `voidclient/.onboarded` | marker file; presence = tour completed (FORK) |
| `voidclient/statistics.json` | session stats (diamonds, blocks mined, uptime) |
| `voidclient/macros.json` | MacroSystem recordings |
| `voidclient/themes/*.json` | saved VoidTheme files |
| `voidfall/llm.json` | **the one shared contract** — both processes read/write; see docs/validation-spec.md |
| `voidfall/waypoints.json` | WaypointManager points |
| `voidfall/crash-recovery.json` | last-unclean-exit snapshot |

## Corruption behavior

- Unparseable `config.json` → the file is renamed to
  `config.json.corrupted.<epoch>`, defaults load, the game continues.
- Unreadable `preferences.json` → silent defaults.
- Import (`/voidfall config import`) snapshots the previous config to
  `config.json.pre-import.<epoch>` before overwriting; restores are
  all-or-nothing (zip-slip validated up front).

## Backup / restore

- `/voidfall config export` — zips everything under `voidclient/` +
  `voidfall/` into `voidfall-backup-<epoch>.zip` in the game dir.
- `/voidfall config import <file>` — restores (BEACON-confirmed,
  irreversible).
