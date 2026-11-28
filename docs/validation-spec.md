# Shared Validation & Path Spec

GLASS_MARROW Vein 7 (WELD) — the rules both sides of the process boundary
agree on. The launcher (Go) and the mod (Java) validate the same strings;
when one side tightens a rule, this file changes in the same commit.

---

## Model names (`validModelName` — launcher/ai.go)

Applies to every Ollama model tag crossing the API or the CLI bridge:

- **Length**: 1–100 chars.
- **Alphabet**: ASCII letters, digits, and `.` `:` `_` `-` `/` only.
- **No whitespace**, no quotes, no shell metacharacters, no UTF-8.
- Canonical form examples: `qwen2.5:1.5b`, `llama3.1:8b`, `mistral-nemo`.

Rationale: the tag is passed to `ollama pull` and interpolated into
config JSON — the whitelist (not a blacklist) keeps both safe.

## Player-supplied identifiers

Module names, waypoint names, trigger names, macro names:

- Rendered in chat with `§`-codes stripped client-side.
- Compared case-insensitively; **normalized** via
  `ModuleManager.normalizeModuleName` (lowercase, drop non-`[a-z0-9]`).
- No length cap is enforced today; the launcher's 100-char model-name
  cap is the de-facto precedent for any future cap.

## Filesystem layout (config dir)

Everything the mod persists lives under `voidclient/`; everything the
launcher persists under `voidfall/`. One file, one purpose:

| Path | Owner | Format |
|---|---|---|
| `voidclient/config.json` | mod | VoidConfig schema |
| `voidclient/config.json` (moduleSettings sub-object) | mod | per-module settings — P7: the legacy `module_settings.json` row was stale; settings merged into config.json at v5 (GLASS_MARROW Vein 4 TIDE) |
| `voidclient/preferences.json` | mod | SoundPreferences (ECHO) |
| `voidclient/.onboarded` | mod | marker file (FORK) |
| `voidclient/statistics.json` | mod | session stats |
| `voidclient/macros.json` | mod | MacroSystem |
| `voidclient/themes/` | mod | VoidTheme JSON per theme |
| `voidfall/llm.json` | **shared contract** | LLMConfig — the ONE file both processes read/write; schema changes need a version bump + migration note here |
| `voidfall/waypoints.json` | mod | WaypointManager |
| `voidfall/crash-recovery.json` | mod | IntegrationManager |

Rules:

1. **`llm.json` is the only shared file.** Schema: `enabled`, `model`,
   `endpoint`, `noGpu` (legacy), `gpuMode`, `gpuLayers`. The launcher is
   the canonical writer of GPU fields (see LAST_LAST_LAST_PLAN risk note);
   the mod reads them at launch.
2. **Never write outside the config dir.** No relative paths that climb
   (`../`), no absolute paths from user input.
3. **Marker files start with `.`** and contain no JSON — presence is the
   value.
4. **Corruption recovery**: unreadable JSON falls back to defaults and
   logs; the launcher additionally backs up the previous file before
   overwrite (atomic staging per PLANS.md).

## Command-name validation (CommandIntrospector)

Command help output is generated from the live Brigadier dispatcher
(`core/CommandIntrospector`), never hand-maintained. Docs
(`docs/commands.md`) should be regenerated from
`CommandIntrospector.renderMarkdown(dispatcher)` when the tree changes —
the Wave 6 hand-written tables are the last hand-maintained copy.
