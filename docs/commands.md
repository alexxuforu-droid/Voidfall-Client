# Voidfall Commands

OBSIDIAN_HAND Wave 6 (ATLAS) — the full `/voidfall` command tree.
Source of truth: `command/VoidCommand.java`. Flags marked **[confirm]**
open the BEACON confirmation modal on multiplayer servers
(singleplayer runs them directly unless `safety.requireConfirmation`
is flipped).

## Core

| Command | Effect |
|---|---|
| `/voidfall` | Open the main UI |
| `/voidfall help` | Print the command list to chat |
| `/voidfall help search <query>` | Open HelpOverlay pre-filtered |
| `/voidfall tour` | Replay the 4-step onboarding tour |
| `/voidfall hud` | Open the draggable HUD editor |

## Modules

| Command | Effect |
|---|---|
| `/voidfall start <module>` | Enable a module (alias: `enable`) — **[confirm]** for the destructive set (KillAura, AutoCrystal, Nuker, PacketMine, Reach, Velocity, NoKnockback, Fly, Phase) |
| `/voidfall stop <module>` | Disable a module (alias: `disable`) |
| `/voidfall toggle <module>` | Toggle a module |
| `/voidfall stop` | Stop ALL modules — **[confirm]** |
| `/voidfall pause` / `resume` | Pause / resume all modules |
| `/voidfall list [query]` | List modules, optionally filtered |
| `/voidfall status` | Show module status summary |
| `/voidfall preset <name>` | Apply a module preset — **[confirm]** |

## Triggers

| Command | Effect |
|---|---|
| `/voidfall trigger add <name> <condition> <action> <cooldownMs>` | Register an auto-trigger — **[confirm, irreversible]** |
| `/voidfall trigger remove <name>` | Remove a trigger |
| `/voidfall trigger list` | List registered triggers |

## AI

| Command | Effect |
|---|---|
| `/voidfall ai on` / `off` | Enable / disable the AI orchestrator |
| `/voidfall ai cancel` | Cancel the running action / plan |
| `/voidfall ai status` | Show orchestrator state |
| `/voidfall ai ask <message>` | One-shot AI query |
| `/voidfall ai models` | List installed Ollama models |
| `/voidfall ai use <model>` | Switch the active model |
| `/voidfall ai doctor` | Full diagnostic (Ollama reachability, model, errors) |

## Browser

| Command | Effect |
|---|---|
| `/voidfall browser open` / `close` | Toggle the MCEF browser |
| `/voidfall browser navigate <url>` | Navigate to a URL |
| `/voidfall browser quality` | Cycle 360p/480p/720p |

## Blueprint

| Command | Effect |
|---|---|
| `/voidfall blueprint status` | Show placer stats |
| `/voidfall blueprint cancel` | Cancel the running build |

## Misc

| Command | Effect |
|---|---|
| `/voidfall wand` | Spawn the Voidfall Wand (blaze rod) — **[confirm]** |
| `/voidfall doctor` | General system health check |
| `/voidfall selftest` | Run the automated smoke test |
| `/voidfall recovery restore` / `clear` | Restore / discard last-unclean-exit snapshot |
| `/voidfall config import` / `export <file>` | Backup / restore full config |

## Chat-side (no prefix)

| Sequence | Effect |
|---|---|
| `;` key | Open the AI chat overlay |
| `/errors` (inside AI chat) | Show the last 20 error messages |
| `/clear` (inside AI chat) | Wipe the chat history |
