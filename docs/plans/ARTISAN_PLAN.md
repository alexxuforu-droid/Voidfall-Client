# Voidfall — "ARTISAN" Plan: The AI That Practices a Craft

Session: 2026-09-01 (Mon)
Branch: master @ (post-SILK-LACQUER)
Status: **planning only — awaiting GO**

> Codename: **ARTISAN** — the AI stops being a *command runner* and
> becomes a *craftsman*: it can inspect what you built, add the details
> you didn't, reason about redstone, learn any mod from an installable
> knowledge pack, and act with the full dexterity of a player — while
> being structurally incapable of ever touching a cheat module.

---

## The four user asks (verbatim intent)

1. **"AI could instruct you with building… inspect the environment and
   then tell you — or on its own adds details"** → Feature 3 ORNAMENT
2. **"it could also be good at redstone"** → Feature 4 CIRCUIT
3. **"installable knowledge databases of other Minecraft mods"** →
   Feature 2 LIBRARY
4. **"more actions for the AI like general actions like attack, place
   and other ones so the AI could do anything that the player could
   do"** → Feature 1 HANDS (the foundation the other three stand on)

## The five locked decisions (user-answered)

| # | Question | Decision |
|---|---|---|
| 1 | Detail autonomy | **3-level slider**: TELL → SUGGEST+CONFIRM → AUTO |
| 2 | Redstone depth | **Gated by model quality** — weak models unlock knowledge-only; better models unlock +verifier, +designer. The gate reads the launcher's curated model tier. |
| 3 | Full-auto on servers | **User's discretion + one-time warning toast.** And the hard rule: **when full-auto is on, the AI can NEVER use ANY cheat module — enforced structurally in the executor, not in a prompt.** |
| 4 | Knowledge pack sourcing | **Both**: hand-written packs + an **auto-generator** that walks another mod's registries and dumps a starter pack. |
| 5 | Order | **HANDS → LIBRARY → ORNAMENT → CIRCUIT** (agreed) |

---

## Feature 1 — "HANDS" — the generic action vocabulary (~4 h)

> »The AI could do anything that the player could do.«

### Design

Today's 18 actions are *high-level* (BUILD_STRUCTURE places a whole
schematic). HANDS adds the **low-level player verbs** the LLM composes
itself, exactly like a player pressing buttons:

| New action | Player equivalent | Executor call |
|---|---|---|
| `ATTACK` | left-click swing at a target | raycast → `PlayerController.attack` (new) |
| `USE_ITEM` | right-click with held item | `interactionManager.interactItem` |
| `INTERACT` | right-click a block/entity (door, lever, chest, villager, boat) | `interactBlock` / `interactEntity` |
| `PLACE` | place held block at coords | existing `PlayerController.placeBlock` |
| `DROP` | Q / ctrl-Q (single or stack) | `player.dropItem` |
| `SELECT_SLOT` | 1-9 hotbar | `inventory.selectedSlot =` |
| `LOOK` | turn camera toward coords | `player.setYaw/setPitch` (silent-rotate) |
| `JUMP` / `SNEAK` / `SPRINT` | movement keys | input-state pokes |
| `INSPECT_AREA` | *look around and describe* | new sampler (shared with ORNAMENT) |

Composition example — "open the door and drop a torch inside":
`LOOK` door → `INTERACT` door → `SELECT_SLOT` torch → `PLACE` inside →
`DROP` spare. No module anywhere. That is the point.

### The structural safety rule (decision 3)

`PlayerActionExecutor` is a **new, separate executor** that only
touches vanilla player-input paths. It has:

- **No import of `ModuleManager`. No import of any `*Module`. No
  `enable` path. Nothing.** The compile-time absence IS the guarantee —
  pinned by a test that reads the file and fails if any module symbol
  appears.
- If the LLM outputs `{"action":"ENABLE_MODULE",...}` or mentions a
  module name, the orchestrator responds with NO_OP + "modules are not
  part of the auto vocabulary" — the executor **cannot** comply even
  by accident.
- Existing server-safety keeps applying: fly/teleport/creative verbs
  don't exist in the vocabulary at all, so there is nothing to refuse.

### Server warning

First time generic actions run on a multiplayer server: one-time
dismissible toast — *"Full-auto player actions are at your discretion;
anti-cheat systems may flag unusual input patterns. Cheat modules stay
hard-locked OFF for the AI regardless."*

### Work items

- `ai/actions/PlayerActionExecutor.java` (new) — the verb → vanilla
  call mapping, all try/caught
- `AiAction` + `AiCommand` parse: 9 new verbs + arg fields
- `AiOrchestrator` dispatch: route verbs to the executor
- System prompt: the verb table + composition examples + the
  modules-are-off-limits rule
- `INSPECT_AREA` sampler: radius param → per-block-type census +
  cluster summary (pure logic, fully testable)
- `/voidfall ai autonomy <level>` — NONE / MANUAL / FULL (per-session)

### Tests (~8)

verb JSON parse ×9, dispatch routing, **the no-module-symbol structural
pin**, autonomy gating, server one-time-warning state, sampler census
logic (fixture block list), prompt documentation pins.

---

## Feature 2 — "LIBRARY" — installable knowledge databases (~4 h)

> »Installable knowledge databases of other Minecraft mods.«

### Pack format (`voidclient/knowledge/<pack_id>.json`)

```json
{
  "id": "create",
  "name": "Create",
  "version": "1.0",
  "entries": {
    "create:brass_tunnel": {
      "facts": ["Moves items between belts", "Filters per-side"],
      "usage": "Right-click with a wrench to configure"
    }
  }
}
```

- Loaded at boot + on `/voidfall knowledge reload`; additive into the
  system prompt under a **# Mod knowledge (create)** section.
- **Prompt budget cap**: each pack contributes ≤ 1500 chars after
  packing; packs beyond 4 active get a "…more in /voidfall knowledge
  info <pack>" pointer. The ORACLE lesson: prompts must not silently
  bloat.
- All pack content passes the **Mentor sanitizer** before entering the
  prompt (a hostile pack can't smuggle an action JSON in its facts).

### Auto-generator (decision 4)

`/voidfall knowledge generate <mod_id>`:
- Walks `Registries.ITEM` / `Registries.BLOCK`, keeps every id whose
  namespace == `<mod_id>`
- Dumps a starter pack: id, display name, max stack, `[auto-generated
  — needs review]` fact stubs
- Writes it to the knowledge dir as a **disabled** draft; the user
  hand-tunes facts then `/voidfall knowledge enable <pack>`

### Sharing

Reuse the ARCHITECT codec: packs export as `VK-<code>` (base36 +
deflate, the same `SchematicCode` engine with a `VK-` prefix and a
pack JSON payload). `/voidfall knowledge export|import`.

### Commands

`/voidfall knowledge list|info <pack>|enable|disable|reload|generate
<mod>|export <pack>|import <code>`

### Tests (~8)

pack parse/sanitize (action-JSON smuggle fails), budget cap math,
generator registry walk (mock namespace set), enable/disable routing,
share-code round-trip (reuse codec tests), prompt-section presence.

---

## Feature 3 — "ORNAMENT" — the build detailer (~5 h)

> »Inspect the environment and then tell you — or on its own add
> details.«

### The autonomy slider (decision 1)

Settings → AI tab + `/voidfall ai detail <level>`:

| Level | Name | Behavior |
|---|---|---|
| 0 | **TELL** | The AI inspects and *describes* what to add — mentor-style prose. Places nothing. |
| 1 | **SUGGEST** | Inspect → concrete block list → BEACON confirm modal ("Add 14 deepslate rim + 6 lanterns?") → places through BlueprintPlacer on YES. |
| 2 | **AUTO** | Inspect → places directly (BlueprintPlacer, full undo stack, toast with UNDO hint). Still never modules (decision 3, same executor rule). |

### New actions

- `INSPECT_AREA {radius}` → the HANDS sampler, but its output goes
  into the prompt as structured context: material census, symmetry
  deltas (west-wall vs east-wall), floor coverage, lighting count,
  "bare regions" (interior air pockets with no furniture).
- `DETAIL_BUILD {style?}` → reads the inspection, applies the
  **detail pattern engine** (pure logic, fully testable):
  - **Rim rule**: top edge of walls gets a contrast band
  - **Trim rule**: corners get the darkest material in the census
  - **Floor rule**: >60% single-material floors get 15% variation mix
  - **Light rule**: interior air ≥2 high with 0 light sources within
    4 blocks → lantern placement
  - **Symmetry rule**: mirrored-region diff → copy the richer side
  - Style modifiers consult the active **knowledge pack** for block
  choices (so ORNAMENT + LIBRARY compose)

### Placement safety

All placements route through `BlueprintPlacer` — which already has the
undo stack, the autosave, the build recorder (replays of detail passes
are free), and BEACON gating at level 1.

### Tests (~9)

sampler census + cluster logic (fixtures), each pattern rule (5 pure
tests), slider routing (0 places nothing / 1 confirms / 2 places),
AUTO-never-modules structural pin, undo integration pin, prompt docs.

---

## Feature 4 — "CIRCUIT" — redstone intelligence (~6 h)

> »It could also be good at redstone.«

### The model-quality gate (decision 2)

The launcher's curated list already tiers models. Map:

| Active model tier | Unlocked capability |
|---|---|
| Small (≤ 3 GB — qwen2.5:1.5b class) | **Knowledge only** |
| Mid (3–8 GB — qwen2.5:7b, llama3.1:8b) | + **Verifier** |
| Strong (> 8 GB — mistral-nemo class) | + **Designer** |

- Gate source: model name from config → the curated tier table +
  fallback heuristic via `/api/tags` size when the model isn't
  curated. `/voidfall ai capability` prints the unlock table for the
  player (no guessing).
- The user can always see the gate and *why*; a small model simply
  doesn't get actions it will hallucinate.

### Knowledge tier (all models) — the flagship hand-written pack

`voidclient/knowledge/builtin_redstone.json` — ships with the mod:
- Component mechanics: repeater delay/locking, comparator
  subtract/compare, observer pulse timing, torch burnout, piston
  quasi-connectivity, target block behavior
- Classic circuit library: T-flip-flop, rising/falling edge
  detectors, clock variants (hopper/repeater/torch), BUD designs,
  2x2 + 3x3 piston doors, hidden staircase, item sorters

### Verifier tier (mid+)

`INSPECT_CIRCUIT {radius}` — the redstone-aware read of INSPECT:
- Walks the region's redstone-family blocks, builds a **component
  graph** (nodes = components, edges = dust/connectivity)
- Pure-logic analyzer (testable): dead-end dust, repeaters facing
  away from their source, unpowered lines feeding inputs, comparator
  in wrong mode for the neighborhood, torch-on-powered-block
  burnout traps
- Output: a defect list in player language ("the repeater at 12,64,-8
  faces away from its dust line — rotate it")

### Designer tier (strong)

`BUILD_CIRCUIT {goal}` — template selection, not freeform generation:
- A shipped **circuit template library** (each = schematic with
  redstone + entry constraints: footprint, clear-space needs)
- Goal → template match ("3x3 piston door" → template `piston_door_3x3`)
- Fit check via **ORACLE/PREDICT** + the ground scan BlueprintPlacer
  already has → then normal BUILD placement (undo + replay included)
- Unknown goals: the AI falls back to describing the closest template +
  what to change — no hallucinated circuits

### Tests (~10)

gate table (small/mid/strong/uncurated + `/api/tags` fallback),
component-graph builder (fixture blocks), 5 analyzer rules, template
registry + goal match, knowledge pack presence + content pins,
`ai capability` output.

---

## Execution order (agreed) + estimated totals

1. **HANDS** ~4 h — the foundation; ORNAMENT reuses its sampler
2. **LIBRARY** ~4 h — packs + generator; ORNAMENT/CIRCUIT consume them
3. **ORNAMENT** ~5 h — slider + detail engine on top of 1+2
4. **CIRCUIT** ~6 h — the flagship pack + verifier + designer
5. **Release seal** ~1 h — CHANGELOG v4.6.0, capability table in
   README, docs/knowledge-packs.md

**Total: ~20 h.** Runs AFTER SILK_LACQUER completes (Wave 9 seal),
since ORNAMENT's confirm flow and the i18n/sound polish ride on it.

---

## Hard safety invariants (test-enforced, all features)

1. **The AI can never use cheat modules** — `PlayerActionExecutor`,
   the ORNAMENT placement path, and the CIRCUIT builder contain zero
   module symbols (structural pin, compile-time truth).
2. **Knowledge packs can't smuggle actions** — every pack byte passes
   the Mentor sanitizer before it reaches a prompt.
3. **Server full-auto is opt-in + warned** — one-time dismissible
   toast, `/voidfall ai autonomy` off by default on servers.
4. **Model gates are honest** — small models physically cannot emit
   designer actions; the orchestrator drops them with a clear reason.
5. **Everything places through BlueprintPlacer** — undo, autosave,
   replay, and BEACON confirmation are inherited, never bypassed.

## Out of scope

- Freeform redstone *synthesis* (designer = template + adapt only)
- Cloud pack hosting (packs travel as VK- codes / files, per the
  no-backend constraint)
- Multiplayer world-edit style region ops
- Any module vocabulary for the AI — permanent, not negotiable
