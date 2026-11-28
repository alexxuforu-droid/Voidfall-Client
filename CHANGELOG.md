# Changelog

<!-- SILK_LACQUER Wave 6 (CANON): the release index. Sections below are
     chronological-newest-first; each wave/vein/feature keeps its own
     detailed entry. -->

- **[6.0.0] — SUPERNOVA** — the APEX combat protocol (real crits,
  sprint-reset, CHARGED timing, weapon DPS 2.0, crystal math 2.0),
  the Timer fix, Auto Eat, the Combat Proving Ground test rig, and
  the combat-sound identity
- **[5.1.0] — VOIDFORGE** — modules turn ON when attacked (CombatGuard),
  power levels that actually scale strength (0-5, UI + commands), the
  stronger-modules pass, Auto Heal, and vanilla-exact themed menus
- **[5.0.0] — THE ONE VOID** — one identity, one brain, honest hands,
  one face, and the QA gates that prove it (see the full entry below)
- **[4.6.0] — ARTISAN** — the AI that practices a craft: player-verb
  executor (modules structurally off-limits), installable knowledge
  packs, the build detailer, and redstone intelligence tiered by model
  quality. *Correction: this entry originally claimed SNEAK/SPRINT as
  live verbs — they were unreachable until 5.0.0 wired the dispatch.*
- **[4.5.0] — SILK LACQUER** — the finishing coat: wired what shipped
  unwired, cut what was dead, sealed the seams with guards
- **[4.4.0] — BLACK MILK** — 11 net-new capabilities (ARCHITECT, BESTIARY,
  COMPASS, DREAM CATCHER, WAYFARER, TIME MACHINE, CARTOGRAPHER, ORACLE,
  MENTOR, HERMIT, WHISPER NET)
- **[4.3.0] — GLASS MARROW** — 8/8 veins: invisible polish (latency,
  modularity, data hygiene, error recovery, telemetry, consistency,
  accessibility, build hygiene)
- **[4.2.0] — OBSIDIAN HAND** — 8/8 waves: visible polish (keycaps,
  sounds, onboarding, confirmations, colors, docs, easter eggs)
- **[4.1.0] — AI Expansion** — 17 actions, PLAN chains, 5-model launcher
- **[4.0.x] — Foundation** — schematics, browser, polish rounds

---

## [6.0.0] — SUPERNOVA: the APEX combat protocol + the Proving Ground

> The user directive: »the strongest we could possibly make every
> module — never miss, always hit, always crit — and a full in-game
> test rig so it's easy to verify.« The deep audit that preceded this
> found the combat stack was largely theater: the crit modules were
> silent no-ops (reflection targeted the wrong class + a mixin that
> never existed), the weapon picker was a name table that thought plain
> diamond beat Sharpness V netherite, the crystal math capped at 12
> real damage 42.5, and Timer could StackOverflowError at any speed.
> SUPERNOVA makes the claims true and measures them.

### APEX — the combat protocol

- **`core/CombatPackets`** — the shared technique library: the REAL
  crit dance (0.0625-up + down packets → genuine server-registered
  fall → vanilla flags the mid-fall hit → true 1.5× on every attack),
  sprint-reset (+1 damage + knockback per hit), the fixed
  fall-distance setter (targets `Entity` — the declaring class in
  1.21.1; the old `LivingEntity` reflection never worked, not once,
  ever), and one-shot ground spoof. All anti-detection gated: full
  power in singleplayer, safe profile on protected servers.
- **Critical Hits: first working implementation of its life.** Wired
  into KillAura's real attack path (arm → attack → land), sprint
  bonus built in, the dead `shouldCrit` API and the lie comment
  deleted.
- **KillAura APEX loop:** the **CHARGED** mode (default) fires the
  exact tick the vanilla cooldown hits full — every hit maximum
  damage, up to 60 full-power attacks/sec under combat Timer; the
  **SPAM** dial kept, honestly labeled as weaker-per-hit. Weapon
  selection 2.0 reads real attribute damage + attack speed + actual
  Sharpness levels (true DPS — the name table is gone). `hitsPerTarget`
  and `hitboxSize` wired (both were registered-but-dead since they
  were written); `antiAim` deleted (it edited angles AFTER the packet
  was sent — a literal no-op); the dead forceCriticalHit deleted.
- **AutoCrystal 2.0:** the vanilla-faithful damage model — real 42.5
  max falloff, armor points, resistance, blast protection, and a
  block-occlusion raycast (the old model's own comment claimed armor
  reduction it never applied). `antiTotem` WIRED: a totem-holding
  target gets faceplaced to pop the totem. P4+ bypasses the hidden
  10-16 tick human-jitter on crystal breaks.
- **Timer, fixed for real:** a ThreadLocal re-entrancy guard kills the
  recursion bomb structurally; fractional speeds actually work now
  (2.5× = 2,3,2,3); CombatGuard auto-syncs 3× during fights (manual
  slider always wins); the three dead settings deleted. Safe at any
  slider value.

### The Combat Proving Ground

- **`/voidfall combattest`** — the full APEX test rig, run in-game.
  Spawns armored test dummies, runs 5 measured scenarios (raw DPS on
  a diamond-armored zombie, crit-rate, weapon-selection, the power
  ladder P1 vs P5, CombatGuard engage/stand-down), reports REAL
  numbers — hits, hits/sec, crit %, damage dealt, effective DPS,
  time-to-kill — to chat and `combattest-report.json`.
- **Hard gates:** singleplayer AND creative AND operator (permission
  level 2). The rig spawns and kills entities; it refuses everywhere
  that isn't a sanctioned test environment.

### The rest of the supernova

- **Auto Eat (module #32)** — the real hunger module: eats the best
  safe food below the threshold, waits for your swing, skips rotten
  flesh, power-scaled reaction.
- **`/voidfall apex` + the APEX quick button** — everything on, all
  combat power 5, CombatGuard + Timer sync armed. One command or one
  click.
- **Combat-sound identity:** guard-engage (the urgent low-root
  strike), power-dial ticks that rise with the level, and the
  godlike triad when a module pins at P5.
- **`ApexProtocolTest`** — the guard suite: the crit dance is pinned,
  the Entity-class reflection is pinned, the crash fix is pinned,
  the damage model is unit-tested against vanilla expectations
  (naked ≈ 42, full diamond ≈ a quarter, blast prot near-immune,
  occlusion cuts hard, beyond 12 blocks = zero), and the
  registered-but-dead combat setting class is source-scanned to
  extinction.

---

## [5.1.0] — VOIDFORGE: never weaker when it matters

> The user reports that drove this: »modules turn off randomly when I'm
> getting attacked« (root-caused: SafetySystem's LOW_HEALTH handler
> called stopAll() at <20% HP — silent, permanent, fired at the worst
> moment), »I couldn't find any power level setting« (there wasn't one —
> power existed in code with zero UI, zero commands, and zero effect),
> and »the menus are way off« (hand-drawn pack textures with guessed
> slot coordinates).

### CombatGuard — full panic mode (user decision)

- **The LOW_HEALTH stopAll() path is dead.** Being attacked now
  ENGAGES: force-enables the combat set (Kill Aura, Auto Totem, No
  Knockback, Velocity, Critical Hits, Auto Block, Reach, Auto Crystal,
  Auto Heal, No Fall), **temporarily raises each combat module's power
  +1** for the fight, then restores the exact pre-fight state (what was
  on stays on; what we turned on turns off; power levels restored) when
  the fight ends (no hostiles 8s + HP recovered, 20s hard timeout).
  CombatGuard NEVER disables anything.
- Settings (SettingsUI → Safety): enable, power surge, engage toast,
  trigger-health slider (10-90%).
- **Auto Totem's pop-and-die dependency removed** — it used to
  auto-disable the instant your totem popped (i.e. on the lethal hit).
  Now no-ops quietly when out of totems.
- **AntiStuck no longer stops all modules** — 20s stuck pauses the
  movement modules only and auto-resumes on movement.

### Power levels that actually do something

- One shared ladder on `Module`: P0 dormant, P1 base, P3 = 2x, P5 =
  godlike (5x). Combat modules read it live:
  **KillAura** (APS, range, max-targets, target capacity all scale),
  **Velocity** (knockback reduction pushed toward 100%), **Reach**
  (ceiling 3.5 → 4.5 blocks at P5), **CriticalHits** (P0 dormant),
  **AutoBlock** (blocks earlier per level), **NoFall** (faster spoof
  bursts), **AutoTotem** (5x faster reaction at P5).
- **The POWER row** in ModuleListUI — every module gets it (the
  expand-panel gate that hid zero-setting modules is gone), 0-5 stepper
  + 5-segment power bar + click-a-segment, persists via the previously
  dead `setModulePowerLevel` API, shows the server-capped effective
  level when anti-detection clamps.
- **`/voidfall power <module> 0-5`**, **`/voidfall power all <n>`**, and
  bare **`/voidfall power`** dumps every module's level as a bar.

### Stronger defaults + bug fixes

- **Auto Block**: internal master toggle defaulted OFF (silent no-op
  bug) → ON; trigger threshold 50% → 40%.
- **No Fall**: same internal-toggle bug fixed (defaulted OFF → ON).
- **AutoHeal (module #31)**: drinks healing potions → eats gapples →
  eats best food, combat-aware (waits for your swing), power-scaled
  reaction speed, never leaves you mid-use.

### The menus are fixed (vanilla-exact theming)

- `scripts/repack_vanilla_gui.py`: extracts the REAL 1.21.1 GUI
  textures from the loom cache and recolors them pixel-for-pixel to The
  Void ramp — inventory, chest, horse, hopper, dispenser, furnaces,
  crafter, crafting/anvil/beacon/brewing/enchanting/villager/loom/
  cartography/stonecutter/grindstone/smithing/shulker, gamemode
  switcher, recipe book, menu background, book (25 surfaces). Slot
  coordinates are vanilla's own — they land exactly right.
- The broken hand-drawn `inventory/generic_54/horse/chat` overrides
  and the global font override (a bad-ttf-breaks-all-text risk) are
  deleted from the forge.

---

## [5.0.0] — THE ONE VOID: three surfaces, one identity, one brain, zero lies

> The master plan (ONE_VOID_PLAN.md): every number the project claims is
> either true or fixed; every feature that exists is reachable; launcher,
> mod, and pack look like one product made by one hand.

### P1 TRUTH — every lie killed

- **The module-name resolver.** ~25 phantom module names across four
  subsystems (planner templates, decision engine, presets, triggers)
  silently no-opped. One `core/ModuleNameResolver` now maps every
  caller-emittable name to a real module or a real service-action
  (EAT/SMELT/DEPOSIT/SORT/EQUIP_ARMOR/FISH/COMBAT). The
  `PhantomModuleGuardTest` makes the bug class unshippable.
- **ESP + Structure Finder registered** (30 modules now, not 28) — the
  909-line ESPRenderer was 100% dead; `RenderHooks`/`GameRendererMixin`
  are driven from real module state.
- **Presets rewritten** against the resolver (pvp/mining/farm each enable
  ≥3 real modules, selftest-asserted). Selftest: module-count assertion
  fixed (was ≥80 with 28 real — permanently failing), Test 1's phantom
  lookup fixed, the four pasted duplicate blocks removed, per-test
  results now printed.
- **The ten behavioral bugs**: orchestrator module leakage on natural
  completion (every DONE path tears down), GATHERING 30s deadline,
  DETAIL_BUILD (0,0,0) → real census coordinates, SettingsUI 5-vs-6
  tabs, ErrorRecovery farming+general strategies, substring resource
  matching (exact-or-family + cache), LLMBridge Gson + HTTP-retry parity
  + endpoint circuit breaker, Fly anti-kick real packets, containerCount
  wired, per-module isBusy. Plus the stuck-eat-key (useKey pressed,
  never released).

### P2 ONE BRAIN — the two AI stacks are one

- **One action vocabulary**: the 7-verb private vocabulary is dead; both
  stacks speak the same schema. SNEAK/SPRINT wired for real (the 4.6.0
  claim finally true).
- **One safety layer**: `AiCommandValidator` — command blacklist, PvP
  refusal, structural validation, server rules; both stacks route
  through it. The unused BLOCKED_PACKET_ACTIONS set deleted.
- **One tier table**: the mod exports `tiers.json`; the launcher reads it
  (embedded fallback) — a 70b model can never read VERIFIER in-game and
  "T3" in the launcher again. `/voidfall ai capability` and
  `/api/ai/capability` render the same table.
- **The honest playground**: the golden-file prompt contract
  (`qa/prompt-golden.json`) — the launcher embeds the game's real
  prompt + generation params; drift tests on both sides.
- **Memory**: the AI remembers the last 6 turns + the session goal
  ("continue where you left off" works). **Streaming**: Ollama SSE →
  typewriter in the AI chat overlay (`?` prefix), non-stream fallback.
- **Prompt quality**: per-tier num_predict/temperature profiles
  (coder-class models get lower temp + more tokens), the action list
  compressed to numbered one-liners, WorldUnderstanding's W1–W12 scan
  wired into the system prompt.

### P3 HANDS — the AI that actually plays

- **Goal predicates**: MINE_TREE finishes when the logs are in
  inventory, MINE_BLOCK when the count is met, FIGHTING when the
  hostiles-at-start are cleared — timers are fallbacks only.
- **Semantic targets**: `PATHFIND_TO home|spawn|nearest_hostile|
  nearest_tree|nearest_<block>|<waypoint>`; mining paths toward the
  located target before enabling modules.
- **The MINE/CRAFT chain is real**: CrafterService gained the honest
  smelt path (consume raw + fuel, yield ingots) — "mine iron, smelt,
  craft a pickaxe" executes.
- **The selection wand** (locked decision, implemented): named wooden
  hoe, corner clicks, in-world ghost box, `/voidfall wand copy` exports
  regions to the schematic library (the 98-LOC CopyPaste is live).
- **The honest swarm** (locked decision): a "bot" is a named background
  goal sharing the one action executor; steps run real modules/services
  with a 3-strike skip; `/voidfall swarm add|list|remove`; the 25.6s
  comms delay is opt-in realism (default off); the simulate-completion
  log theater is gone.
- **PREDICT wired to reality**: the oracle's what-if cites the real
  predictor stack (TPS trend, weather, diamonds/hr, path hazards).
- **One autonomy ladder**: NONE/MANUAL/FULL everywhere, default MANUAL
  (confirm per generic action), launcher-parity documented.

### P4 ONE FACE — The Void everywhere (locked decision)

- **Tokens**: white is the only accent (`0xFFFFFFFF`); graphite ramp →
  pure neutral black family (`0A0A0A/141416/1D1D21`); semantic
  ok/warn/err stay. Chat-code table + typography spec updated.
- **The menu backdrop is the launcher's night sky**: the nebula atlases
  regenerated as white-star sheets at the launcher's EXACT
  `body::before` coordinates (`gen_nebula_atlas.py`).
- **Resource pack v5.0.0 "The Void"**: white diamond on black; widgets
  white-on-black with white corner brackets; crosshair white;
  hearts/food/armor stay semantic; glint white streaks; panorama pure
  star field; **coverage extended** (chat panel + input, advancement
  toast, boss bar, mob-effect background, recipe book, horse GUI — 66
  files).
- **One contrast gate, three surfaces**: `contrast_audit.py` retargeted
  to v5 tokens and extended to audit the launcher `:root` and the pack
  (the launcher's --text-3 raised to pass the 3:1 caption floor).
- **Sound identity**: every cue re-pitched to one A-minor pentatonic
  table; 3 new cues (goal-complete chime, swarm-checkin blip,
  wand-select tick).

### P5 REFACTORS (partial, guarded)

- `blueprint open` exists (the command its help always promised).
- The 1.21.1 Frustum migration shipped (`RenderBudget.frustumCull` —
  was a stub returning false).
- The mod-jar font JSONs deleted (dead code paths — decided once).
- i18n: the main-screen titles + AI chat strings routed through
  LanguageManager (en-only by design).
- **Guarded for later**: the VoidCommand registrar split and the
  SettingsUI declarative rewrite are protected by the new
  CommandTreeIdentityTest snapshot — the physical split can land
  provably-neutral whenever needed.

### P6 PROOF — the QA gates actually run

- **QaHarness** (P6.1): config marker `qa.autoTestOnLaunch` → the mod
  runs itself on world join (selftest checks + moduletest + AI offline
  smoke) and writes one consolidated `qa-report.json`;
  `scripts/e2e-qa-boot.ps1` boots the game, waits, parses the verdict —
  CI can now test the mod in a real game.
- **vision_check.py** (P6.2): the referenced-but-missing script exists —
  black-lock (no navy), ≥4.5:1 body contrast, non-empty, ≥2px motion
  delta across captures.

### P7 SHIP — the numbers are true

- README truth pass: 30 modules / 34 actions / 27 schematics, the real
  keybind table (no phantom Right-Shift), one Build section, no stale
  v4.1 footer.
- **One version stamp**: 5.0.0 in mod (`fabric.mod.json` via gradle),
  `pack.version`, `pack.mcmeta`, launcher (derives from the jar).
- `fabric.mod.json` description tells the truth (30 modules, 34
  actions, the wand, the swarm).

---

## [4.6.0] — ARTISAN: the AI that practices a craft

> Four user asks, one plan: instruct me on building (or add the details
> yourself), get good at redstone, learn other mods from installable
> knowledge databases, and act with the full dexterity of a player —
> while being structurally incapable of ever touching a cheat module.

### 1 HANDS — the generic player-verb vocabulary

10 low-level verbs the LLM composes like a player presses buttons:
`ATTACK`, `USE_ITEM`, `INTERACT`, `PLACE`, `DROP`, `SELECT_SLOT`,
`LOOK`, `JUMP`, `SNEAK`, `SPRINT` — plus `INSPECT_AREA`, the read-only
area census shared with ORNAMENT. Autonomy slider (`/voidfall ai
autonomy none|manual|full`) with the user-decision server warning;
**the executor source contains zero module symbols, pinned by test —
the full-auto AI can never touch a cheat module.**

### 2 LIBRARY — installable knowledge databases

`voidclient/knowledge/*.json` packs teach the AI other mods; an
**auto-generator** (`/voidfall knowledge generate <mod>`) drafts a pack
from a loaded mod's registries; `VK-` share codes (the ARCHITECT codec)
move packs between players. Every pack byte passes the action-smuggler
sanitizer; the prompt carries a hard 1500-char/pack + 4-pack budget.

### 3 ORNAMENT — the build detailer

`DETAIL_BUILD`: inspect → five pure-logic rules (RIM, TRIM, FLOOR,
LIGHT, SYMMETRY) propose on-site-material details. The slider
(`/voidfall ai detail tell|suggest|auto`): **TELL** narrates, **SUGGEST**
BEACON-confirms, **AUTO** places lanterns through the module-free
executor — structural rules always describe.

### 4 CIRCUIT — redstone intelligence, tiered by model quality

The model-quality gate (user decision 2): small models get the
**builtin redstone knowledge pack** (ships enabled, user-editable);
7b+ unlocks the **VERIFIER** (`INSPECT_CIRCUIT` — five defect rules in
player language: dead dust, reversed repeaters, unpowered inputs,
comparator-mode slips, torch burnout traps); 12b+ unlocks the
**DESIGNER** (`BUILD_CIRCUIT` — template-matched from 7 hand-tested
patterns; unknown goals describe the library, never hallucinate).
`/voidfall ai capability` prints your tier table.

**Tests: 404 → 443 Java + 11 Go.** All green. The doc-drift guard caught
every new command literal the moment it shipped (four catches).

---

## [4.5.0] — SILK LACQUER (the finishing coat)

> "All waves shipped" ≠ "all waves landed." This release is the audit
> that proved it — and the fixes.

The audit found: a browser that couldn't be clicked (its input mixins
were never registered), a CI matrix that would fail on first run (a
machine-specific JDK path committed to a tracked file), seven
features built but never wired (crash screen with zero callers, a
font-scale slider that changed nothing, mentor replies that never
reached the mentor panel…), three command aliases toggling modules
that don't exist, docs missing an entire release's commands, and a
sound/colorblind/i18n story that stopped at the v4.2 screens.

### Fixed (P0s — broken at v4.4.0)

- **Browser input registered.** `MouseMixin` + `KeyboardMixin` were
  written, defensive, and completely inert — the overlay could be
  neither clicked nor typed into, and every toast's dismiss/copy
  buttons were dead (same mixin fed them). Registered.
- **CI unfixed before it broke.** The JDK-21 pin carried a Windows
  path in a tracked file — ubuntu/macos runners would fail on first
  run. Pin removed; the requirement moved to a lint.sh guard + docs.
  Also registered the HUD STOP-ALL and ESC-closes-browser mixins
  (live-but-unregistered, same bug class).
- **The mixin guard**: every `*Mixin.java` must be registered or
  whitelisted-with-reason. The class of bug can never ship silently
  again.

### Landed (built-but-unwired)

- `CrashRecoveryScreen` gained its callers: the VoidScreen fault
  handler escalates to it, and a faulting module tick disables the
  module + opens it (the tick loop survives a throwing module).
- Mentor replies route to the open MentorScreen (the panel no longer
  sits on "thinking…" forever while the answer lands in chat).
- **fontScale actually applies**: center-anchored matrix scale in
  VoidScreen + the HUD panels (snapped to pixel-font-safe steps);
  full-screen effects stay at true resolution.
- Compass 30s fade (was a hard cut), toast "i" tooltip (level +
  timestamp), WhisperNet peer list + honest broadcast semantics,
  dream journal chest-opens.

### Cut

- Dead aliases (`antibot`/`antiknockback`/`triggerbot` — modules
  never existed; a dead-alias guard now fails the build on any
  recurrence), `KeybindHelpScreen` (orphaned since Wave 4), the
  legacy CSS token block, and the 12 `COLOR_*` shims (61 caller
  sites swept to canonical constants — the DRIFT promise kept).

### Finished

- **VOICE**: the BLACK_MILK screens join the sound matrix (replay
  transport, mentor send, confirm buttons, browser nav, help keys;
  feature commands pair with the success blip).
- **SIGHT**: §-code colorblind translator (`a→b`, `c→d`, `e→6`) +
  module-status glyphs and the confirm YES fill through the palette;
  tooltips unified (one placement rule, one hover-delay constant,
  bottom-edge flip).
- **TONGUE**: the full en_us bundle (60+ keys, every family) and the
  crash screen — the emergency surface — routes through
  `LanguageManager`; a bundle-coverage guard fails the build on any
  `t()` key missing from the bundle.
- **CANON**: HelpOverlay's command index now comes from the LIVE
  dispatcher (the last hand-list is dead); `docs/commands.md`
  regenerated (76 literals incl. every BLACK MILK command) with
  drift guards on commands + modules docs; `fabric.mod.json`
  branding; CHANGELOG release index.
- **GRACE**: the system prompt extracted to `LlmPromptBuilder`
  (verbatim; the builder is now directly testable — every hard-won
  rule pinned: ENGAGE_TARGET scope, base-waypoint guard, PREDICT
  cap, the [H] fix).
- **PROOF**: the overflow test rewritten deterministic (latches, zero
  sleeps) — and it caught a **real executor bug**: the overflow
  handler could cancel the RUNNING Ollama call while leaving the
  stale queued one alive (worst case: every overflow killed the
  live request via the re-entrant fallback). Fixed in production +
  mirror; the toast now only fires when a request actually dropped.

**8 of 10 waves shipped** (TRUTH, WIRING, CLEAN CUTS, VOICE, SIGHT,
TONGUE, CANON, GRACE-prompt, PROOF). Deliberately deferred to a fresh
session per the plan's own risk note: the SettingsUI widget refactor +
VoidCommand registrar split (Wave 7's second half — "the one genuinely
delicate change", pinned-first approach documented) and the final
in-game smoke checklist. Tests: 176 (v4.1) → **404** + 11 Go, green.

---

## [4.4.0] — BLACK MILK: 11 net-new capabilities

The "does things nobody else does" release — every feature here is a
real capability, not a tweak. All shipped, one commit each, 373 Java
+ 11 Go tests green.

| # | Feature | One-liner |
|---|---|---|
| 1 | **ARCHITECT** | Schematic share codes — `VF-…` text IS the entire build (`be1ae0c`) |
| 2 | **BESTIARY** | Encounter encyclopedia + kill log, mixin-tracked, privacy-scoped (`ef5d96d`) |
| 3 | **COMPASS** | First-spawn goal assistant (village/ocean/cave, 5-min + 3-biome exits) (`54d2b9b`) |
| 4 | **DREAM CATCHER** | AI "what happened while you slept" morning summaries (`64c813d`) |
| 5 | **WAYFARER** | Stamina-aware path ETA + food run-dry warning — read-only (`445ce16`) |
| 6 | **TIME MACHINE** | Build replay: tape every placement, scrubber to watch the build rise (`06993e5`) |
| 7 | **CARTOGRAPHER** | Auto-filling biome map, elevation-tinted, PNG export (`5653b28`) |
| 8 | **ORACLE** | `PREDICT` AI action — in-memory what-if before risky plans (`740db57`) |
| 9 | **MENTOR** | Teaching mode: describes, never acts; JSON actions stripped from replies (`a5960fb`) |
| 10 | **HERMIT** | Virtual personal-instance testing; exit restores everything (`9804478`) |
| 11 | **WHISPER NET** | LAN multicast chat, ttl=1, off-by-default, auto-mute spam (this commit) |

Also in this release train: the OBSIDIAN HAND follow-up (`a06c7f4`,
BEACON don't-ask-again honored + confirm blip), GLASS MARROW complete
(`c03e0b7`…`dc08506`, veins WHISPER/WELD/TIDE/HOLLOW/RIBBON/MIRROR/
PALM/PRISM), a real Gradle-under-JDK-25 build fix, and a `.gitignore`
fix that had been silently swallowing source dirs named `build/`.

### BLACK_MILK single-player policy (enforced)

World-heavy features (COMPASS, HERMIT) refuse on public servers at the
command handler; WHISPER NET is physically never started when joined
to a non-LAN address; easter eggs remain singleplayer-gated from
v4.2.0.

## [4.4.0] — BLACK MILK: Feature 1 "ARCHITECT" (schematic share codes)

The new-capabilities release begins. »Litematica .litematic files are
multi-MB. A share code IS the entire schematic.«

### Added

- **`feature/architect/SchematicCode`** — the share-code codec.
  `/voidfall schematic export <name>` prints a `VF-…` code;
  `/voidfall schematic import <code>` registers the schematic locally
  as a buildable — after which `/voidfall blueprint <name>` and the
  AI's `BUILD_STRUCTURE` both work with it. No cloud, no files, just
  text between two players.
- **Binary payload format (v1)** — palette of unique block ids +
  per-axis zigzag delta varints written as three homogeneous streams
  + RLE'd palette-index stream, all raw-DEFLATE compressed (BEST_
  COMPRESSION, no gzip container overhead) and base36-encoded with
  3-char hyphen grouping. Measured: a uniform 1000-block wall →
  ~166 chars (the plan's <80-char target assumed ~50; base36's
  5.17 bits/char + fixed header make that unreachable — 166 fits one
  chat message with headroom, which is the plan's actual intent).
- **`SchematicLibrary.registerCustom`** — imported codes become
  first-class schematics: derives the bounding box from entries,
  refuses to shadow catalog names, logs registration.
- **Import hygiene** — name collisions suffix (`name_2`, `name_3`…)
  instead of refusing; hostile codes (wrong prefix, bad base36, bad
  deflate, truncated varints, palette-index out of range, over the
  100k entry cap) decode to `null` and never throw; names sanitized
  to `[a-z0-9_]` (≤64), block ids namespace-stripped and sanitized.

### Tests

- `SchematicCodeTest` (10) — round-trips preserve name + entries +
  negative coords; the 1000-block budget (<200 chars, measured
  166); adversarial 8-material chaos still round-trips; hostile
  inputs return null not throw; the 100k entry cap + sanitizer rules
  (namespace strip, space→underscore, fallbacks) + grouping + base36
  round-trips with the leading-zero sentinel.

**BLACK MILK progress: 1/11 features.** Total: 295 Java + 11 Go
tests, all green.

## [4.3.0] — GLASS MARROW complete (8/8 veins)

The invisible-polish release: latency (WHISPER), modularity (WELD),
data hygiene (TIDE), error recovery (HOLLOW), local telemetry
(RIBBON), consistency (MIRROR), accessibility (PALM), and build
hygiene (PRISM).

## [4.3.0] — GLASS MARROW: Vein 8 "PRISM" (build hygiene)

The "the build is slow for no good reason" wave — the capstone.

### Added

- **Gradle performance flags** — `org.gradle.configuration-cache`,
  `parallel`, and `caching` enabled. Verified on this machine:
  compileJava went 17s cold → **5s cached** (the plan's <12s cold /
  <3s incremental target range). Loom 1.10 is config-cache
  compatible; entries store + reuse cleanly.
- **CI matrix** — `.github/workflows/build.yml` now builds + tests on
  **ubuntu / macos / windows** for BOTH the mod (Java 21, gradle
  cache) and a new dedicated launcher job (Go 1.22, `go vet` + `go
  test`, module cache keyed on `go.sum`). Was linux-only.
- **Launcher size budget** — enforced in CI (Linux runner) and in the
  new `scripts/build-launcher.sh`: release build with `-trimpath
  -ldflags="-s -w"` must stay ≤ 25 MB or the build fails.
- **`scripts/lint.sh`** — the fast pre-commit gate: `gradlew check -x
  test` + `go vet` + `goimports` (skips Go checks gracefully when Go
  isn't installed). Bypassable with `--no-verify` — the goal is
  catching careless commits, not policy.
- **`scripts/install-hooks.sh`** — installs the pre-commit hook that
  delegates to lint.sh; backs up an existing hook instead of
  clobbering it.

### Tests

- `PrismBuildHygieneTest` (4) — gradle flags pinned, the CI matrix
  covers all three OSes with both mod + launcher jobs and Go module
  caching, the 25MB budget is enforced in CI + the release script
  with `-s -w` + `-trimpath`, lint/hook scripts exist with the right
  delegation + backup semantics.

**GLASS MARROW: 8/8 veins shipped.** Total: 284 Java + 11 Go tests,
all green.

## [4.3.0] — GLASS MARROW: Vein 5 "PALM" (accessibility)

The "colorblind and low-vision players are second-class no more" wave.
A deuteranopia-safe signal palette, a font-scale slider, left-hand
mode, and the localization scaffolding — shipped en_us only, per the
plan's escape-hatch rule.

### Added

- **`AccessibilityPalette`** — signal-color remapping at render time.
  Colorblind mode (deuteranopia): OK green → teal `#00C8B4`, ERROR
  red → magenta `#FF6F91`, WARN yellow → orange `#FF9F1C`. High-
  contrast mode: same hues pushed toward full brightness. Non-signal
  colors (text, surfaces, the brand cyan) pass through untouched —
  only semantics remap, the brand stays the brand. Wired into the HUD
  HP bar (`hColor`) and every notification color (border, icon,
  progress line via `NotificationType.getRenderColor()`).
- **`VisualConfig` accessibility fields** — `fontScale` (0.8–1.5,
  default 1.0), `colorMode` ("normal" | "colorblind" |
  "highcontrast"), `leftHandMode` (default off) + the
  `isColorblind()` / `isHighContrastExtra()` helpers.
- **Settings ▸ Visuals ▸ Accessibility section** — a ◀ ▶ color-mode
  cycle (labels: NORMAL / COLORBLIND-SAFE (DEUTERANOPIA) / HIGH
  CONTRAST), a font-scale slider (click + drag, mapped onto the
  0.8–1.5 range), and a left-hand-mode toggle.
- **Left-hand mode** — remaps the default keybind cluster for
  one-handed play (AI Chat `;` → `J` when on, back on toggle-off);
  only touches bindings still at their defaults so custom binds are
  never clobbered.
- **`i18n/LanguageManager`** — the localization scaffolding. `t(key)`
  translates with a compiled-in en_us fallback bundle (missing keys
  echo themselves — visible so gaps get noticed, never a crash), a
  `voidclient/lang/<locale>.json` config-dir overlay that overrides
  without a mod update, and strict locale-tag normalization
  (`EN-US` → `en_us`; anything malformed → `en_us`). No translator
  pipeline, no machine translation — just the mechanism, per the
  plan.

### Tests

- `PalmAccessibilityTest` (8) — every remap is visually distinct from
  its source (>16 delta on some channel), the three colorblind
  targets are mutually distinguishable (no two within 24 on both R
  and B), `signal()` is identity for accent/text and in normal mode,
  the three new VisualConfig fields carry sane defaults, colorMode
  accepts all three variants, known i18n keys translate, unknown
  keys echo, bad locale tags normalize.

**GLASS MARROW progress: 7/8 veins.** Total: 280 Java + 11 Go tests,
all green.

## [4.3.0] — GLASS MARROW: Vein 2 "MIRROR" (consistency sweep)

The "same action behaves slightly differently everywhere" wave —
including two REAL wrong-key bugs found while sweeping.

### Fixed (real bugs found by the sweep)

- **The launcher hotkey legend named an unbound key.** It showed
  `V HUD` — nothing is bound to V; `H` toggles the HUD. Legend now:
  `H HUD · ; AI · B BROWSER · F1 HELP`.
- **The AI system prompt told players the wrong key too** — `[V]
  Toggle HUD` (unbound). Now `[H]`. A player asking the AI "how do I
  hide the HUD" got a key that does nothing.
- **The HUD idle bar said `V · open`** — also unbound. Now names the
  real entry point: `/voidfall`.

### Changed (the sweep)

- **Launcher CSS token migration** — all 61 legacy token uses
  (`--cyan`/`--red`/`--green`/`--text`/`--dim`) in component rules now
  use the canonical `--accent-brand`/`--accent-err`/`--accent-ok`/
  `--text-primary`/`--text-secondary` names from Wave 2 DRIFT. The
  `:root` alias block remains for one more release (v4.4.0) so any
  external custom CSS keeps working, then dies per the STYLE.md
  checklist.

### Verified (already consistent — pinned so it stays)

- Notification icons are glyph-only (`§7i`, `§a+`, `§e!`, `§cx`) in
  both toasts and logs.
- Help phrasing has no drift variants left (grep-swept).

### Tests

- `MirrorSweepTest` (5) — the legend shows the real keys (and not V,
  not H=HELP), the prompt's HUD line is `[H]`, the idle-bar hint names
  `/voidfall`, component CSS carries zero legacy token uses while the
  alias block survives, and the notification glyph set is locked.

**GLASS MARROW progress: 6/8 veins.** Total: 272 Java + 11 Go tests,
all green.

## [4.3.0] — GLASS MARROW: Vein 6 "RIBBON" (local telemetry)

The "we ship blind no more — but never leaky" wave. An opt-in, strictly
local telemetry log records what features get used, what crashes, and
how fast the game runs — to a JSONL file the user can read and wipe.
It is OFF by default, collects zero PII, and makes zero network calls.

### Added

- **`telemetry/Telemetry`** — anonymous install ID (random UUID, minted
  locally, persisted beside the log), feature-usage counters,
  tick/render nanosecond averaging, crash records (exception class +
  sanitized message + top frame), and a heartbeat flush that resets the
  counters. Four hard rules, test-pinned:
  - **OFF by default** — every write path no-ops until enabled.
  - **Never PII** — `sanitize()` strips IP literals and coordinate
    patterns from any message before it lands.
  - **No network** — the only IO is an append to
    `voidclient/telemetry.jsonl` (structurally pinned: no HTTP, no
    sockets, no URLs in the class).
  - **Capped** — rotates at 1000 lines (size-gated, atomic move).
- **`/voidfall telemetry on|off|status|show|clear`** — `show` prints
  the last 15 lines of the LOCAL log so the user sees exactly what's
  collected; `clear` wipes it. This transparency is what makes
  local-only honest.
- **Onboarding step 5** — the single opt-in prompt, shown once on the
  first-run tour: states plainly that it's local-only, OFF by default,
  and how to enable.
- **Wiring** — counters on module enable, blueprint start, and AI chat
  open; crash capture in `VoidScreen`'s fault handler; tick-time
  sampling + a once-a-minute heartbeat in the client tick (all gated
  behind `isEnabled()`, zero overhead when off).

### Tests

- `TelemetryTest` (8) — off-by-default toggle contract, sanitize
  strips IPs/coords but keeps ordinary messages, counters are pure
  memory, every path no-ops while disabled, the no-network structural
  pin, the append-only + 1000-line cap, the full command surface, and
  the onboarding opt-in step.

**GLASS MARROW progress: 5/8 veins.** Total: 267 Java + 11 Go tests,
all green.

## [4.3.0] — GLASS MARROW: Vein 3 "HOLLOW" (error recovery)

The "when something fails, the path back is not obvious" wave. A
friendly crash screen replaces the raw stack dump, the blueprint undo
stack survives stops and crashes, `/voidfall doctor` sweeps every
subsystem, blocked modules show a persistent HUD warning, and the AI
queue overflow tells you what it dropped — plus one real recursion bug
found and fixed along the way.

### Added

- **`CrashRecoveryScreen`** — calm crash modal for mod-side throwables
  caught at top level: a one-liner ("Your world and items are safe"),
  the exception summary, a collapsible full trace ([+] / T key), KEEP
  PLAYING (close) and QUIT GAME (vanilla `scheduleStop`) buttons, ESC =
  keep playing, and a footer pointing at `latest.log`. Pauses the game
  (something is broken). Opens via
  `CrashRecoveryScreen.open(mc, throwable, where)` — never throws. Per
  the plan's risk note: this can only catch OUR throwables; if the JVM
  dies, no screen can render.
- **Blueprint undo autosave** — every 10th placement flushes the undo
  stack to `voidclient/blueprint_undo.json` (position + previous-block
  id per entry, structure name for context). `restoreUndoStack()` runs
  at boot, skips unresolvable block ids, and logs the restored count.
  A mid-build `/voidfall stop` or a crash no longer wipes undo history.
- **`/voidfall doctor` extended** — now runs the AI doctor THEN a new
  System Doctor sweep: config schema (v5 current / outdated), server
  vs singleplayer context, module-hotkey count, orphan module
  references (dead-name hotkeys + settings blocks), blueprint undo
  stack size, dependency-blocked module count, and last-exit
  cleanliness (recovery snapshot pending → points at
  `/voidfall recovery restore|clear`).
- **Broken-state HUD strip** — when any module is dependency-blocked, a
  pulsing WARN strip sits above the hotbar ("N module(s) blocked by
  failed dependencies · click to dismiss"). Click-to-dismiss latches
  (`brokenStateAcknowledged`) but re-arms when a new module blocks.
  Routing via `HudOverlay.handleClickAt`.
- **AI queue-overflow toast** — when the LLM executor's rejection
  handler drops the oldest pending request, a rate-limited (1 per 10s)
  warning toast says so: "AI request queue full — dropped the oldest
  pending request." Silent cancellation looked like the AI ignoring
  the player.

### Fixed

- **Rejection-handler recursion (real bug, found by the Wave 5 test
  after this vein's toast landed)** — the LLM executor's overflow
  handler retried `execute()` after cancelling the oldest task, but
  `cancel()` does NOT remove a queued task — the retry could reject
  again, re-entering the handler infinitely (`StackOverflowError`
  observed in `LLMBridgeBoundedExecutorTest`). Both the production
  handler and its test mirror now guard with an `inOverflowHandler`
  re-entrance flag: a nested rejection runs the task inline instead of
  retrying.

### Tests

- `HollowRecoveryTest` (6) — crash screen exists with both exits +
  collapsible trace + pause; undo autosave pins N=10, the target file,
  and the Nth-placement trigger; boot restore exists and skips
  unresolvable ids; the system doctor sweeps all six checks and
  `/voidfall doctor` runs both doctors; the HUD strip latches on
  dismissal and keys on `ModuleLifecycle.BLOCKED`; the overflow toast
  is rate-limited and says what was dropped.

**GLASS MARROW progress: 4/8 veins.** Total: 256 Java + 11 Go tests,
all green.

## [4.3.0] — GLASS MARROW: Vein 4 "TIDE" (data hygiene)

The "state in four places, all drifting" wave. Module settings now
live inside `config.json` (schema v5), the legacy file self-migrates
and deletes, full-state backup/restore exists, and every persisted
field is documented.

### Added

- **Schema v5** — `moduleSettings` (per-module setting blocks) is now a
  serialized sub-object inside `config.json`. On first v5 load, a
  legacy `module_settings.json` is merged **legacy-wins** (so nothing
  is lost), then deleted — the delete only runs after a successful
  merge; a failed merge keeps the file for a retry next boot. The v4 →
  v5 chain composes with the existing v1→v4 chain, so any old config
  migrates in one boot. Fresh installs stamp v5 directly.
- **`/voidfall config export`** — zips everything under `voidclient/`
  + `voidfall/` into `voidfall-backup-<epoch>.zip` in the game dir.
- **`/voidfall config import <file>`** — restores (BEACON-gated as
  irreversible). All-or-nothing: every entry is validated BEFORE any
  file is written; entries attempting zip-slip (`../` traversal) or
  absolute paths abort the import loudly. A
  `config.json.pre-import.<epoch>` snapshot keeps the previous state
  recoverable.
- **`config/ConfigBackup.java`** — the engine behind both commands;
  only files under the mod's two config roots can enter or leave an
  archive.
- **`docs/config-layout.md`** — the full schema table (every field,
  type, default, meaning), the version history 1→5, the other persisted
  files, corruption behavior, and the backup/restore contract.

### Fixed

- **`saveModuleSettings` no longer writes a second file** — it now only
  collects into the in-memory map; the normal config save serializes
  it. Previously every `save()` re-wrote `module_settings.json`, which
  is exactly how the two stores drifted in the first place.

### Tests

- `ConfigSchemaV5Test` (8) — v5 stamp pinned (default + fresh-install
  log), the load-migration branch exists, moduleSettings is
  non-transient (that's the point), merge is legacy-wins + delete-after-
  success, saveModuleSettings touches no file, import is zip-slip safe
  (validate-before-write, `..` refused, pre-import snapshot) and
  BEACON-gated as irreversible, export routes through ConfigBackup.

**GLASS MARROW progress: 3/8 veins.** Total: 237 Java + 11 Go tests,
all green.

## [4.3.0] — GLASS MARROW: Vein 7 "WELD" (modularity consolidation)

The "we copy-pasted logic and it drifted" wave. Three scattered
"where am I / what am I allowed to do" decisions now live in one
class, HP formatting lives in one util, and command help renders from
the live dispatcher instead of a hand-list that lied.

### Added

- **`core/VoidFormat`** — shared formatters. HP formatting previously
  lived in 5 places with 3 precisions (`%.0f/%.0f` in HudOverlay /
  StatusUI / ESPRenderer, `%.1f/%.1f` in the AI prompt). Now:
  `hp()` (whole numbers), `hpPrecise()` (one decimal),
  `hpPercent()`, `duration()` (m:ss), `durationCompact()` (<1s…2d),
  `pct()`. All locale-pinned to `Locale.ROOT` so the decimal separator
  never flips under a Turkish locale, null/NaN/Inf-safe with a `?`
  placeholder. All 4 sites swept.
- **`core/SafetyContext`** — the single source of truth for "is this a
  server / is anti-detection active / what's my capped power." Three
  sites previously decided independently and could disagree:
  `AiOrchestrator.isServerContext()` (throttle decision),
  `Module.getEffectivePowerLevel()` (inlined its own
  `isInSingleplayer()` read), and the `antiDetection` toggle readers.
  All delegate now. Per the plan's risk note, the power-cap behavior
  was pinned by test BEFORE the refactor — this is observationally a
  no-op.
- **`core/CommandIntrospector`** — walks a Brigadier dispatcher and
  renders the command tree (`inspect` / `renderChatLines` /
  `renderMarkdown`). `/voidfall help` now prints the REAL tree from
  the captured `activeDispatcher`; the old hand-maintained list had
  drifted (missing `ai`, `browser`, `tour`, `help` while listing
  dead aliases). The static list remains as a fallback for the
  pre-registration window.
- **`docs/validation-spec.md`** — the shared validation + filesystem
  layout rules both processes agree on: model-name whitelist (1–100
  ASCII + `.:_-/`), the config-dir layout table, the
  `llm.json`-is-the-only-shared-file rule, marker-file conventions,
  and the docs-regeneration note.

### Verified

- **`BlueprintPlacer.applySpeedMode`** — already consolidated to an
  enum with `intervalMs` (v4.0.2 work); no duplicate logic remained.

### Tests

- `WeldConsolidationTest` (9) — VoidFormat: whole/precise/percent HP,
  Turkish-locale stability, non-finite guards, duration formats, pct
  clamping. SafetyContext: headless power-cap pin (the plan-mandated
  pre-refactor pin — no client → no cap), zero-stays-zero,
  permissive-headless `isServer()`. Source-pins: Module + orchestrator
  delegate to SafetyContext, no inline singleplayer checks remain,
  CommandIntrospector's public API, and showHelp's introspection +
  fallback wiring.

**GLASS MARROW progress: 2/8 veins.** Total: 229 Java + 11 Go tests,
all green.

## [4.3.0] — GLASS MARROW: Vein 1 "WHISPER" (latency pass)

The "everything takes a few ticks too long" wave. Every fix targets the
input-to-render path: the orchestrator no longer runs its state machine
when nothing is pending, the HUD stats panel stopped re-dereferencing
the player 6× per frame, config saves from the settings screen coalesce,
the module filter stopped allocating ~20,000 strings/second, and the
launcher stopped re-hashing a multi-MB jar on every 4-second poll.

### Fixed (mod)

- **`AiOrchestrator.tick()` early-return** — IDLE and CLARIFYING do
  literally nothing; the tick counter, throttle math, and switch are
  now skipped when nothing is pending (runs 20×/second).
- **`HudOverlay.renderStats` player hoist** — `mc.player` dereferenced
  6× per render frame (60–240fps); now a single local + a null guard
  that also covers world-unload races between frames.
- **`NotificationManager.render` scaledWidth** — already hoisted;
  verified, no change needed.
- **`BrowserOverlay` title reflection cache** — `getMethod("getTitle")`
  ran a class-registry scan every frame while the browser was open. The
  `Method` is now resolved once per browser instance
  (`cachedTitleMethod` + `titleMethodResolved`), reset on new-browser
  creation, and a missing method stops retrying.

### Added (mod)

- **`VoidConfig.saveDebounced()`** — coalesces rapid save requests
  (slider drags fired dozens of blocking JSON writes per second) into
  one write per 200ms on a daemon thread. The daemon sleeps out the
  burst window so N calls → exactly 1 write. All 13 SettingsUI save
  sites now route through it; critical paths (shutdown hook,
  BrowserOverlay panel persistence) keep the immediate `save()`.
  `flushDebouncedSaves()` is the shutdown-path companion.
- **`ModuleListUI` filter haystack cache** — `matchesQuery` built
  `name + " " + description` and lowercased it on **every call**, 5–6
  calls per module per frame ≈ 20,000 allocations/second while the
  screen was open. Haystacks are now lowercased once per module
  (lazily, `haystackCache`), the needle once per search change
  (`searchLower`, refreshed in `armCascade`).
- **Parallelized cold-start** — the four file-IO-bound inits
  (Statistics, PresetManager, MacroSystem, HotkeyManager — each reads
  a JSON from disk) now run on a 4-worker pool with a `CountDownLatch`
  join (5s timeout) before anything that depends on them. Everything
  else stays sequential.

### Fixed (launcher)

- **`/api/state` mod-hash cache** — each poll re-hashed the entire mod
  jar (`sha256File` over a multi-MB file) + re-read `llm.json` +
  re-scanned the mods dir. `cachedModHash` keeps the last SHA-256 and
  invalidates only when the jar's mtime+size key changes or the 500ms
  window lapses with a different artifact — a `stat()` per poll
  instead of a full hash. `App.lastHashFileKey` pins the file identity.

### Tests

- `DebouncedSaveTest` (6, Java) — flush never throws; source-pins for
  the coalescing contract (savePending short-circuit, 200ms window,
  lastSaveQueuedAt refresh), SettingsUI routing, orchestrator tick
  early-return, title-reflection cache, and filter haystack cache.
- `snapshot_cache_test.go` (4, Go) — hash reuse within window,
  invalidation on jar change, empty-path short-circuit, and 16-way
  concurrent polls agreeing.

**GLASS MARROW progress: 1/8 veins.** Total: 220 Java + 11 Go tests,
all green.

## [4.1.0] — AI Expansion

### Added

**17-action vocabulary** (was 7). The LLM can now chain multi-step plans, mine trees, craft items, sleep, fish, breed animals, equip armor, follow players, and more.

| Category | Actions |
|---|---|
| Movement | `PATHFIND_TO`, `FOLLOW_PLAYER` |
| Building | `BUILD_STRUCTURE`, `PLACE_BLOCK` |
| Resource gathering | `GATHER_RESOURCE`, `MINE_BLOCK`, `MINE_TREE` (uses VeinMiner), `COLLECT_DROPS` |
| Crafting & survival | `CRAFT` (uses CrafterService), `EAT`, `SLEEP`, `EQUIP_ARMOR` |
| Combat | `ENGAGE_TARGET`, `GUARD_AREA` |
| World | `FISH`, `BREED_ANIMALS` |
| Meta | `PLAN` (sub-task chain), `ASK_CLARIFY`, `NO_OP` |

**`PLAN` action** — The LLM returns a `steps` array of sub-actions. The orchestrator runs them sequentially, with progress updates: `[1/5] mine_tree`, `[2/5] craft oak_planks 64`, `[3/5] build_structure small_house`, etc. When one step transitions to DONE, the next is popped from the queue. The whole plan is cancelled cleanly on `/voidfall ai cancel` or any new command.

**New service classes** (all in `com.voidclient.ai`):
- `CrafterService` — hardcoded vanilla recipe table for ~50 items (oak_planks, stick, crafting_table, furnace, chest, bookshelf, ladder, fence, door, torch, lantern, campfire, glass, shears, bucket, etc.). Consumes ingredients from inventory, gives crafted results.
- `FollowService` — periodically re-paths toward a named player, stops after 10 minutes or on cancel.
- `FishService` — casts fishing rod if water is within 3 blocks, recalls the bobber after 30s.
- `SleepService` — finds the nearest bed in a 16-block radius, attempts to sleep.
- `ArmorService` — scans inventory for armor pieces, equips the best per slot (leather < chainmail < iron < diamond < netherite).
- `AnimalService` — finds breedable pairs of cows/sheep/pigs/chickens within 8 blocks, drops breeding food to trigger breed.

**Launcher AI page** now has a curated model list with one-click install:
- `GET /api/ai/models/recommended` returns 5 recommended Ollama models with `installed` / `active` flags
- `POST /api/ai/install` starts a background pull, streams progress via SSE, persists selection on success
- The 5 models (smallest → largest): `qwen2.5:1.5b` (default, 1 GB), `qwen2.5:7b` (balanced, 5 GB), `llama3.1:8b` (broad, 5 GB), `qwen2.5-coder:7b` (best JSON, 5 GB), `mistral-nemo` (highest quality, 7 GB)

**5 more schematics** for AI to use in PLAN chains: `starter_shelter`, `mining_outpost`, `farm_compound`, `village_house`, `bridge_long`. Now 25 schematics with full block data (35 total in catalog).

### Fixed

- `SchematicLibrary` catalog had 5 entries in `WITH_BLOCKS` but missing from `CATALOG` (newly added Tier 5 structures). `hasBlockData()` returned false for them despite block data being loaded. Now all 25 entries are in both lists.
- `AiOrchestrator.cancel()` properly stops FollowService, FishService, and clears the PLAN queue.
- Settings tab keybinds updated to show all 10 hotkeys.

### Tests

Added 7 new tests in `AiCommandTest`: PLAN with sub-actions, plan validation, MINE_TREE params, CRAFT params, boolean action validity.
Updated `SchematicLibraryTest` to require ≥25 schematics with block data and verify all shipped schematics are in-bounds.

---

## [4.0.3] — Schematic Bundle

### Added

20 hand-authored schematics now ship with the mod, totaling **~13,500 blocks / ~1.2 MB** in the JAR. All procedurally generated via `scripts/gen_schematics*.py`; no third-party downloads.

**Tier 1 — Big builds (the centerpiece structures):**
- `castle` (32×24×32): 4 corner towers with ladders, central courtyard with fountain, throne room with red banners, gatehouse doorway, arrow slits — **4815 blocks / 440 KB**
- `manor` (21×10×21): 4 wings (dining/study/bedroom/storage), cross-shaped grand hall, stone brick exterior — 1835 blocks / 166 KB
- `large_house` (13×9×13): two-story villa, 4 rooms, glass windows, peaked roof — 752 blocks / 75 KB
- `medium_house` (9×7×9): family home with bed/crafting/furnace/chest — 342 blocks / 30 KB
- `cottage` (8×6×8): spruce planks, cobblestone chimney, peaked thatch roof — 284 blocks / 25 KB
- `fort` (17×5×17): star fort with 4 corner bastions (taller), arrow slits, battlements — 807 blocks / 78 KB

**Tier 2 — Defensive:**
- `gate` (7×6×5): fortified gatehouse with iron-bar portcullis — 188 blocks
- `drawbridge` (5×3×7): over a water-filled moat with oak fence winch posts — 64 blocks
- `bunker` (9×5×9): underground reinforced bunker with iron door + bunk beds — 296 blocks

**Tier 3 — Functional:**
- `farm_wheat` / `farm_carrot` / `farm_potato` (9×3×9): automated farms with central water + hopper row — 228 blocks each
- `farm_sugar_cane` (5×8×5): stacked auto-harvester with observers + pistons + glass roof — 100 blocks
- `mob_farm` (15×12×15): dark-room mob farm with spawner, water channel kill chamber, exterior ladder — 1187 blocks
- `enchanting_room` (7×5×7): 15 bookshelves + enchanting table + anvil — 206 blocks

**Tier 4 — Storage:**
- `large_chest_room` (9×4×9): warehouse with 32 double chests lining east/west walls — 279 blocks
- `library` (11×7×11): two-floor library with bookshelves + reading tables + ladders — 620 blocks

All block coordinates verified in-bounds via `scripts/verify_schematics.py`. BlueprintPlacer skips out-of-range blocks gracefully as a defense in depth.

### Tests

`SchematicLibraryTest` expanded: `catalogHasAtLeastTwentySchematics`, `atLeastTwentySchematicsShipWithBlockData`, `allShippedSchematicsAreInBounds`. 9 tests total for the schematic library.

---

## [4.0.2] — Voidfall Polish

### Added

- **Browser drag-to-move.** Drag the empty area of the address bar to move the panel; resize grip in the bottom-right corner resizes.
- **Browser panel persistence.** Panel position, size, and quality mode persist to `config.json`, restored on next launch.
- **Browser fade-in animation.** 220ms ease-out on open.
- **Browser bookmark navigation.** `BrowserOverlay.navigateTo(name|url)` resolves bookmark names (`youtube`, `polly`, `github`, `startpage`) and auto-prefixes `https://` if needed.
- **AI chat history persistence.** History saved to `config/voidclient/ai_chat_history.txt`, restored on next open.
- **AI chat command history.** Up/Down arrows recall previously sent commands (separate from view-scroll). Draft is saved when navigating history and restored at the end.
- **AI chat Shift+Enter newline.**
- **AI chat `/clear` command** (typed in the input).
- **AI chat busy indicator dot.** Pulses cyan when orchestrator is in a non-idle state.
- **`/voidfall ai cancel`** aborts running AI task, stops BlueprintPlacer + PathFinder, disables any modules the orchestrator enabled, clears undo stack.
- **`/voidfall browser open|close|navigate <target>|status|quality`** subcommands.
- **`/voidfall blueprint status|cancel`** subcommands.
- **`BlueprintPlacer` speed modes.** SLOW (200ms), NORMAL (50ms default), FAST (15ms).
- **`BlueprintPlacer` undo stack.** Capped at 256 entries; `undoLast()`, `getUndoSize()`, `clearUndo()`.
- **SettingsUI keybinds tab** shows all 10 hotkeys (browser B/X/G, AI chat `;`, plus existing).
- **24 new tests** covering AI action parsing, schematic library contract, and VoidConfig defaults/migrations.

### Fixed

- `BrowserOverlay.render()` now null-checks `MinecraftClient.getInstance()` + `textRenderer` + `getWindow()` before use.
- `BrowserOverlay.tick()` wraps `MCEF.getApp()` in try/catch; null app handle triggers `close()`.
- `AiOrchestrator.onChatMessage()` cancels the running task automatically when a new command arrives mid-execution.
- `AiOrchestrator.cancel()` clears undo stack and disables modules (`Scaffold`, `Nuker`, `KillAura`) it may have enabled.

---

## [4.0.1] — Voidfall Final+

### Added

- **Browser input wiring.** `MouseMixin` forwards `waswasLeftButtonClicked/Right/Middle` + cursor move to `BrowserOverlay` at the post-GLFW poll point (`Mouse#tick`). `KeyboardMixin` forwards `onKey` to the browser when cursor is over the panel, cancelling vanilla key handling. Browser is now fully interactive in-game (click links, type in fields, navigate history).
- **Esc closes the browser.** `GameMenuInterceptMixin` cancels `MinecraftClient#openGameMenu` when the browser is alive — Esc now closes the panel instead of opening the pause menu.
- **AI chat HUD overlay.** Press `;` to toggle `AiChatScreen` — in-game Screen overlay with scrolling message history (12 visible lines), text input field with blinking cursor, Enter to send, Esc/click-outside to close. Doesn't pause the game. Renders over the world without dimming.
- **AI orchestrator wired to modules.** State machine no longer jumps straight to DONE. `GATHERING` polls `InventoryManager` until resources met; `BUILDING` drives `BlueprintPlacer`; `FIGHTING` enables `KillAura` at capped power level; `MOVING` uses `PathFinder.findPath + startPathing` with coordinate parsing.
- **`BlueprintPlacer`** throttled block-placement system (1 block per 50ms), uses `PlayerController.placeBlock`, inventory-checks before placing, tracks placed/skipped counts.
- **Real schematic block data.** 3 starter structures ship with full JSON block data: `small_house` (7×6×7, ~90 blocks), `watchtower` (5×10×5), `wall` (16×5×1, 81 blocks). Loaded from `/assets/voidclient/schematics/{name}.json`.
- **Settings UI AI section.** Visuals tab now shows: Enabled toggle, Status (Connected/Disabled), State, Endpoint, Model, Schematics count, hotkey hint. Toggle routes through `AiOrchestrator.setEnabled()`.
- **27 schematic metadata entries** total (shelters, defensive, functional, storage, decoration, special). 3 have block data; 24 are metadata-only.

### Fixed

- `launcher/auth.go#requestDeviceCodeV2` — `strings.SplitN(msg, ": ", 2)[1]` could panic with index-out-of-range when `postForm` returned an error body without `": "`. Replaced with bounds-checked `strings.Index` scan that falls through cleanly.
- `launcher/auth.go#ensureFreshMC` — removed redundant `func() (string, bool) { return a.msaClientID() }()` closure; replaced with direct call.
- `launcher/ai.go#ollamaModels` — 1.2s HTTP timeout was too tight for cold Ollama (model loading); bumped to 5s.
- `launcher/ai.go#ollamaUnavailable` — replaced one-line closure with explicit early-return for readability.

---

## [4.0.0] — Voidfall Final

### Added

- **Browser overlay (MCEF 2.2.0-1.21.1).** Press `B` to open an in-game Chromium-backed browser panel (854×480 default). Powered by [MCEF (Keksuccino's fork)](https://modrinth.com/mod/mcef-keksuccino) which embeds Chromium 151 and handles the runtime download automatically. Press `X` / `Esc` / click ✕ to close. `G` cycles quality: 360p / 480p / 720p. Address bar, back/forward/close buttons, resize grip. Bookmarks: YouTube, Pollinations, GitHub, Startpage.
- **Per-module power levels (0–5).** Each module now has a configurable power level: 0=off, 1=assist, 2=semi-auto, 3=current (default), 4=strong, 5=godlike. Global default in `VoidConfig.AutomationConfig.defaultPowerLevel`. Effective level is capped at 1 on multiplayer servers when anti-detection is enabled. Persisted per-module in `config.json#modulePowerLevels`.
- **AI orchestrator (Ollama-only, off by default).** Natural-language commands via `/voidfall ai ask <message>`. State machine: IDLE → PLANNING → (GATHERING | BUILDING | FIGHTING | MOVING | IDLE_WAIT) → DONE. Action vocabulary: BUILD_STRUCTURE, GATHER_RESOURCE, PATHFIND_TO, ENGAGE_TARGET, GUARD_AREA, ASK_CLARIFY, NO_OP. Throttled to 1 action per 5 ticks on servers. 30-second timeout. Responds via injected chat messages.
- **Schematic library (30 entries).** Metadata catalog for shelters, defensive, functional, storage, decoration, and special structures (castle, mob farm, enchanting room, nether portal, etc.). Real block data ships via classpath resources.
- **STOP ALL button works in-game.** New `MinecraftClientMixin` intercepts `doAttack` and forwards to `HudOverlay.onClickStopButton`. Previously the button only worked in the HUD editor screen.
- **SettingsUI: VisualConfig controls surfaced.** Background intensity slider, starfield intensity slider, high-contrast toggle — previously existed in code but had no UI.
- **CI workflow.** `.github/workflows/build.yml` runs `./gradlew clean build` on every push/PR with Java 21 (Temurin). Uploads the built JAR and test reports as artifacts.
- **Real README.** What Voidfall is, requirements, build, install (manual + launcher), hotkeys, limitations, project structure.

### Fixed

- `VoidConfig.load()` now drops hotkey entries and per-module setting blocks whose module name no longer exists in `ModuleManager.getModuleNames()`. Prevents silent no-op hotkeys after refactors. Also drops out-of-range power-level entries.
- `VisualConfig.backgroundIntensity`, `starfieldIntensity`, and `highContrast` are now user-controllable (previously config-only, never surfaced).
- `BrowserOverlay.close()` guarantees full resource reset: browser, texture, URL, panel size — no orphan references across reopens.

### Removed

- 12 root `.md` files: `BACKLOG.md`, `DEVLOG.md`, `longtermgoal.md`, `roadmap_v4.md`, `ROADMAP_STATUS.md`, `VOIDFALL_MASTER_PLAN.md`, `PROJECT_STATE.md`, `THEME.md`, `STYLE_GUIDE.md`, `UI_REDESIGN_PLAN.md`, `TEST_RESULTS.md`, `OPENCODE.md`.
- `.agents/` (24 skills × ~100 files, ~250 KB) and `skills-lock.json`.
- `.gitignore` updated to prevent re-creation.

### Known limitations

- **YouTube premium content does not play.** YouTube Music, YouTube Originals, rented movies, and pay-per-view require Widevine L1 hardware DRM. Free YouTube works at the chosen resolution.
- **Browser requires MCEF.** Must install [MCEF 2.2.0 for 1.21.1](https://modrinth.com/mod/mcef-keksuccino) separately. On first browser open, MCEF downloads the Chromium 151 runtime (~150 MB).
- **AI assistant requires Ollama.** Off by default. Must be running at `http://localhost:11434` with a compatible model (default `qwen2.5:1.5b`).
- **God-class refactors deliberately out of scope.** ESPRenderer (955 lines), WorldUnderstanding (52 KB), AIDecisionEngine (42 KB) are working and untouched.

---

## [Unreleased] — Voidfall 4.1

### Added

- Snapshot-backed Status dashboard module counts and active-module rows.
- Profile save/load failure feedback so the UI no longer reports false success.
- Simplified the module adapter's persistence helper after the UI boundary cleanup.
- Module command suggestions for every registered module.
- Forgiving module lookup for names such as `Kill Aura`, `kill_aura`, and `killaura`.
- Clear visible-versus-active counts in the module screens and filtered module command output.
- Launcher single-instance locking with stale-lock recovery.
- SHA-256 content verification and atomic staging for the selected client jar.
- Launcher regression tests for stale same-size jars and idempotent staging.

### Fixed

- QA focus-ring check now tracks the reducer-backed `focusIndex` contract.
- A same-size stale client jar could remain in the instance mods folder.
- Module category cards hid the useful `0 active` state when nothing was enabled.

---

## [4.2.0] — OBSIDIAN HAND: Wave 5 "LANTERN" (performance + stability)

The first OBSIDIAN HAND wave targets the bugs you only notice in week two:
the race we just shipped with the GPU toggle, the unbounded LLM executor
that could pile up queries, the per-frame allocations in hot paths, and
the cross-thread reads of shared state.

### Added

- **`LLMBridge` bounded executor** with a rejection policy that cancels
  the oldest queued query when a fresh request would overflow. Queue cap
  is `MAX_PENDING = 8`; the LLM worker stays single-threaded so Ollama's
  friendly single-stream contract is preserved. A `ConcurrentLinkedDeque`
  tracks in-flight requests so the handler knows which is oldest.
- **`VoidRender` starfield projection cache.** The backdrop renders 150
  stars per frame across `StatusUI`, `SettingsUI`, `ModulesUI`, and
  `ModuleListUI`. Cached `(x, y)` per star per `(width, height)` pair;
  invalidated via the new public `invalidateStarfieldCache()` hook on
  resize. Drops 150 divisions + multiplies from the per-frame path.
- **`ModuleManager` normalized-name index.** `getModule(String)` is now
  `O(1)` via a `HashMap<String, Module>` keyed by `normalizeModuleName`.
  The previous impl did an `O(n)` linear scan and allocated a fresh
  normalized `String` per module per call — fine for `/voidfall module`
  lookups, terrible for the AI orchestrator's per-tick name resolution.
- **`NotificationManager.recentErrors` synchronization.** `ArrayDeque` is
  not thread-safe; the render thread reads `getLastErrors(int)` while the
  chat thread writes via `error(String)`. Both now share a `synchronized`
  monitor on the deque instance.

### Fixed

- **`launcher/ai.go` GPU toggle race.** `runningOllamaMu` + `runningOllamaCmd`
  + `runningOllamaPath` were three globals guarded by a single `sync.Mutex`
  read by both `applyGPUEnv` (writer of env vars) and `restartOllama`
  (writer of `cmd`). Under a concurrent GPU-mode change (UI handler + SSE
  event) we could read a stale `cmd` pointer. Replaced with a single
  `ollamaProc` struct guarded by `sync.RWMutex` plus `snapshot()`,
  `set(cmd, path)`, and `clear()` methods. Readers (RLock) and writers
  (Lock) now have non-overlapping access.

### Tests

- `LLMBridgeBoundedExecutorTest` (4) — queue cap, queue type,
  overflow-handler cancels-oldest, deque tracking.
- `VoidRenderStarfieldCacheTest` (4) — invalidate hook is public, no-op
  repeated calls, STAR_COUNT is sane.
- `ModuleNameNormalizationTest` (4) — pinning contract that the index key
  matches the matcher output.
- `launcher/ai_test.go::TestOllamaProcSnapshotRace` + `TestOllamaProcSnapshotEmpty`
  — exercises 50-way concurrent `snapshot`/`set`/`clear` to guard against
  the race coming back.

Total: 180 tests, all green (`gradlew test` + `go test ./...`).

### [4.2.0] — OBSIDIAN HAND: Wave 1 "PULSE" (visible input affordances)

The "feels good to touch" wave — every interactive surface gets a visible
affordance so players can see at a glance what does what.

### Added

- **`VoidRender.softKeycap(...)`** — a tiny rounded-rect "keycap sticker"
  with a centered glyph. Three primitives total: `softKeycap`, `softBadge`
  (status pill with accent stripe), `softHint` (subdued one-line hint).
  Unbound keycaps render `—` (U+2014 EM DASH) in TEXT_3 so they read as
  "nothing here" without looking like a bug.
- **ModuleListUI module rows** — every module row gets a `softKeycap`
  next to its name showing the bound hotkey, fetched via
  `HotkeyManager.getBoundKeyName(n)`. Passes `null` when unbound.
- **HudOverlay modules panel header** — leading "M" keycap mnemonic.
- **HudOverlay stats panel header** — leading "S" keycap mnemonic.
- **SettingsUI Controls tab** — the existing softPanel-with-text key
  legend is replaced with real `softKeycap` stickers for visual rhythm.
- **AiChatScreen input bar** — right-aligned "ENTER" keycap so the send
  action is obvious.
- **HudEditScreen** — every panel gets bottom-right corner brackets
  (drag-handle glyphs) on hover; the active panel also shows top-left
  brackets as a position anchor.
- **BrowserOverlay** — "B" keycap on the back button, "X" keycap on the
  close button (anchored at the bottom-left corner of each button).
- **NotificationManager** — long error toasts (>40 chars) get a small
  "i" keycap in the bottom-left, ready for a future tooltip wire-up.
- **Launcher status bar** — hotkey legend (`V HUD · ; AI · B BROWSER ·
  H HELP`) with keycap stickers next to each label.
- **Launcher AI panel** — `.info-tip` circles next to "BACKEND" and
  "LAYERS OFFLOAD" labels with hover tooltips describing what each does.
  CSS uses `:hover::after` + `data-tip` attribute; no JS needed.

### Tests

- `VoidRenderAffordancePrimitivesTest` (4) — pins the public/static
  contract on `softKeycap`, `softBadge`, `softHint`; verifies the unbound
  placeholder is U+2014; verifies uppercase normalization; pins the
  badge body alpha to 0x28 so the stripe stays louder.

Total: 184 tests, all green.

### [4.2.0] — OBSIDIAN HAND: Wave 7 "BEACON" (confirmation + safety)

The "don't accidentally nuke your base" wave. Destructive actions now
ask before they execute, with an auto-decline countdown for irreversible
ones, and the AI refuses to mine near a player-marked "base" waypoint.

### Added

- **`ConfirmOverlay`** — modal that intercepts all input until the user
  picks YES or NO. ESC = NO, Y/Enter = YES. The "don't ask again"
  checkbox sets a session-scoped runtime flag and a persisted
  `safety.skipConfirmations` field. Reversible actions show a regular
  panel; irreversible ones get a 5-second auto-NO countdown bar with
  WARN accent. The whole modal dims the screen behind it so it's
  obvious nothing else is clickable.
- **`SafetyConfig.requireConfirmation`** — defaults true. Combined with
  `mc.isInSingleplayer()` at click time: singleplayer runs the action
  directly (you can flip the toggle if you want), public servers always
  ask. **`SafetyConfig.skipConfirmations`** — persisted "don't ask
  again" override.
- **`VoidConfig.setRuntimeSkipConfirmations(boolean)`** + companion
  `isSkipConfirmations()` — session-scoped (not persisted) skip flag
  used by the modal's "don't ask again for this session" checkbox.
- **Destructive-module set** in `VoidCommand`: `killaura`, `autocrystal`,
  `nuker`, `packetmine`, `reach`, `velocity`, `antiknockback`, `fly`,
  `phase`. Enabling any of these on a server opens the confirm modal.

### Wired into existing commands

- `/voidfall stop` — confirms "Stop ALL modules?"
- `/voidfall preset <name>` — confirms "Apply preset 'X' (turns on
  multiple modules)?"
- `/voidfall trigger add` — **irreversible** confirms "Register trigger
  'X'? (runs automatically)"
- `/voidfall wand` — confirms "Spawn Voidfall Wand in inventory?"
- `/voidfall enable <destructive_module>` — confirms per the destructive
  set above

### AI safety

- **`AiOrchestrator.isNearBaseWaypoint(BlockPos, int)`** — true when a
  waypoint named exactly "base" (case-insensitive) is within `radius`
  blocks of the target. `MINE_BLOCK` actions now refuse with a chat
  message if the resolved target is within 32 blocks of a base waypoint,
  returning the orchestrator to IDLE rather than silently skipping.
  Moves/places still work — the guard is on MINE_BLOCK only, per the
  plan.

### Tests

- `SafetyConfigConfirmationTest` (6) — defaults pinned (requireConfirmation=true,
  skipConfirmations=false), unrelated flags untouched, toggle round-trips,
  runtime setter doesn't throw.
- `WaypointManagerBaseProximityTest` (4) — case-insensitive name match,
  non-base names don't match, 3D Euclidean distance computation within /
  outside 32-block radius, Y-only offset doesn't trigger the guard.

Total: 194 tests, all green.

### [4.2.0] — OBSIDIAN HAND: Wave 4 "FORK" (onboarding)

The "what do I click first" wave. New players no longer land on a sea of
modules with no idea where to start; returning players get a searchable
help that beats the old static F1 list.

### Added

- **`OnboardingScreen`** — 4-step guided tour shown on first launch:
  (1) Pick a module and enable it, (2) Bind a hotkey, (3) Open AI chat,
  (4) Try a build command. SKIP/ESC = dismiss; PREV/NEXT + arrow keys
  for navigation. Completion is detected by writing an empty file at
  `voidclient/.onboarded`. Fresh installs (no `config.json`) and
  upgrades (no `.onboarded`) both get the tour.
- **`HelpOverlay`** — searchable F1-replacement. Three source kinds
  ([key], [cmd], [module]) with kind-specific accent colors. Builds its
  index from `HotkeyManager.getBindings()`, a static command list, and
  `ModuleManager.getModuleNames()`. Type to filter, arrow keys / Enter to
  scroll, ESC to close. Has `setSearchQuery(String)` for `/voidfall
  help search <q>` integration.
- **`/voidfall tour`** — replays the tour. Deletes the `.onboarded`
  marker + resets the in-process one-shot gate so the screen reopens.
- **`/voidfall help search <query>`** — opens HelpOverlay with the
  query pre-filled.
- **`F1`** now opens `HelpOverlay` (was `KeybindHelpScreen`).
- **`ModuleListUI`** empty-state hint — when the current filter
  matches zero modules, show "No modules match … Try /voidfall modules
  <keyword> or browse categories."
- **Launcher WELCOME card** — appears on the home tab for first-time
  launcher users; clicking ✕ persists the dismissal in localStorage so
  it only shows once.

### Tests

- `Wave4OnboardingTest` (5) — OnboardingScreen is public + marker path
  pins filename/location, markOnboarded is idempotent, HelpOverlay is
  public with `setSearchQuery(String)`, `VoidClientMod.resetOnboardingGate`
  is public static.

Total: 199 tests, all green.

### [4.2.0] — OBSIDIAN HAND: Wave 3 "ECHO" (sound design)

The "hear what you did" wave. Sounds for module toggles, command
feedback, AI replies, LLM warmup, blueprint progress, and browser
open/close — all procedural (no asset files), all mutable per-type.

### Added

- **11 new SoundManager blips** — `playModuleOn/Off`, `playCommandSuccess/Error`,
  `playAiReply/Clarify`, `playWarmupDone`, `playBlueprintStart/Done`,
  `playBrowserOpen/Close`, `playConfirmDestructive` (low, ominous). Each
  uses existing vanilla sound events (note blocks, level-up, beacon) at
  low volume with pitch variants — no new assets, no new file formats.
  Each call is wrapped in `safePlay()` which catches `Throwable` so a
  headless unit test (where the `SoundEvents` registry can't bootstrap)
  never crashes the caller.
- **Per-type mute flags** on `SoundManager` — `muteModules`,
  `muteCommands`, `muteAi`, `muteBlueprint`, `muteBrowser` (default
  false). Each blip checks its type's flag in addition to the global
  `enabled` toggle, so players can e.g. keep module sounds but silence
  AI chatter.
- **`SoundPreferences`** — persisted at `voidclient/preferences.json`.
  Fields mirror SoundManager's volume + enabled + the 5 mute flags.
  Loaded + applied at boot in `VoidClientMod.onInitializeClient`;
  captured + saved on every SettingsUI change via
  `saveSoundPreferences()`.
- **SettingsUI "Sound" tab** (6th tab, "Sound") — master "All sound
  effects" toggle, master volume slider (drag + click), five per-type
  mute toggles, and a TEST button that plays a representative blip.
  Changes apply to the live SoundManager immediately and persist.

### Wired

- `Module.enable()/disable()` → `playModuleOn()`/`playModuleOff()`
- `VoidCommand.sendError()` → `playCommandError()` (replaces 6
  "Module not found" sendMessage call sites); `playCommandSuccess()`
  helper added for future wiring.
- `AiOrchestrator.executeCommand()` → `playAiReply()` on every
  dispatch; `ASK_CLARIFY` branch → `playAiClarify()` (distinct pitch so
  "I need more info" sounds different from "I did the thing").
- `LLMBridge.warmup()` success → `playWarmupDone()`
- `BlueprintPlacer.start()` → `playBlueprintStart()`; `tick()`
  completion → `playBlueprintDone()`
- `BrowserOverlay.open()` → `playBrowserOpen()`; `close()` →
  `playBrowserClose()`

### Tests

- `SoundPreferencesTest` (4) — defaults match SoundManager (volume 0.5,
  enabled, no mutes); Gson field names pinned (rename would silently
  break persisted saves); captureFromManager round-trips the 5 mutes;
  apply() restores full manager state.

Total: 203 tests, all green.

### [4.2.0] — OBSIDIAN HAND: Wave 2 "DRIFT" (visual identity pass)

The "colors are tribal knowledge no more" wave. A canonical palette +
a one-page spec, with zero visual change — every token maps to the
legacy value it names.

### Added

- **`VoidRender.ColorTokens`** — the canonical palette expressed with
  the full naming scheme: `TEXT_PRIMARY/SECONDARY/MUTED/DISABLED/LINK`,
  `SURFACE_1/2/3`, `OVERLAY`, `LINE_DEFAULT/STRONG/FOCUS`,
  `ACCENT_OK/WARN/ERR/INFO/BRAND`. Every value equals its legacy
  constant — this wave is documentation, not a redesign.
  - Two tokens are genuinely new: `TEXT_DISABLED` (dimmer than muted —
    "muted for hints, disabled for controls" is now enforceable) and
    `LINE_STRONG` (section dividers between LINE and LINE_FOCUS).
- **`ui/render/typography-spec.md`** — the one-page spec: full palette
  tables, the 5-style type scale (Display/Header/Body/Meta/Signal),
  alpha conventions, and the `§x` chat-code → token mapping.
- **`launcher/STYLE.md`** — launcher-side companion: CSS token tables,
  type scale, the 5 rules ("cyan is the only color", "micro is always
  uppercase 0.24em", "danger buttons outline never fill", "mono is for
  machine text", "new hex literals are a bug"), and the v4.3.0
  migration checklist.
- **Launcher CSS canonical tokens** — `--text-primary/secondary/muted`,
  `--accent-brand/-ok/-err/-warn` (+ dim) defined first in `:root`.
  Legacy `--cyan`/`--red`/`--green`/`--text`/`--dim` kept as aliases for
  one release, per the plan's `@Deprecated`-for-one-release strategy.

### Deprecated

- All 12 `COLOR_*` aliases on `VoidRender` now carry
  `@Deprecated(since = "4.2.0", forRemoval = false)` — existing callers
  compile, IDEs warn on new use, and v4.3 sweeps the stragglers.

### Tests

- `ColorTokensTest` (5) — tokens match legacy values exactly (pins
  "zero visual change"), TEXT_DISABLED dimmer-than-muted and
  LINE_STRONG stronger-than-default orderings, all 12 COLOR_* aliases
  carry @Deprecated, ColorTokens class + fields are
  public/static/final int.

Total: 208 tests, all green.

### [4.2.0] — OBSIDIAN HAND: Wave 6 "ATLAS" (documentation)

The "stop gaslighting the AI and the players" wave. The system prompt
now lists the *real* module registry (previously ~6 of 18 named
modules didn't exist), thin module descriptions are expanded from
actual `onTick()` behavior, and the docs/ directory exists.

### Fixed

- **System prompt module drift** — the prompt previously hardcoded 18
  module names from memory; several (Speed, Sprint, TriggerBot,
  AutoArmor, AutoFish) don't exist in the 28-module registry. The
  module block is now **generated from `ModuleManager.getModuleNames()`**
  so it can never drift again.
- **F1 description** — now says "searchable help overlay" (was "keybind
  help overlay"; HelpOverlay replaced KeybindHelpScreen in Wave 4).
- **Prompt missing new commands** — added `/voidfall help search`,
  `/voidfall tour`.

### Added (prompt)

- **ENGAGE_TARGET scope rule** — "ONLY for mobs the player explicitly
  names as hostile. For ambiguous targets (players, pets, villagers)
  return NO_OP with a reason instead." Pins the plan's noted drift
  where the AI might engage a hostile when the safety rule demands a
  refusal.
- **Base-waypoint guard documented** — the prompt now tells the model
  that MINE_BLOCK within 32 blocks of a "base" waypoint is refused by
  the orchestrator (Wave 7 behavior the model should know about).

### Added (module descriptions)

8 thin descriptions expanded to ≥ 1 sentence describing actual
`onTick()` behavior: Blink, Auto Totem, Goto, Fullbright V2, Phase,
Elytra Flight, No Fall, Timer, Inventory Sort.

### Added (docs)

- **`docs/keybinds.md`** — the 10 fixed keybinds (verified against
  `registerKeybinds()`), per-module hotkey persistence, in-game screen
  entry points.
- **`docs/commands.md`** — the full `/voidfall` tree with **[confirm]**
  markers on every BEACON-gated command, plus AI-chat-side sequences.
- **`docs/modules.md`** — all 28 modules across 8 categories with
  descriptions, plus the destructive-set warning for multiplayer.

Total: 208 tests, all green (doc-only wave; no new tests needed beyond
the prompt changes, which are covered by the live-generated module
list's correctness).

### [4.2.0] — OBSIDIAN HAND: Wave 8 "EMBER" (easter eggs + delight)

The last OBSIDIAN HAND wave — pure joy, singleplayer-gated per the
plan's anti-cheat risk note. On servers all four refuse with a friendly
message instead of running.

### Added

- **`/voidfall hug`** — one of three randomly-chosen ASCII hug messages,
  with a chime. Singleplayer only.
- **`/voidfall coffee`** — coffee toast + "ssssllluuuurrrppp" chat line
  + drip sound. Singleplayer only.
- **`/voidfall konami`** — toggles a session-scoped rainbow accent:
  `VoidRender.toggleSessionRainbow()` flips a static flag;
  `rainbowShift(color)` hue-rotates the accent (full cycle per 8s) via
  an HSV round-trip that preserves alpha and passes achromatic colors
  through untouched. Wired into the HUD AI badge + blueprint progress
  bar. Never persisted — relaunch returns to black. Singleplayer only.
- **`/voidfall credits`** — prints the source URL and opens it in the
  in-game browser overlay. Singleplayer only.
- **AI uncertainty flair** — `ASK_CLARIFY` responses now carry a
  yellow `[?]` marker in the chat header. (A literal 🎲 glyph needs a
  font Minecraft doesn't bundle, so the die is expressed as `[?]` —
  same signal, renderable everywhere.)
- **`requireSingleplayer(String)` gate** — shared by all four eggs;
  refuses with "the void keeps its secrets on servers" on multiplayer.

### Tests

- `Wave8EasterEggsTest` (6) — `rainbowShift` is identity when off,
  actually rotates hue + preserves alpha when on, achromatic pass-
  through, toggle round-trips, and a source-pin asserting all four egg
  commands still route through `requireSingleplayer()` and the gate
  still consults `isInSingleplayer()` (so a refactor can't silently
  drop the anti-cheat gate).

**OBSIDIAN HAND complete: 8/8 waves shipped.** Total: 214 tests, all
green (`gradlew test` + `go test ./...`).
