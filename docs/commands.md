# Voidfall Commands

SILK_LACQUER Wave 6 (CANON) — regenerated from the live Brigadier
dispatcher registrations (`command/VoidCommand.java`). A drift-guard
test (`DocDriftGuardTest`) fails the build when this doc's command set
diverges from the registrations, so it can never silently rot.

<!-- DOCS:MANIFEST-START (machine-checked by DocDriftGuardTest — keep in sync
     with VoidCommand's registered literals when regenerating) -->
`add` `ai` `apex` `ask` `autobridge` `autonomy` `bestiary` `blink` `blueprint`
`browser` `cancel` `capability` `chain` `clear` `combattest` `close` `coffee` `compass` `config`
`copy` `credits` `delete` `detail` `disable` `doctor` `dream` `enable` `enter` `export` `help`
`hermit` `hotkey` `hud` `hug` `import` `killaura` `knowledge` `konami`
`last` `list` `map` `mentor` `models` `moduletest` `modules` `navigate`
`net` `next` `off` `on` `open` `pause` `power` `preset` `quality` `recovery`
`remove` `replay` `restore` `resume` `schematic` `search` `selftest`
`send` `show` `start` `status` `stop` `swarm` `telemetry` `toggle` `tour`
`trigger` `unbind` `use` `wand` `wayfarer` `waypoint`
<!-- DOCS:MANIFEST-END -->

Flags: **[confirm]** opens the BEACON confirmation modal on multiplayer
servers; **[SP]** = singleplayer/LAN only (refuses on public servers).

## Core

| Command | Effect |
|---|---|
| `/voidfall` | Open the main UI |
| `/voidfall help` | Print the command list (live-introspected) |
| `/voidfall help search <query>` | Open HelpOverlay pre-filtered |
| `/voidfall tour` | Replay the 4-step onboarding tour |
| `/voidfall hud` | Open the draggable HUD editor |
| `/voidfall doctor` | AI doctor + System Doctor sweep |
| `/voidfall selftest` | Automated smoke test |
| `/voidfall moduletest [ticks]` | Smoke-test every module, write JSON report |
| `/voidfall quality` | Run quality gates |
| `/voidfall recovery restore\|clear` | Restore/discard the last-unclean-exit snapshot |

## Modules

| Command | Effect |
|---|---|
| `/voidfall start <module>` (alias `enable`) | Enable a module — **[confirm]** for the destructive set |
| `/voidfall stop <module>` (alias `disable`) | Disable a module |
| `/voidfall toggle <module>` | Toggle a module |
| `/voidfall power <module> <0-5>` | Set a module's power level (all = every module) |
| `/voidfall apex` | The full APEX combat stack at power 5 — **[confirm]** |
| `/voidfall combattest` | The APEX test rig — **singleplayer + creative + op ONLY** |
| `/voidfall power` | Dump every module's power bar |
| `/voidfall stop` | Stop ALL modules — **[confirm]** |
| `/voidfall pause` / `resume` | Pause / resume all modules |
| `/voidfall list\|modules [query]` | List modules, optionally filtered |
| `/voidfall status` | Module status summary |
| `/voidfall preset <name>` | Apply a module preset — **[confirm]** |
| `/voidfall killaura` \| `blink` \| `autobridge` | Quick-toggle aliases (live modules only) |
| `/voidfall hotkey <module> <key>` / `unbind <module>` | Bind/unbind module hotkeys |

## Triggers

| Command | Effect |
|---|---|
| `/voidfall trigger add <name> <condition> <action> <cooldownMs>` | Register an auto-trigger — **[confirm, irreversible]** |
| `/voidfall trigger remove <name>` | Remove a trigger |
| `/voidfall trigger list` | List triggers |

## AI

| Command | Effect |
|---|---|
| `/voidfall ai on` / `off` | Enable/disable the orchestrator |
| `/voidfall ai cancel` | Cancel the running action/plan |
| `/voidfall ai status` | Orchestrator state |
| `/voidfall ai ask <message>` | One-shot AI query |
| `/voidfall ai models` | List installed Ollama models |
| `/voidfall ai use <model>` | Switch the active model |
| `/voidfall ai doctor` | AI diagnostics |
| `/voidfall ai autonomy [none\|manual\|full]` | Generic player-verb gate (ARTISAN HANDS); cheat modules stay hard-locked OFF for the AI |
| `/voidfall ai capability` | The model-quality tier table — which redstone capabilities the current model unlocks (ARTISAN CIRCUIT) |
| `/voidfall ai detail [tell\|suggest\|auto]` | The AI build-detailer slider (ARTISAN ORNAMENT): narrate / confirm / place lanterns |
| `/voidfall mentor` | Teaching mode (describes, never acts) |

## Browser

| Command | Effect |
|---|---|
| `/voidfall browser open` / `close` | Toggle the MCEF browser |
| `/voidfall browser navigate <url>` | Navigate |
| `/voidfall browser quality` | Cycle 360p/480p/720p |

## Blueprint & schematics

| Command | Effect |
|---|---|
| `/voidfall blueprint status` / `cancel` | Placer stats / cancel |
| `/voidfall blueprint <name>` | Start a build |
| `/voidfall schematic export <name>` | Print a VF-… share code |
| `/voidfall schematic import <code>` | Register a shared schematic |
| `/voidfall replay [last\|list]` | Build replay scrubber |
| `/voidfall wand` | Spawn the selection wand (a named wooden hoe) — **[confirm]** |
| `/voidfall wand status` / `clear` | Show / clear the current corner selection |
| `/voidfall wand copy <name>` | Copy the selected region into a buildable schematic |

## Swarm (P3.5 — named background goals)

| Command | Effect |
|---|---|
| `/voidfall swarm add <name> <goal>` | Add a named background goal (enables swarm on first add) |
| `/voidfall swarm list` | List goals with step progress |
| `/voidfall swarm remove <name>` | Remove a goal |

## BLACK MILK features

| Command | Effect |
|---|---|
| `/voidfall bestiary [open\|<mob>\|clear]` | Encounter encyclopedia |
| `/voidfall compass [on\|off\|next]` | First-spawn goal assistant — **[SP]** |
| `/voidfall dream [last\|off\|on]` | AI morning summaries |
| `/voidfall wayfarer <x> <y> <z>` / `off` | Stamina-aware ETA card |
| `/voidfall map show\|export` | Cartographer screen / PNG export |
| `/voidfall hermit [enter\|exit\|status]` | Virtual instance testing — **[SP]** |
| `/voidfall net [on\|off\|send <peer> <msg>]` | LAN multicast chat (broadcast) |

## Config & telemetry

| Command | Effect |
|---|---|
| `/voidfall config export` / `import <file>` | Full-state backup/restore — import **[confirm, irreversible]** |
| `/voidfall telemetry on\|off\|status\|show\|clear` | Local-only opt-in telemetry |
| `/voidfall knowledge list\|info\|enable\|disable\|reload` | Installable knowledge packs for other mods |
| `/voidfall knowledge generate <mod>` | Auto-draft a pack from a loaded mod's registries (disabled until reviewed) |
| `/voidfall knowledge export <id>` / `import <VK- code>` | Share packs via `VK-` codes |

## Easter eggs — **[SP]**

`/voidfall hug` · `/voidfall coffee` · `/voidfall konami` · `/voidfall credits`

## Misc

| Command | Effect |
|---|---|
| `/voidfall waypoint <name>` | Drop a waypoint |
