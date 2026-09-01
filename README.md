# Voidfall Client

A Fabric mod for Minecraft 1.21.1: 28 modules, a local-LLM AI co-pilot with 20 actions, blueprint building with replay, an in-game browser, and a finishing coat of accessibility + polish.

---

## What it does

- **HUD overlay** — top-left active modules, top-right stats (HP/hunger/XP/armor), bottom-left session strip (time/diamonds/blocks). Low-HP void gradient, damage flash, soft hotbar ring on slot change. fontScale slider, colorblind-safe palette, persistent broken-state strip.
- **Module system** — 28 modules across 8 categories (combat, mining, movement, travel, utility, storage, safety, visual). Toggle via keybinds or the in-game UI. Per-module settings, power levels, destructive-set BEACON confirmations on servers.
- **AI co-pilot (26 actions)** — off by default; runs a local Ollama model. The full orchestrator vocabulary: PLAN chains, PREDICT (in-memory what-if), **HANDS** (10 generic player verbs the AI composes like button-presses — module effects structurally off-limits, test-pinned), **ORNAMENT** (the build detailer: inspect + RIM/TRIM/FLOOR/LIGHT/SYMMETRY proposals behind a TELL/SUGGEST/AUTO slider), **CIRCUIT** (redstone knowledge + a verifier + a template designer, tiered by model quality), plus **Mentor mode** (teaches, never acts). **Knowledge packs** teach it other mods — auto-drafted from their registries, shareable as `VK-` codes.
- **Blueprint building + replay** — 35+ schematics, speed modes, undo stack with autosave, and the TIME MACHINE replay scrubber (watch any build rise tick-by-tick).
- **Share codes (ARCHITECT)** — `/voidfall schematic export` prints a `VF-…` code that IS the entire build; import registers it locally. No cloud, no files.
- **The BLACK MILK features** — bestiary (encounter encyclopedia), compass (first-spawn goal assistant), dream catcher (AI morning summaries), wayfarer (stamina-aware ETA), cartographer (biome map + PNG export), hermit (virtual instance testing), whisper net (LAN multicast chat, ttl=1).
- **Browser overlay** — CEF-backed panel (`B` open, `X` close, `G` quality). Powered by [MCEF](https://modrinth.com/mod/mcef-keksuccino).
- **Safety rails** — BEACON confirmations on destructive actions, local-only opt-in telemetry (OFF default, zero PII, zero network, `show`/`clear` transparency), a crash-recovery screen, and the mixin/dead-alias/doc-drift guard test suite (404 tests) that keeps every one of these claims honest.

## The launcher

Go binary with the curated model list (5 tiers), one-click Ollama install, GPU backend selection + restart, AI doctor, log copy buttons, 3-OS CI with a 25 MB release-size budget.

## Build

```bash
# JDK 21 required (the Gradle daemon must run on 21)
./gradlew clean build
```

Output: `build/libs/voidfall-client-<version>.jar`. Launcher: `scripts/build-launcher.sh` (enforces the size budget). Lint gate: `scripts/lint.sh` (+ `scripts/install-hooks.sh` for pre-commit).

## Docs

`docs/commands.md` (drift-guarded, generated from the live dispatcher) · `docs/modules.md` · `docs/keybinds.md` · `docs/config-layout.md` · `docs/validation-spec.md` · `docs/knowledge-packs.md` · `launcher/STYLE.md` · `src/main/java/com/voidclient/ui/render/typography-spec.md`

## Release history

- **4.6.0 ARTISAN** — the AI that practices a craft: player verbs (modules locked off), knowledge packs, the build detailer, tiered redstone
- **4.5.0 SILK LACQUER** — the finishing coat: wired what shipped unwired, cut what was dead, sealed the seams with guards
- **4.4.0 BLACK MILK** — 11 net-new capabilities (nobody else does these)
- **4.3.0 GLASS MARROW** — invisible polish: latency, data hygiene, error recovery, telemetry, a11y, CI
- **4.2.0 OBSIDIAN HAND** — visible polish: keycaps, sounds, onboarding, confirmations, colors
- **4.1.0 AI Expansion** — 17 actions, PLAN chains, the curated launcher list
- **4.0.x** — the foundation

---

## Requirements

- **Java 21** (JDK, not just JRE)
- **Fabric Loader 0.16+** for Minecraft 1.21.1
- **Fabric API** (included in the launcher's `libs/`)
- Windows / Linux / macOS

---

## Build

```bash
# Clone
git clone https://github.com/<your-org>/voidfall-client.git
cd voidfall-client

# Build (JDK 21 must be on PATH or JAVA_HOME)
./gradlew clean build
```

The output jar is at `build/libs/voidfall-client-<version>.jar`.

> **Note:** The first build downloads Fabric loom, mappings, and Fabric API. Subsequent builds are fast.

---

## Install (manual)

1. Install [Fabric Loader 0.16+](https://fabricmc.net/use/) for Minecraft 1.21.1.
2. Drop `fabric-api-0.105.0+1.21.1.jar` (from `launcher/libs/`) into your instance's `mods/` folder.
3. Drop the built `voidfall-client-<version>.jar` into `mods/`.
4. **Optional: install [MCEF (Keksuccino's fork)](https://modrinth.com/mod/mcef-keksuccino) `2.2.0` for 1.21.1** — required only for the in-game browser overlay (press `B`). On first browser open, MCEF downloads the Chromium runtime (~150 MB) into `<instance>/rinku-libraries/`. This download happens once.
5. Launch the Fabric profile.

---

## Install (launcher — recommended)

The repo includes a Go launcher (`launcher/`) that:
- Downloads/installs Fabric Loader + Fabric API automatically
- Installs the mod jar into the instance
- **Optional: downloads MCEF 2.2.0 (browser prerequisite) into the instance `mods/` folder** so the browser overlay works out of the box
- Provisions **Ollama** on first run (Windows via `winget`, macOS/Linux via official installer)
- Pulls the default AI model (`qwen2.5:1.5b`)
- Manages single-instance locking and SHA-256 jar verification

```bash
cd launcher
go build -o VoidfallLauncher.exe .
./VoidfallLauncher.exe
```

The launcher UI lets you pick the instance directory, toggle the mod on/off, and test the Ollama connection.

---

## Default hotkeys

| Key | Action |
|-----|--------|
| `Right Shift` | Open/close main UI (VoidUI) |
| `J` | Quick start/stop all modules |
| `K` | Emergency stop (same as STOP ALL button) |
| `P` | Pause/resume all modules |
| `H` | Toggle HUD visibility |
| `B` | Open/raise browser overlay |
| `X` | Close browser overlay |
| `Esc` | Close browser overlay (when focused) |
| `G` | Cycle browser quality (360p → 480p → 720p → 360p) |

All module keybinds can be rebound in Minecraft's Controls screen (search "Voidfall").

---

## Limitations

- **YouTube premium content does not play.** YouTube Music, YouTube Originals, rented movies, and pay-per-view require Widevine L1 hardware DRM. This is a hard limitation of embedded CEF — same as OBS, Discord screen share, and every other embedded browser. Free YouTube works at the resolution you choose.
- **Browser overlay requires MCEF.** Must install [MCEF 2.2.0 for 1.21.1](https://modrinth.com/mod/mcef-keksuccino) (Fabric) separately. On first browser open, MCEF downloads the Chromium 151 runtime (~150 MB) into `<instance>/rinku-libraries/`. Subsequent opens are instant. Without MCEF installed, pressing `B` shows a warning toast and nothing happens.
- **AI assistant requires Ollama.** The feature is off by default. You must install Ollama (the launcher does this) and pull a model. On servers, AI actions are capped at power level 1 (assist only) to respect anti-detection.
- **No god-class refactors.** ESPRenderer (955 lines), WorldUnderstanding (52 KB), AIDecisionEngine (42 KB) are working and untouched.
- **No visual identity redesign.** Deep Void cyan-on-black is the final theme.

---

## Project structure (high level)

```
src/main/java/com/voidclient/
├── VoidClientMod.java           # Entry point, config, module manager access
├── config/VoidConfig.java       # JSON config (v4), migrations, VisualConfig
├── module/                      # All modules by category (combat/, movement/, etc.)
├── ui/                          # HUD, settings, module list, palettes, sounds
│   ├── HudOverlay.java          # Three-panel HUD + stop button
│   ├── SettingsUI.java          # 5-tab settings with sliders/toggles
│   └── sound/SoundManager.java  # Soft UI sounds
├── mixin/                       # Fabric mixins (HUD render, client click hook)
├── notification/                # Toast stack (top-center)
├── safety/                      # SafetySystem, ConnectionWatch
├── stats/                       # Session statistics
├── core/                        # AutomationEngine, PathFinder, HumanLikeMovement
├── ai/                          # AI orchestrator, LLM bridge, swarm (Phase 4)
└── visual/render/               # VoidRender, VoidMotion, VoidBackdrop, VoidWidgets
```

---

## License

Proprietary — not for redistribution without permission. The mod is for personal/educational use only.

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md). Current: **v4.1 [Unreleased]** (dashboard module counts, profile save/load feedback, launcher single-instance lock, SHA-256 jar verification). v4.0.0 added: HUD redesign, soft primitives, browser overlay, bug fixes, repo cleanup, CI, this README.