# Voidfall Client

A Fabric mod for Minecraft 1.21.1 adding a soft-themed HUD, module system, and an in-game browser + AI assistant.

---

## What it does

- **HUD overlay** — top-left active modules, top-right stats (HP/hunger/XP/armor), bottom-left session strip (time/diamonds/blocks). Low-HP void gradient, damage flash, soft hotbar ring on slot change.
- **Module system** — combat (KillAura, AutoCrystal, Velocity, Reach, AutoBlock, etc.), movement (Fly, Scaffold, NoSlow, Phase, Timer, Elytra), mining (AutoMiner, Nuker, VeinMiner, InstantMine, PacketMine), safety (AutoTotem, NoFall, SafetySystem), utility (AutoBridge, AutoTool, InventorySort, Goto), visual (Freecam, Fullbright). Toggle via keybinds or the in-game UI (`Right Shift` by default).
- **Settings UI** — searchable tabs: General (theme, GUI scale, notifications, HUD), Controls (keybinds reference), Safety, Automation, Visuals (reduced motion/glow/particles, high contrast, background intensity, starfield intensity).
- **Stop button** — click **STOP ALL** in the modules panel footer to instantly disable every module; warning toast confirms.
- **Browser overlay** — press `B` to open a CEF-backed browser panel (854×480 default). Powered by [MCEF (Keksuccino's fork)](https://modrinth.com/mod/mcef-keksuccino), which embeds Chromium 151 and handles the runtime download automatically on first use. Press `X` / `Esc` / click ✕ to close. `G` cycles quality: 360p (640×360) / 480p (854×480, default) / 720p (1280×720). Address bar shows the current URL; click `←` / `→` to navigate history. Resize grip in the bottom-right corner. Bookmarks: YouTube, Pollinations, GitHub, Startpage.
- **AI assistant** — off by default. Configure an Ollama endpoint (`http://localhost:11434`) and model (default `qwen2.5:1.5b`) in the launcher's AI settings. Type natural-language commands in chat ("build me a castle", "gather 64 wood", "attack nearest player"). The AI orchestrates existing modules (capped at level 1 on servers).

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