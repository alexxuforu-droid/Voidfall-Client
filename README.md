# Voidfall Client

A Minecraft 1.21.1 Fabric mod with 30 modules, a local-LLM assistant, blueprint building, and a matching launcher and resource pack.

The mod, the launcher, and the resource pack are in this repository. Downloaded game files (Minecraft libraries, assets, and the Paper server used by the test harness) are not — the launcher and the QA scripts fetch those at runtime.

---

## Requirements

- Java 21 (a JDK, not just a JRE)
- Minecraft 1.21.1 with Fabric Loader 0.16.5
- Fabric API 0.105.0+1.21.1
- Windows, Linux, or macOS

The Gradle daemon has to run on Java 21. Gradle 8.14.3 cannot compile the build script under Java 25.

---

## Build

### The mod

```bash
./gradlew clean build
```

The jar lands in `build/libs/voidfall-client-6.0.0.jar`. `scripts/lint.sh` is the lint gate and `scripts/install-hooks.sh` installs the pre-commit hook.

### The launcher

```bash
cd launcher
go build -o VoidfallLauncher.exe .
```

The launcher uses only the Go standard library. `scripts/build-launcher.sh` builds it and enforces the release size budget.

---

## Install

### By hand

1. Install [Fabric Loader 0.16.5](https://fabricmc.net/use/) for Minecraft 1.21.1.
2. Put `fabric-api-0.105.0+1.21.1.jar` and `voidfall-client-6.0.0.jar` in the instance's `mods/` folder.
3. Launch the Fabric profile.

The browser overlay also needs [MCEF 2.2.0](https://modrinth.com/mod/mcef-keksuccino) in `mods/`. It is only used for the in-game browser.

### With the launcher

The launcher downloads Fabric Loader and Fabric API, installs the mod jar into the instance, can install MCEF, provisions [Ollama](https://ollama.com) (through `winget` on Windows, the official installer elsewhere), pulls a default model (`qwen2.5:1.5b`), and keeps a single-instance lock. The mod jar is SHA-256 checked before it is installed.

---

## What the mod does

### HUD

Top-left list of active modules, top-right stats (health, hunger, XP, armor), bottom-left session strip (time, diamonds, blocks). Low-health and damage states are shown on the overlay. There is a font scale setting, a colorblind-safe palette, and a broken-state strip that stays on screen when something fails.

### Modules

30 modules in 8 categories. Each one toggles from a keybind or the in-game UI, has its own settings, and has a power level that scales what it does.

| Category | Modules |
|----------|---------|
| Combat | Auto Block, Auto Crystal, Blink, Critical Hits, HitBox, Kill Aura, No Knockback, Reach, Velocity |
| Mining | Auto Miner, Instant Mine, Nuker, Packet Mine, Vein Miner |
| Movement | Fly, No Slow, Phase, Scaffold, Timer |
| Safety | Auto Eat, Auto Heal, Auto Totem, No Fall |
| Storage | Inventory Sort |
| Travel | Elytra, Goto |
| Utility | Auto Bridge, Auto Tool |
| Visual | Freecam, Fullbright v2 |

Destructive modules ask for a confirmation before they run, so they do not fire by surprise on a server.

### AI assistant

Off by default. It runs a local Ollama model and speaks one action vocabulary shared by both AI paths, with one validator in front of it and a tier table exported to the launcher.

- **Plan chains** — a request becomes a sequence of steps.
- **Predict** — asks the predictor stack what happens next.
- **Hands** — 12 plain player verbs (walk, jump, sneak, sprint, and so on). Module effects are not reachable this way.
- **Detail** — turns a rough build into a finished one.
- **Circuit** — redstone reading, verification, and template design.
- **Mentor mode** — explains what to do instead of doing it.

The assistant remembers the last six turns and streams replies in the chat overlay. Knowledge packs teach it about other mods and are shared as `VK-` codes.

### Building

- **Blueprints** — 27 schematics with speed settings, an undo stack, and autosave. The replay scrubber opens with `/voidfall blueprint open`.
- **Selection wand** — a named wooden hoe. Left-click sets corner A, right-click sets corner B, and `/voidfall wand copy <name>` exports the region as a schematic.
- **Swarm** — named background goals such as `/voidfall swarm add miner-1 64 iron`, run through the same action executor as everything else.
- **Share codes** — `/voidfall schematic export` prints a `VF-` code that contains the whole build. Importing it registers the build locally. Nothing is uploaded.

### Browser overlay

A panel inside the game that opens with `B` and closes with `X`. It needs MCEF.

### Safety rails

Confirmation prompts for destructive actions, local-only telemetry that is off by default and sends nothing, a crash-recovery screen, and a test suite that checks module names, mixin registration, documentation drift, the prompt contract, and the command tree.

---

## Default hotkeys

| Key | Action |
|-----|--------|
| `J` | Start or stop all modules |
| `K` | Emergency stop |
| `P` | Pause or resume all modules |
| `H` | Toggle the HUD |
| `O` | Toggle the command palette |
| `B` | Open the browser overlay |
| `X` | Close the browser overlay |
| `G` | Cycle browser quality (360p / 480p / 720p) |
| `;` | Open the AI chat overlay |
| `F1` | Open the help overlay |

The main UI opens with `/voidfall` or from the Voidfall button in the pause menu. Escape closes the browser overlay while it has focus. Every keybind can be rebound in Minecraft's controls screen under "Voidfall".

---

## Testing

```bash
./gradlew test          # JUnit suite
scripts/lint.sh         # lint gate
```

The in-game harness boots the mod in a real Minecraft instance and writes a verdict to `qa-report.json`:

```bash
scripts/e2e-qa-boot.ps1
```

It needs a local Paper server. `qa/start_paper_qa.ps1` downloads the pinned Paper build (the URL and SHA-256 are in `qa/paper/builds.json`) and starts it. Accept the Paper EULA first by creating `qa/paper/1.21.1/eula.txt` with `eula=true` in it.

`qa/vision_check.py` checks screenshots for contrast and motion against the UI spec.

---

## Docs

- `docs/commands.md` — generated from the live command dispatcher
- `docs/modules.md` — the module list
- `docs/keybinds.md` — the keybind list
- `docs/config-layout.md` — where config files live
- `docs/validation-spec.md` — what the QA gates check
- `docs/knowledge-packs.md` — the knowledge pack format
- `launcher/README.md` — launcher layout and behaviour
- `launcher/STYLE.md` — launcher UI rules
- `src/main/java/com/voidclient/ui/render/typography-spec.md` — fonts and text metrics

`CHANGELOG.md` has the full release history.

---

## Repository layout

```
src/main/java/com/voidclient/    mod source
src/test/java/                   JUnit suite
src/main/resources/              resource pack assets
voidfall-theme-pack/             resource pack
launcher/                        Go launcher
qa/                              test harness and Paper fixture
scripts/                         build, lint, and e2e scripts
docs/                            documentation
```

---

## License

Proprietary. The mod is for personal and educational use, and is not for redistribution without permission.
