# Voidfall Master Plan — Product, Engineering, and Quality

Status: proposed master plan
Target: Fabric 1.21.1, Yarn 1.21.1+build.3, Java 21
Product: Voidfall Client 4.x → 5.0
Companion documents: PROJECT_STATE.md, ROADMAP_STATUS.md, roadmap_v4.md, UI_REDESIGN_PLAN.md

This plan is intentionally broader than the previous UI roadmap. It treats Voidfall
as one product with one visual language, one state model, one launcher journey, one
resource-pack pipeline, and one evidence-based quality bar.

It does not authorize or plan improvements to multiplayer cheating, anti-cheat
evasion, packet spoofing, target automation against other players, or bypass behavior.
Module work in this plan is limited to local/single-player/consensual fixture behavior,
truthful state reporting, configuration, rendering, diagnostics, performance, and tests.

## 1. North-star outcome

Voidfall should feel like a finished command deck, not a collection of screens and
modules:

- The first impression is a black void with bright ivory stars falling into an event
  horizon.
- The central action is always obvious: ENTER THE VOID / OPEN CONSOLE.
- The launcher, in-game console, HUD, settings, and pack feel like one product.
- The default gameplay HUD is quiet; power features are opt-in and composable.
- Every module has a truthful lifecycle state, settings schema, diagnostics, and a
  bounded test strategy.
- The code is modular enough that a UI change does not require editing a god class.
- Every important claim is backed by a test, screenshot, measurement, or manual gate.

## 2. Current baseline

The repository currently has:

- Fabric 1.21.1 with Java 21 and Loom 1.10.x.
- A substantial module registry spread across combat, mining, farming, building,
  travel, storage, safety, utility, visual, social, AI, and core packages.
- A Java UI system centered around VoidUI, HudOverlay, ModuleListUI, SettingsUI,
  VoidRender, VoidBackdrop, and VoidWidgets.
- A Go launcher with embedded UI and account/instance/launch concerns.
- A generated Voidfall resource pack with fonts, panorama faces, GUI widgets, HUD
  textures, items, ores, and glint assets.
- Existing unit/regression coverage and a module registry integrity test.
- Existing live-only gates that still need an actual client run: visual screenshots,
  Spark/frame-time measurements, game session checks, and launcher manual acceptance.

Known structural problems:

- UI classes contain rendering, state access, navigation, and action dispatch together.
- VoidClientMod is an initialization and event-routing hub.
- VoidCommand is a command parser and operational action hub.
- Theme documentation and legacy helpers can drift from the current visual tokens.
- The default HUD is information-rich but not sufficiently prioritized.
- Resource-pack generation is useful but needs explicit versioned visual acceptance.
- The current roadmap has completed, pending, and unsafe capability work interleaved.

## 3. Workstream map

All work belongs to one of these tracks:

| Track | Owns | Primary evidence |
|---|---|---|
| Product | user journeys, information architecture, defaults | acceptance walkthrough |
| Visual system | palette, typography, geometry, motion, sound | screenshot set |
| In-game UI | console, module workspace, settings, HUD | UI state tests + screenshots |
| Resource pack | fonts, panoramas, widgets, GUI, textures, metadata | pack validator + clean reload |
| Launcher | instances, readiness, account state, launch/recovery | Go tests + manual matrix |
| Module platform | descriptors, lifecycle, settings, diagnostics | registry/schema tests |
| Local behavior | single-player and fixture-safe behavior | focused unit/integration tests |
| Performance | frame time, allocations, load time, memory | measurements and thresholds |
| Reliability | crashes, persistence, recovery, safe shutdown | failure-injection tests |
| Release | versioning, artifacts, changelog, CI | reproducible build |

No feature is complete until its owning track and evidence are identified.

## 4. Phase 0 — project control and evidence reset

Goal: make the project readable before adding more features.

Deliverables:

- Mark every roadmap item as COMPLETE, OPEN, BLOCKED, DEFERRED, or OUT OF SCOPE.
- Create a single backlog with owner, dependency, risk, and acceptance evidence.
- Separate generated files, local runtime files, build output, and source changes.
- Record the exact current build, test count, pack version, and launcher test result.
- Add a change journal entry for the redesign pass.
- Freeze unsafe capability expansion while architecture and quality work proceeds.

Gate:

- A new operator can identify what is real, what is scaffolded, and what still needs
  a live client in under ten minutes.
- No roadmap item says DONE without a reproducible command or explicit manual gate.

## 5. Phase 1 — product architecture

### 5.1 State and intent boundary

Introduce a UI-facing application layer:

    presentation/
      screens/
      components/
      hud/
      theme/

    application/
      UiStateStore
      UiIntent
      ModuleFacade
      ProfileService
      DiagnosticsService
      LauncherBridge

    domain/
      ModuleDescriptor
      ModuleSnapshot
      ModuleSettingSchema
      WidgetDefinition
      ProfileSummary
      ThemeSnapshot

    adapters/
      minecraft/
      launcher/
      filesystem/

The presentation layer consumes immutable snapshots. It emits typed intents such as
OPEN_SCREEN, SELECT_MODULE, SET_SETTING, SAVE_PROFILE, RESET_LAYOUT, and SHOW_LOG.
It does not reach directly into Minecraft entities, module internals, or mutable config
maps.

### 5.2 Module contract

Every module must expose:

- stable id;
- display name and category;
- description and capability summary;
- lifecycle state;
- settings schema;
- default settings;
- dependency and conflict metadata;
- diagnostic hooks;
- last transition and error summary;
- local test fixture requirements;
- whether it is available in menu, gameplay, or diagnostics contexts.

Required lifecycle states:

    DISABLED → ENABLING → READY → RUNNING
    RUNNING → PAUSED → RUNNING
    RUNNING → DISABLING → DISABLED
    any state → ERROR → DISABLED

Invalid transitions must be rejected and reported. Loading a class is not evidence
that the module is functional.

### 5.3 Boundary rules

- Minecraft/Fabric APIs stay in adapters or runtime-facing modules.
- UI screens never own global singletons when a facade can be injected.
- Persistence uses versioned schemas and atomic writes.
- Event names are finite, documented, and observable.
- Cross-package access goes through interfaces or explicit facades.
- New code must not increase god-class responsibility.
- Every new background task has an owner, shutdown path, and thread contract.

Gate:

- One migrated screen, one migrated module descriptor, and one persisted profile pass
  through the new boundary without direct manager access from presentation code.

## 6. Phase 2 — Voidfall visual system

### 6.1 Identity

The visual identity is:

    VOID / GRAPHITE / IVORY / SIGNAL

- Void: near-black depth and event-horizon fade.
- Graphite: neutral layered surfaces.
- Ivory: primary text, hero marks, focus, and stars.
- Signal cyan: selected state, instrumentation, and rare emphasis.
- Green, amber, and red are semantic status colors only.

Rules:

- Cyan is not the background of every button.
- White stars must read as white.
- Dark surfaces remain neutral, not generic navy.
- Every text role has a contrast target and a scale.
- Every animated effect has a reason, duration, and reduced-motion result.

### 6.2 Components

Build and standardize:

- Panel;
- Button;
- Primary action;
- Toggle;
- Slider;
- Select/dropdown;
- Module row;
- Inspector panel;
- Chip;
- Section header;
- Tooltip;
- Modal;
- Toast/notification;
- Progress/stat bar;
- Empty/error/loading states;
- Focus ring;
- HUD widget frame.

Each component must define idle, hover, focus, pressed, disabled, loading, success,
warning, error, dirty, entering, exiting, interrupted, and reduced-motion behavior
where applicable.

### 6.3 Motion

Use named tokens:

- instant acknowledgement;
- control response;
- standard panel transition;
- emphasis reveal;
- ambient starfall.

Ambient motion is limited. Use one strong entrance and a small number of meaningful
micro-interactions per surface. Effects must be interruptible and end in a stable
state. Reduced motion renders the final state without ornamental movement.

Gate:

- Component playground screenshots pass at 854x480, 1280x720, 1920x1080, and a high
  GUI scale.
- Focus order, escape behavior, long labels, missing data, and reduced motion pass.

## 7. Phase 3 — in-game console and navigation

### 7.1 Main console

Create a stable three-zone composition:

    left: navigation and saved views
    center: Voidfall identity, status, and primary action
    right: session, selected item, and inspector context

Requirements:

- Centered ENTER THE VOID / OPEN CONSOLE action.
- No corner-only entry point.
- Clear current profile and connection state.
- Recent activity kept short and dismissible.
- Keyboard-first navigation with visible focus.
- Escape/back always returns predictably.
- Quick actions are secondary to the primary action.
- The starfall/event-horizon backdrop responds to screen state.

### 7.2 Module workspace

Requirements:

- Category rail with counts.
- Search with match emphasis.
- Filters for availability, active state, favorites, and errors.
- Compact list rows as the default density.
- Right-side inspector for settings and diagnostics.
- Dependency/conflict/unavailable states.
- Dirty-state banner with apply/revert/reset.
- Saved views and profile association.
- Empty, loading, error, and stale-data states.

### 7.3 Settings and profiles

Requirements:

- Typed controls generated from setting schemas.
- Clear default/reset behavior.
- Per-profile save and revert.
- Versioned profile migration.
- Import/export with validation and human-readable errors.
- No silent coercion of invalid values.
- Unsaved changes survive navigation warnings correctly.

### 7.4 HUD

Default preset:

- active-module rail;
- compact session/connection strip;
- one notification stack;
- context information only when relevant.

Opt-in presets:

- Minimal;
- Session;
- Builder;
- Diagnostics;
- Custom.

HUD editing must support safe-area clamping, snap guides, reorder, pin, opacity,
reset, save, and restore after a malformed layout.

Gate:

- New users can locate the primary action and module workspace without scanning
  corners.
- Default gameplay view is readable at a glance.
- Every HUD preset can be reset without deleting unrelated settings.

## 8. Phase 4 — resource-pack program

### 8.1 Pack responsibilities

Keep code-native layout and text in Java. Use the pack for:

- pack icon;
- panorama/hero atmosphere;
- bundled UI and display fonts;
- vanilla widget surfaces;
- HUD icons and bars;
- item and block identity accents;
- glint and environment treatments;
- optional sound cues.

### 8.2 Visual direction

The pack must reinforce:

- black lower event horizon;
- directional ivory-white falling stars;
- graphite GUI surfaces;
- sparse signal-cyan edges;
- readable icons at 16px;
- high-contrast focus/selection;
- no muddy single-image background pretending to be animation.

### 8.3 Generator and versioning

- Keep gen_pack_assets.py as the deterministic source.
- Every visual pass increments pack version deliberately.
- Preserve prior outputs with versioned artifacts until acceptance.
- Keep pack.mcmeta at pack_format 34 for 1.21.1.
- Stamp pack version into metadata and ZIP output.
- Include a manifest of generated files and source token version.
- Do not hand-edit generated PNG output without updating the forge.

### 8.4 Pack QA

Validate:

- JSON syntax;
- model/font/sound references;
- matching PNG metadata;
- all required fonts present;
- pack icon readability at 64px and thumbnail scale;
- six panorama faces;
- widget normal/highlighted/disabled states;
- GUI container surfaces;
- HUD icon alignment;
- clean resource reload;
- fallback behavior when optional fonts are unavailable;
- exported ZIP paths use forward slashes.

Gate:

- Python pack regression passes.
- The bundled resource-pack validator passes in an environment with Bash.
- A clean Minecraft profile loads the ZIP with no missing-texture or font errors.
- The pack remains readable with reduced visual effects.

## 9. Phase 5 — launcher program

### 9.1 Primary journey

1. Select instance/profile.
2. Check version, loader, Java, and mod-pack readiness.
3. Show account/offline status.
4. Show missing or stale dependencies.
5. Launch with one dominant action.
6. Expose progress, cancellation, failure, and recovery.
7. Keep logs available without making them the main page.

### 9.2 Launcher architecture

Separate:

- UI state and navigation;
- instance discovery;
- manifest/download resolution;
- account/auth state;
- process lifecycle;
- filesystem persistence;
- logs and diagnostics.

All downloads use staged files, checksum verification, atomic replacement, and a
recoverable backup. All child processes have ownership, cancellation, timeout, and
cleanup behavior.

### 9.3 Launcher quality

Test:

- no account;
- offline mode;
- expired/invalid account state;
- missing Java;
- missing dependency;
- corrupted download;
- cancelled download;
- failed launch;
- crashed client;
- relaunch after crash;
- duplicate launcher prevention;
- stale PID recovery;
- log copy/save;
- isolated instance paths;
- no token logging.

Gate:

- Go unit tests pass.
- Manual launch/recovery matrix passes.
- No browser or child process is left behind unexpectedly.

## 10. Phase 6 — module platform and local behavior

This phase is about correctness and observability, not competitive advantage.

### 10.1 Core

Prioritize:

- lifecycle state machine;
- hotkey routing;
- command parsing and suggestions;
- config/profile persistence;
- notification delivery;
- scheduler/task ownership;
- error recovery and circuit breakers;
- world/session lifecycle;
- clean shutdown.

Tests:

- transition table;
- invalid transition rejection;
- save/reload round trip;
- malformed config recovery;
- command normalization;
- duplicate registration;
- task cancellation;
- crash recovery;
- shutdown idempotence.

### 10.2 Visual and HUD modules

Prioritize:

- render-state snapshots;
- distance/frustum culling;
- pooled transient data;
- safe rendering when world/player is unavailable;
- overlay z-order;
- reduced-motion and reduced-particle behavior;
- no per-frame collection growth.

Tests:

- empty world;
- missing player;
- unloaded chunk;
- maximum configured entity count;
- disabled renderer;
- reduced-effects mode;
- frame-time and allocation sampling.

### 10.3 Mining, farming, building, travel, and storage

Prioritize local fixture correctness:

- target discovery;
- inventory preconditions;
- path/goal state;
- block and entity interaction preconditions;
- progress and completion;
- interruption and resume;
- full inventory;
- missing tool/material;
- unloaded or changed world;
- safe cancellation;
- persistence of progress where supported.

Each category gets a disposable local fixture world and deterministic seed. Tests must
assert observable outcomes such as state transition, inventory delta, block delta,
notification, or safe stop.

### 10.4 Safety and recovery

Prioritize:

- fall/damage calculation;
- emergency stop;
- auto-disable on missing player/world;
- error isolation per module;
- restore/rollback of client-side state;
- explicit confirmation for destructive local actions.

### 10.5 Combat/social/multiplayer-facing code boundary

Permitted plan scope:

- settings schemas;
- truthful enabled/disabled/pending/error states;
- local dummy or replay fixture integration;
- rendering and notification behavior;
- clean stop and recovery;
- no-target/no-world handling;
- diagnostics and log clarity.

Out of scope:

- improving attacks against real players;
- bypassing or evading anti-cheat;
- packet manipulation to gain an advantage;
- stealth or humanization designed to defeat detection;
- testing on third-party servers.

Gate:

- Every registered module has a descriptor, lifecycle test, settings test, and
  category-appropriate local fixture or an explicit NOT_TESTABLE reason.

## 11. Phase 7 — testing strategy

### 11.1 Fast tests

Run on every source change:

- JUnit unit tests;
- registry integrity;
- descriptor/schema validation;
- config/profile round trips;
- command parsing;
- launcher Go tests;
- pack JSON and reference validation;
- static architectural checks.

### 11.2 Minecraft integration tests

Use a dedicated disposable local environment for:

- Fabric client bootstrap;
- screen open/close;
- resource reload;
- HUD and renderer hooks;
- module lifecycle with a local world;
- fixture interactions;
- clean disconnect and shutdown.

Do not use a public server as a test fixture.

### 11.3 UI test matrix

For every screen:

- first open;
- repeated open;
- resize/re-scale;
- mouse hover and press;
- keyboard focus and activation;
- escape/back;
- long labels;
- empty data;
- missing dependency;
- error state;
- reduced motion;
- reduced particles;
- high-density module list;
- malformed saved state.

### 11.4 Screenshot and visual regression

Capture:

- main console;
- module workspace;
- inspector/settings;
- minimal HUD;
- diagnostics HUD;
- launcher landing;
- launcher readiness;
- launcher failure/log drawer;
- clean pack title screen;
- pack GUI and HUD examples.

Each capture records resolution, GUI scale, pack version, code build, and visual
settings. Compare layout geometry, contrast, missing assets, clipping, and visual
hierarchy. Do not rely only on pixel-perfect comparison where text rasterization
varies.

### 11.5 Performance matrix

Measure:

- client startup;
- screen open latency;
- render frame time;
- backdrop frame time;
- HUD frame time;
- allocations in repeated render;
- launcher launch latency;
- memory after 10 minutes;
- pack reload duration.

Target budgets:

- no new per-frame allocation in ambient render paths;
- no visible stutter on the supported baseline machine;
- UI animation remains responsive under a large module list;
- diagnostics can be disabled with near-zero overhead;
- failures degrade to a static/quiet state instead of crashing.

## 12. Phase 8 — concurrency, security, and reliability

### Concurrency

- Main-thread-only Minecraft access.
- Explicit executor ownership for launcher/network/AI tasks.
- Bounded queues and timeouts.
- Cancellation propagated from UI to task.
- No background task captures dead client/world references.
- Shutdown joins or cancels owned tasks.
- Immutable snapshots cross thread boundaries.
- Tests cover double-submit, cancellation, timeout, and shutdown races.

### Security

- Never hardcode tokens.
- Never log access tokens, session data, or full auth responses.
- Validate downloaded artifacts before activation.
- Restrict launcher paths to intended instance roots.
- Treat external model/launcher responses as untrusted input.
- Keep local fixture networking explicitly localhost-only.
- Separate optional integrations from core startup.
- Fail closed when a configuration is malformed or a dependency is untrusted.

### Reliability

- Render faults use the existing safe fallback screen.
- One module error must not disable unrelated modules.
- Config writes are atomic and recoverable.
- Pack generation is deterministic.
- Launcher process ownership is recoverable after crash.
- All user-visible failures explain the next action.

## 13. Phase 9 — documentation and release

Required documents:

- current project state;
- active backlog;
- visual system;
- module contract;
- local fixture setup;
- testing matrix;
- launcher operations;
- release checklist;
- changelog;
- known limitations.

Release sequence:

1. Freeze feature changes.
2. Run source tests.
3. Run launcher tests.
4. Run pack validation and build ZIP.
5. Run Fabric build and inspect JAR contents.
6. Run local integration checks.
7. Capture visual gates.
8. Review generated/unrelated worktree changes.
9. Update changelog and version.
10. Produce checksummed artifacts.
11. Publish only after all required gates pass.

Versioning:

- patch: fixes and asset corrections;
- minor: coherent feature or visual pass;
- major: breaking config/schema/loader change;
- Minecraft target changes require explicit compatibility work.

## 14. Risk register

| Area | Risk | Level | Control |
|---|---|---:|---|
| Scope | Everything becomes an endless rewrite | High | Phase gates, one backlog, explicit deferred list |
| UI migration | Screen refactor regresses navigation | High | Migrate one screen behind a facade; screenshot gates |
| Visual identity | Legacy cyan helpers reintroduce old look | Medium | Semantic token audit and component playground |
| Starfall | Effects cost frame time or allocate | High | Pooling, deterministic tables, static fallback, measurement |
| HUD reduction | Useful information disappears | Medium | Presets, diagnostics mode, reversible defaults |
| Pack generation | Dev assets differ from exported ZIP | High | Deterministic forge, manifest, clean reload |
| Fonts | Metrics clip labels at GUI scales | Medium | Long-label fixtures and scale screenshots |
| Launcher | Process/download failure leaves broken state | High | Staging, checksums, atomic replacement, recovery tests |
| Persistence | Profile/config migration loses user settings | High | Versioned schema, backup, round-trip tests |
| Concurrency | Background task touches dead Minecraft state | High | Snapshot boundary, ownership, cancellation tests |
| Module truth | Loaded class is mistaken for working feature | High | Descriptor + lifecycle + observable fixture evidence |
| Testing | Public-server tests produce misleading or unsafe results | High | Local disposable fixtures only |
| Worktree | Generated/build artifacts obscure source changes | Medium | Scoped diff review and generated-file policy |
| Model choice | Time lost switching models without evidence | Low | Keep current model; compare output against measurable tasks |
| Release | Unverified asset or jar is published | High | Release checklist and checksums |

## 15. Definition of done

Voidfall 5.0 is ready only when:

- the product has one coherent visual identity;
- the main action is centered and unmistakable;
- white stars visibly fall into a black event horizon;
- the resource pack is complete, versioned, deterministic, and clean-reloadable;
- the launcher has a single reliable launch journey and recoverable failures;
- UI presentation consumes snapshots instead of reaching into mutable internals;
- modules expose truthful descriptors, states, settings, and diagnostics;
- every registered module has a local test classification;
- default HUD is minimal and opt-in presets are reversible;
- tests cover component states, persistence, lifecycle, launcher failures, and pack refs;
- performance budgets are measured rather than assumed;
- security and concurrency boundaries are documented;
- release artifacts are reproducible and accompanied by evidence.

## 16. Execution order

1. Reconcile roadmap/status/backlog documents.
2. Lock the module descriptor and UI snapshot contracts.
3. Finish the semantic visual token/component foundation.
4. Complete the centered console and minimal HUD.
5. Migrate one module workspace flow to the new facade.
6. Finish and validate the resource-pack forge.
7. Harden launcher readiness, failure, and recovery states.
8. Add category-by-category local fixture tests.
9. Run screenshot, performance, concurrency, and clean-reload gates.
10. Refactor remaining monoliths only after the first vertical slice is proven.
11. Freeze, package, document, and release.

The first vertical slice is:

    launcher readiness
      → in-game console
      → module workspace
      → one descriptor-backed module
      → saved profile
      → minimal HUD
      → pack reload
      → screenshot + test evidence

If that slice feels polished and survives failure cases, repeat the pattern across the
remaining categories. Do not attempt to rewrite every screen and every module at once.

