# Voidfall UI / Client Experience Redesign

Status: direction approved for implementation planning
Target: Fabric 1.21.1, Java 21, Voidfall Client 4.0.x
Scope: in-game UI, HUD, launcher, resource-pack presentation, visual architecture, and QA

This is a full product-surface redesign, not a recolor. The quality target is a
coherent client experience with the finish, consistency, and interaction discipline
expected from a premium Minecraft client.

The redesign does not change combat, targeting, reach, movement, or multiplayer
advantage behavior. Module-facing work here is limited to discoverability, state
presentation, configuration safety, local diagnostics, and testability.

## 1. Design thesis

Voidfall should feel like a command deck suspended over an event horizon:

- The primary visual is a black void with bright white stars falling downward into it.
- The main action lives in the middle column as a large, unmistakable ENTER THE VOID
  / OPEN CONSOLE button.
- The UI is graphite and ivory first. Cyan is a restrained instrument accent, not the
  identity of every surface.
- Motion communicates state and hierarchy. It must never turn the screen into noise.
- Every surface shares the same geometry, typography, spacing, sounds, focus behavior,
  and state vocabulary.

The current direction is usable as a code foundation, but not as the final visual
model. Terra is not present anywhere in this repository, so there is no project-grounded
reason to switch models for this work. Keep the current model unless a specific Terra
variant is available to the user and demonstrates a measurable improvement on the
design-system, architecture, and screenshot-gate tasks. The quality gain should come
from a locked design system and repeatable visual QA, not from assuming a model name
will solve the product direction.

## 2. Current-state findings

The audit found a strong amount of existing work, but the product surface is fragmented:

- THEME.md and VoidTheme make cyan the only real accent, which creates the cyan/white
  imbalance the redesign is meant to correct.
- VoidUI, HudOverlay, ModuleListUI, SettingsUI, and VoidRender contain too much
  screen-specific drawing and state logic in large classes.
- VoidClientMod is an initializer/event hub with too many service responsibilities.
- VoidCommand mixes command parsing, UI actions, and operational behavior.
- The default HUD exposes too many information streams at once.
- The launcher has too many equal-weight navigation destinations and needs one clear
  launch path.
- The resource pack contains useful assets, fonts, GUI work, and panorama files, but the
  bright-white starfall identity is not yet a real centerpiece.
- Existing gate screenshots are useful as evidence of the pipeline, but are not a
  finished visual target.

## 3. Non-negotiable visual system

### Palette

Use semantic tokens rather than hard-coded colors in individual screens.

| Token family | Direction | Purpose |
|---|---|---|
| Void | #020204 to #08090C | background and event-horizon depth |
| Graphite | #101217 to #1B1E25 | panels, cards, launcher surfaces |
| Ivory | #F5F7FA to #FFFFFF | primary text, marks, stars, focus |
| Ash | #A4AAB5 to #626873 | secondary text and metadata |
| Signal cyan | restrained #63E6E2 | selection, links, active instrumentation |
| Positive | muted green | completed/safe/ready state only |
| Warning | amber | attention and pending state only |
| Critical | red | destructive/error state only |

Rules:

- White is allowed to be the hero accent.
- Cyan may highlight a control, edge, graph, or selected state, but must not fill every
  border and label.
- Status colors are semantic and must not be used decoratively.
- Black surfaces stay neutral; do not drift into generic navy gradients.
- Contrast, focus visibility, and reduced motion are part of the design system, not a
  later accessibility pass.

### Geometry

- Use a compact 4px base spacing rhythm with 8/12/16/24/32px landmarks.
- Use sharp or lightly chamfered panels, not rounded SaaS cards.
- Reserve corner brackets and hairlines for hierarchy, not every element.
- Use one primary panel elevation and one raised/inspector elevation.
- Give the central action intentional negative space so it reads at a glance.

### Typography

- Display face: the existing technical display direction may remain if it is legible at
  actual Minecraft GUI scales.
- Body face: use a clean, highly legible sans or Minecraft-compatible UI face.
- Metadata: monospaced or compact technical face, never at the expense of readability.
- Establish a fixed type scale: display, title, section, body, label, metadata.
- No all-caps text for long descriptions; use it only for short navigation labels.

### Iconography

- Use one coherent icon grammar with consistent stroke weight and bounding box.
- Never use emoji as UI icons.
- Every icon button needs a tooltip, visible hover/focus state, and accessible label.
- Icons indicate category or action; color indicates state. Do not make color carry both
  meanings at once.

## 4. Product architecture target

The UI should consume immutable snapshots and emit typed intents. It should not reach
through every screen directly into ModuleManager, Minecraft entities, or mutable
configuration objects.

    presentation/
      screens/       VoidConsoleScreen, ModuleWorkspaceScreen, SettingsScreen
      components/    Button, Panel, Tabs, SearchField, ModuleRow, Inspector
      hud/           ActiveRail, TelemetryStrip, NotificationStack, WidgetLayer
      theme/         ThemeTokens, Typography, MotionTokens, IconRegistry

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

    adapters/minecraft/
      DrawContextAdapter
      InputAdapter
      FabricScreenHooks
      ModuleManagerAdapter
      ResourcePackAdapter

Recommended patterns:

- Adapter around Minecraft/Fabric APIs so presentation code is testable without a live
  client.
- Strategy for selectable HUD layouts, background renderers, and launcher profiles.
- Observer/event stream for state changes, with a small documented event vocabulary.
- Builder or schema objects for module settings rather than positional constructor or
  boolean-flag growth.
- Composition over inheritance for panels and widgets.
- No new singleton state unless it is truly process-wide and has a test seam.

The first refactoring boundary should be the UI, not a wholesale rewrite of every
module. Introduce a snapshot/facade layer, migrate one screen, then use it as the
template for the rest.

## 5. Redesigned information architecture

### In-game console

The opening surface becomes a three-zone command deck:

    ┌────────────────────┬────────────────────────────────┬────────────────────┐
    │ navigation         │ central action / current view  │ session + inspector │
    │                    │                                │                    │
    │ Overview           │ VOIDFALL                       │ connection          │
    │ Modules            │ status narrative               │ selected module     │
    │ Profiles           │ ENTER THE VOID                 │ settings / detail   │
    │ HUD                │ recent activity                │                    │
    │ Diagnostics        │                                │                    │
    │ Settings           │                                │                    │
    └────────────────────┴────────────────────────────────┴────────────────────┘

The central opening button is the primary interaction and belongs in the middle
column. The top-right area may contain compact connection/profile status, but it is
not the UI-opening mechanism.

### Module workspace

- Left rail: category and saved views.
- Center: searchable, filterable module list with compact rows by default.
- Right inspector: selected module description, settings, dependencies, conflicts,
  last state transition, and reset/apply controls.
- Bottom command strip: keyboard hints, save status, and reversible actions.
- Module rows expose clear inactive, active, pending, unavailable, conflict, and error
  states. They do not imply that a module is functional merely because it loaded.

### Default HUD

The default should be calm:

- active-module rail;
- small connection/session telemetry strip;
- one notification stack with expiry and history;
- context-sensitive target/world information only when explicitly enabled.

Everything else becomes an opt-in HUD widget or preset. Provide Minimal, Session,
Builder, Diagnostics, and Custom layouts.

## 6. Starfall visual engine

This is the identity feature that is currently missing.

### Layers

1. Deep black void gradient with a subtle vignette.
2. Sparse, bright-white distant stars with low movement.
3. Mid-depth stars with parallax and controlled fall speed.
4. A small number of foreground streaks with short-lived bloom.
5. A lower event-horizon band that receives the falling light.
6. Very restrained graphite grid or coordinate marks, only where they support depth.

### Behavior

- Stars fall from the upper field toward the event horizon; they must not merely drift
  sideways as generic particles.
- Use deterministic seeded motion and object pooling. Do not allocate per frame.
- Tie intensity to screen state: calm on menus, focused on opening, quiet in settings,
  nearly absent in gameplay HUD.
- Pause or reduce animation when the screen is unfocused or reduced-motion is enabled.
- Keep a static fallback frame for low-performance machines and screenshot gates.
- Use a small set of deliberate events: opening sweep, selection glint, save confirmation,
  error fracture, and return-to-void collapse.

## 7. Micro-interaction contract

The goal is a complete state matrix, not random motion everywhere. Every interactive
component must define its behavior for the following states where applicable:

- idle;
- hover;
- keyboard focus;
- pressed/held;
- disabled;
- loading;
- success;
- warning;
- error;
- dirty/unsaved;
- entering;
- exiting;
- interrupted;
- reduced-motion.

Required interactions include:

- Buttons: hover lift, focus ring, press compression, disabled explanation, loading lock,
  success acknowledgment, error recovery.
- Toggles: keyboard activation, optimistic preview, pending state, revert on failure,
  dependency explanation, conflict explanation.
- Panels: enter/exit, expand/collapse, inspector pinning, reset confirmation, unsaved
  change warning, error boundary state.
- Module rows: active transition, pending transition, dependency badge, conflict badge,
  search match emphasis, favorite/pin, context menu, tooltip delay, keyboard navigation.
- Navigation: route transition, back behavior, selection persistence, first-focus target,
  escape behavior, deep-link restoration.
- HUD widgets: show/hide, pin/unpin, reorder, snap guides, safe-area clamping, overflow
  behavior, opacity setting, reset layout, custom preset save.
- Launcher: instance selection, account state, offline state, launch preparation,
  launch progress, cancellation, crash recovery, log drawer, update notice.
- Resource-pack settings: pack detected, missing asset, fallback font, reload pending,
  reload success, reload failure.

Motion tokens should be named and shared: instant acknowledgement, short control,
standard panel, emphasis reveal, and long ambient. All transitions must be interruptible
and must end in a stable state.

## 8. Launcher redesign

The launcher is the product's first impression and should share the exact same visual
language as the in-game console.

Primary flow:

1. Select instance/profile.
2. Verify account or offline mode state.
3. Review version/mod-pack readiness.
4. Press one dominant DESCEND / LAUNCH action.
5. Show progress, cancellation, and recovery without hiding logs.

Secondary features belong in drawers or secondary routes: account, AI, settings, and
logs. Logs should be a searchable drawer with copy/save actions and clear severity
labels, not a competing primary navigation destination.

The launcher must share palette tokens, typography, button states, starfall backdrop,
sound cues, and status semantics with the Minecraft UI.

## 9. Resource-pack and raster-asset direction

The code-native UI remains the source of truth for layout and text. Raster assets are
reserved for:

- a readable square pack icon;
- panorama/hero art and event-horizon backdrop layers;
- texture concepts that will be manually cleaned and downscaled;
- release/presentation art.

Asset rules:

- Generate concept art first, then manually clean and integrate it.
- Keep exact UI copy out of generated images when it will be rendered by code.
- Validate every asset at its actual target size, especially the pack icon and GUI sprites.
- Preserve existing assets with versioned names until the replacement passes visual QA.
- Keep pack.mcmeta aligned with the actual Minecraft 1.21.1 target.
- Validate fonts, panorama ordering, GUI sprites, and fallback behavior in a clean pack
  load and a resource reload.

The starfield should be implemented as a layered renderer/resource treatment, not as a
single muddy panorama that cannot respond to state.

## 10. Implementation phases and gates

### Phase 0 — Freeze and inventory

Deliverables:

- component/screen inventory;
- token inventory and hard-coded color report;
- default HUD widget inventory;
- launcher route inventory;
- resource-pack asset manifest;
- screenshot baseline at representative GUI scales.

Gate: no component is redesigned without an owner, state model, and screenshot target.

### Phase 1 — Foundation tokens

Deliverables:

- semantic palette and typography tokens;
- spacing, geometry, icon, sound, and motion tokens;
- theme validation helpers;
- dark/contrast/reduced-motion settings;
- a tiny component playground or debug screen.

Gate: buttons, panels, labels, tabs, toggles, and tooltips render consistently in the
playground at multiple GUI scales.

### Phase 2 — Starfall renderer

Deliverables:

- pooled deterministic star layers;
- event-horizon receiver;
- state-driven intensity;
- static/reduced-motion fallback;
- performance counters for render cost and allocations.

Gate: no visible stutter, no per-frame allocation growth, and a stable screenshot mode.

### Phase 3 — Main Voidfall console

Deliverables:

- three-zone layout;
- central ENTER THE VOID action;
- keyboard/controller-safe focus order;
- session/profile/status summary;
- quick actions reduced to a clear hierarchy;
- escape/back behavior and sound feedback.

Gate: a new user can identify the primary action, current status, and module entry point
without searching the corners of the screen.

### Phase 4 — Module workspace

Deliverables:

- module facade and immutable snapshots;
- category rail, search, filters, favorites, and saved views;
- inspector with typed settings and dirty-state handling;
- dependency/conflict/unavailable states;
- reusable module row/card components.

Gate: all registered modules can be represented without a screen-specific special case;
module state is truthful and testable without a live multiplayer server.

### Phase 5 — HUD reduction and presets

Deliverables:

- minimal default HUD;
- widget registry and layout snapshots;
- preset editor with safe-area constraints;
- reorder/pin/opacity/reset interactions;
- diagnostics HUD as an explicit opt-in preset.

Gate: default gameplay view is readable and calm; diagnostics remain available without
reintroducing permanent clutter.

### Phase 6 — Launcher convergence

Deliverables:

- shared tokens and starfall backdrop;
- one primary launch journey;
- instance/account/readiness cards;
- progress/cancel/recovery states;
- searchable log drawer;
- offline and missing-dependency messaging.

Gate: launch success and every failure path have visible, actionable states.

### Phase 7 — Resource-pack finish

Deliverables:

- pack icon variants and final size validation;
- panorama/hero treatment;
- GUI sprite cleanup;
- font metrics and fallback checks;
- sound cue mapping;
- clean-pack installation/reload checklist.

Gate: no placeholder asset remains in a user-facing path, and the pack identity reads at
thumbnail, menu, and in-game scales.

### Phase 8 — Architecture migration

Deliverables:

- migrate screens from direct manager access to the UI facade;
- extract rendering primitives from monoliths;
- split initialization from runtime event routing;
- isolate command parsing from action dispatch;
- remove duplicated tokens and duplicated animation math.

Gate: each screen has a bounded responsibility, a test seam, and a documented input /
output contract.

### Phase 9 — Quality and release gates

Deliverables:

- component state tests;
- UI facade and snapshot tests;
- module registry/presentation coverage;
- Fabric client smoke test;
- resource-pack validator;
- launcher unit/integration tests;
- screenshot comparison set;
- performance and reduced-motion checks;
- changelog/versioned release artifact.

Gate: build, tests, pack validation, screenshot review, and manual acceptance all pass.

## 11. Testing matrix

Testing should prove presentation and integration behavior, not only that a class can be
constructed.

### Every UI component

- render at minimum and maximum supported GUI scale;
- hover, focus, press, disabled, loading, success, warning, and error states;
- keyboard navigation and escape/back behavior;
- reduced-motion rendering;
- long labels, empty state, overflow, and missing data;
- no unexpected allocations in repeated render paths where measurable.

### Every module descriptor

- appears in the correct category;
- has a stable display name and description;
- exposes settings schema without positional assumptions;
- reports inactive/active/pending/unavailable/error truthfully;
- preserves settings through save/reload;
- reports dependencies/conflicts;
- can be searched, filtered, favorited, and reset;
- has a local diagnostic path that does not require a public server.

### Screens and flows

- open/close from the intended central action/keybind;
- route transition and back-stack behavior;
- profile load/save/revert;
- HUD preset load/save/reset;
- launcher launch/cancel/failure/recovery;
- resource reload success/failure;
- clean startup with no account or server connection;
- clean startup with missing optional asset/dependency.

### Visual and performance gates

- screenshot baselines at 854x480, 1280x720, 1920x1080, and high GUI scale;
- launcher viewport baselines at compact and wide sizes;
- contrast and visible focus review;
- reduced-motion review;
- starfall frame-time and allocation sampling;
- pack reload and fallback-font review;
- clean build from a fresh Gradle cache when practical.

## 12. Risk register

| Area | Risk | Level | Mitigation |
|---|---|---:|---|
| UI refactor | Large monolith extraction causes regressions | High | Migrate one screen behind a facade and keep screenshot gates |
| Starfall renderer | Ambient effects hurt FPS or allocate per frame | High | Pool particles, deterministic seeds, static fallback, measure |
| Input | Keyboard/focus behavior breaks in custom screens | High | Explicit focus graph and automated input-flow tests |
| HUD | Removing information hides useful state | Medium | Presets plus opt-in diagnostics, user-configurable widgets |
| Theme | Cyan remains overused through legacy helpers | Medium | Semantic tokens and hard-coded color audit |
| Pack | Assets work in dev but fail after reload/export | Medium | Clean-pack install and reload validation |
| Launcher | Native window and game lifecycle diverge | High | Keep lifecycle adapter thin; test cancel/crash/relaunch paths |
| Font | Metrics change layout at different scales | Medium | Font baseline fixtures and long-label screenshots |
| Model choice | Time lost chasing an unverified model switch | Low | Keep current model; evaluate only against measurable task output |
| Scope | “Billion micro-interactions” becomes noise or endless polish | High | Complete state matrices, phase gates, and a fixed interaction budget per screen |

## 13. Definition of done

The redesign is done only when:

- the main opening action is visibly centered in the middle column;
- bright white stars visibly fall into a void/event horizon;
- the default HUD is minimal and useful;
- launcher and in-game UI feel like one product;
- cyan is an accent rather than a full-surface default;
- all important component states have intentional behavior;
- module presentation is truthful, searchable, and testable;
- screens no longer own the whole application state;
- assets and fonts survive clean reload/export checks;
- screenshot, accessibility, performance, build, and test gates pass.

## 14. Recommended implementation order

1. Add semantic tokens and the component playground.
2. Build the starfall renderer with a screenshot/static mode.
3. Replace the main VoidUI opening layout with the centered command deck.
4. Reduce HudOverlay to the minimal default and introduce widget presets.
5. Add the UI facade/snapshot boundary and migrate ModuleListUI.
6. Converge launcher tokens and the launch flow.
7. Finish pack assets after the code-native composition is stable.
8. Run the full screenshot/performance/test matrix before broad cleanup.

This order makes the visual identity real early, keeps the work testable, and prevents
decorative assets from masking architectural or interaction problems.

