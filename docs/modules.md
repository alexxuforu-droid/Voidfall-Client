# Voidfall Modules

OBSIDIAN_HAND Wave 6 (ATLAS) — the complete module registry (28
modules across 8 categories). Source of truth:
`module/ModuleManager.registerModules()`; descriptions mirror each
module's constructor string.

## Combat (9)

| Module | Description |
|---|---|
| Kill Aura | Ultimate multi-target auto-attack with silent rotation, hitbox expansion, backtrack, force-crit, auto-block, target prediction |
| Auto Crystal | Ultimate crystal PvP — prediction, faceplace, anti-totem, anti-suicide, anti-friend, multi-place, silent rotation |
| Velocity | Reduce knockback via position packet manipulation |
| Reach | Extend interaction range within server limits (3.0 → 3.5) |
| Blink | Hold movement packets back so you appear frozen, then flush them at once to teleport ahead; buffers movement-only by default and auto-flushes when the buffer fills, on disable, or after damage |
| HitBox | Expand entity hitboxes — hit through walls, behind you, huge range |
| Critical Hits | Force 150% damage critical hits every attack via ground spoof + fall distance |
| No Knockback | Total knockback immunity — cancel all velocity changes from damage, explosions, projectiles |
| Auto Block | Automatically block with shield when attacked |

## Mining (5)

| Module | Description |
|---|---|
| Auto Miner | Automatically mine ores and valuable blocks |
| Instant Mine | Break any block instantly (1 tick) via mixin + packet spoof |
| Packet Mine | Mine without server confirmation — bypass all anti-cheat break checks |
| Nuker | Destroy all blocks in radius instantly — configurable radius, filter, packet mode |
| Vein Miner | Break entire connected ore veins instantly — flood fill algorithm |

## Movement (5)

| Module | Description |
|---|---|
| Fly | Client-side fly with adjustable speed and creative-like abilities |
| Timer | Speeds up the client tick loop from 0.1× to 50× so movement, mining, and attack cooldowns run faster; lerps toward the target speed every tick for smooth transitions |
| Phase | Flips the client's noClip flag on every tick so you can walk through any block, including obsidian and bedrock when "All Blocks" is on; restores the original flag on disable |
| Scaffold | Auto-place blocks under your feet while walking |
| NoSlow | Negate slowdown from soul sand, cobweb, honey, sneaking, eating |

## Travel (2)

| Module | Description |
|---|---|
| Goto | Walks you to exact coordinates using the A* pathfinder: re-checks progress every tick, sprints when the route is clear, disables itself on arrival within the arrival distance |
| Elytra Flight | Keeps you airborne on an elytra: auto-equips it if it's in your inventory, jumps to take off, fires a firework rocket on a configurable tick interval to maintain speed |

## Utility (2)

| Module | Description |
|---|---|
| Auto Bridge | Place blocks under you while walking to prevent falling |
| Auto Tool | Automatically switch to the best tool for the block you're looking at |

## Storage (1)

| Module | Description |
|---|---|
| Inventory Sort | Rearranges your inventory a few slots per tick so the game never freezes: merges partial stacks, sorts by type/name/stack size/value, handles the hotbar separately, can drop or void trash items |

## Safety (2)

| Module | Description |
|---|---|
| No Fall | Watches your fall state every tick and cancels fall damage using one of seven methods — packet, motion, ground spoof, water, hay, slime, or boat; counts prevented falls and can cap at a max distance |
| Auto Totem | Checks once per second whether your offhand holds a Totem of Undying and swaps one from inventory the moment the slot is empty; falls back to a golden apple if no totem remains |

## Visual (2)

| Module | Description |
|---|---|
| Fullbright V2 | Pushes gamma to 16 so caves and night are fully lit without torches; remembers your previous gamma, re-asserts it every tick against resets, restores on disable |
| Freecam | Detach camera — fly through walls, mine remotely, player stays |

---

## Notes

- Enabling any of these on a **multiplayer server** opens the BEACON
  confirmation modal: KillAura, AutoCrystal, Nuker, PacketMine, Reach,
  Velocity, NoKnockback, Fly, Phase.
- The AI orchestrator's system prompt lists this same registry
  (generated from `ModuleManager.getModuleNames()`), so it can never
  drift from the real list.
