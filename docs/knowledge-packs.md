# Voidfall Knowledge Packs

ARTISAN Feature 2 (LIBRARY) — installable knowledge databases that teach
the AI about other Minecraft mods.

## The idea

The AI's system prompt knows vanilla. Knowledge packs are local JSON
files that add another mod's items, blocks, and mechanics to its
vocabulary — so "how do I automate the brass tunnel?" becomes a question
it can actually answer.

## Where packs live

`voidclient/knowledge/<id>.json` (in your config folder). The builtin
redstone pack ships with the mod and is copied there on first launch —
edit it like any other pack; your copy is never overwritten.

## Pack format

```json
{
  "id": "create",
  "name": "Create",
  "version": "1.0",
  "enabled": true,
  "entries": {
    "create:brass_tunnel": {
      "facts": "Moves items between belts; filters per-side",
      "usage": "Right-click with a wrench to configure"
    }
  }
}
```

- `id`: `[a-z0-9_]`, ≤ 32 chars (it becomes the filename)
- `entries`: item/block id → one-line facts + a short usage hint
- `enabled: false` = a draft (loads, stays out of the prompt)

## Commands

| Command | Effect |
|---|---|
| `/voidfall knowledge list` | All packs + enabled/draft state |
| `/voidfall knowledge info <id>` | Read a pack's entries |
| `/voidfall knowledge enable/disable <id>` | Toggle its prompt section |
| `/voidfall knowledge reload` | Re-scan the folder |
| `/voidfall knowledge generate <mod>` | **Auto-draft** from a loaded mod's registries (disabled until you review it) |
| `/voidfall knowledge export <id>` | Print a `VK-…` share code |
| `/voidfall knowledge import <code>` | Register a shared pack (lands as a draft) |

## Auto-generation

`/voidfall knowledge generate create` walks every registered item and
block in the `create` namespace and writes a draft pack with
`[auto-generated — needs review]` stubs. Fill in the facts that matter,
delete the ones that don't, then enable it.

## Sharing

`VK-` codes are the ARCHITECT codec applied to pack JSON (base36 +
DEFLATE + 3-char grouping). A typical 20-entry pack compresses to
~100-200 chars — one chat message. `VK-` (knowledge) can't be confused
with `VF-` (schematics).

## Security rules (test-enforced)

1. **Packs can't smuggle actions.** Every pack byte passes the Mentor
   sanitizer before joining a prompt: JSON action objects, json code
   fences, control characters, and § codes are stripped. A hostile pack
   is inert text by construction.
2. **The prompt has a budget.** 1500 chars per pack, 4 packs max in the
   prompt — beyond that a pointer note takes over. Prompts never
   silently bloat.
3. **Drafts stay out.** Auto-generated and imported packs load disabled;
   you review before anything reaches the AI.
