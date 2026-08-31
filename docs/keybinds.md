# Voidfall Keybinds

OBSIDIAN_HAND Wave 6 (ATLAS) — the complete keybind reference.
Regenerate after adding keybinds: the source of truth is
`VoidClientMod.registerKeybinds()` (fixed binds) and
`HotkeyManager` (per-module binds).

## Fixed client keybinds

All registered in `VoidClientMod.registerKeybinds()` and rebindable via
Minecraft's Options → Controls → Voidfall category.

| Key | Action | Field |
|---|---|---|
| `J` | Quick start / stop first module | `quickStartKey` |
| `K` | Emergency stop all modules | `emergencyStopKey` |
| `P` | Pause / resume all modules | `pauseKey` |
| `H` | Toggle HUD visibility | `toggleHudKey` |
| `O` | Toggle command palette | `paletteKey` |
| `B` | Toggle in-game browser | `toggleBrowserKey` |
| `X` | Close in-game browser | `closeBrowserKey` |
| `G` | Cycle browser quality (360p/480p/720p) | `qualityModeKey` |
| `;` | Open AI chat overlay | `aiChatKey` |
| `F1` | Open searchable help overlay | `keybindHelpKey` |

The main UI opens via the `/voidfall` command or the Voidfall button on
the ESC pause menu (injected by `GameMenuScreenMixin`).

## Per-module hotkeys

Any module can be bound to a key via `HotkeyManager`; the binding
toggles the module and fires a toast with the key name. These live in
`config.json` under `moduleHotkeys` (module name → GLFW keycode) and
persist across sessions.

To bind one programmatically:

```
/voidfall <see command docs — rebinding is currently done through the
config file or Minecraft's Controls screen>
```

## In-game screens

| Entry point | Screen |
|---|---|
| `/voidfall` (or pause-menu button) | VoidUI (main menu) |
| `O` | PaletteScreen (fuzzy command palette) |
| `F1` | HelpOverlay (searchable: keybinds + commands + modules) |
| `/voidfall hud` | HudEditScreen (drag panels, 8px snap, arrows 1px / Ctrl+8px) |
| `/voidfall tour` | OnboardingScreen (4-step first-time tour) |
