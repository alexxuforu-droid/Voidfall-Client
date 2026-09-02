# Voidfall — "SILK LACQUER" Final Finishing Polish Plan

Session: 2026-09-01 (Mon)
Branch: master @ 134e8c0
Status: **planning only — not yet executed**

> Codename: **SILK LACQUER** — the lacquer coat. Every prior plan added
> material; this one is the final pass that makes the whole surface
> gleam: wire what was left unwired, cut what is dead, finish what was
> sketched, and seal the seams so nothing drifts again.
>
> v4.1 "It works" → v4.2 "It looks great" → v4.3 "It feels great" →
> v4.4 "It does things nobody else does" → **v4.5 "It's finished."**

---

## Context

The four prior plans (LAST_LAST_LAST, OBSIDIAN HAND, GLASS MARROW,
BLACK MILK) shipped complete: 20+ commits this train, 176 → 373 Java
tests + 11 Go tests green. But the pre-flight audit below found that
"all waves shipped" is not the same as "all waves *landed*" — features
built but not wired, files alive but not registered, docs written but
already stale, and one machine-specific fix that breaks CI the moment
it runs.

User asked: write the full final finishing polish plan. A TON of
polish. Don't execute yet.

---

## Pre-execution audit (VERIFIED — every row was checked in-source)

### P0 — actually broken

| # | Finding | Evidence |
|---|---|---|
| A1 | **Browser mouse input is dead.** `MouseMixin` (the ONLY thing feeding `BrowserOverlay.onMouseClick/onMouseMove`) is not in `voidclient.mixins.json`. The browser can't be clicked or moved. | mixin dir has 18 files; the json registers 14. `MouseMixin.java:24` injects `Mouse#tick` — never fires. |
| A2 | **Toast dismiss/copy buttons are dead.** `NotificationManager.setMousePos / onMouseClick / onCopyClick` are called ONLY from `MouseMixin` (X-dismiss, ⧉-copy). Unregistered ⇒ hover states never update, clicks never land. | `MouseMixin.java:33,54,57` are the only callers. |
| A3 | **Browser keyboard input is dead.** `KeyboardMixin` (URL typing, page keys) not registered. | `KeyboardMixin.java:19` injects `Keyboard#onKey` — never fires. |
| A4 | **The JDK-21 pin in `gradle.properties` breaks the 3-OS CI.** `org.gradle.java.home=C:/Program Files/...` is a machine-specific Windows path in a *tracked* file. On ubuntu/macos runners that path doesn't exist ⇒ the daemon can't start ⇒ the entire PRISM CI matrix goes red on its first run. | `gradle.properties` tail; CI uses `setup-java` (its own JDK 21) and would be overridden by the pin. |

### P1 — built but never wired

| # | Finding | Evidence |
|---|---|---|
| B1 | **`CrashRecoveryScreen` has zero callers.** HOLLOW's flagship was built (calm modal, collapsible trace, KEEP PLAYING/QUIT) and `CrashRecoveryScreen.open()` exists — nothing calls it. Decorative dead code. | grep `CrashRecoveryScreen.open` → 0 hits in src. |
| B2 | **Mentor replies never reach the mentor panel.** `MentorScreen.appendReply()` exists but is never called; `MentorOrchestrator.ask()` delivers to *chat* only. The panel keeps "(mentor is thinking…)" forever while the answer lands somewhere else. | `MentorOrchestrator.java` delivers via `mc.player.sendMessage`; `appendReply` unused. |
| B3 | **`fontScale` does nothing.** PALM added the config field, the slider, the drag handler — and no application path. A user drags it and nothing changes. | PALM commit notes said "expose the scale"; the render-side application was never written. |
| B4 | **Compass fade-out was skipped.** The 30s fade before the 5-minute exit was designed ("Fades out over the last 30 seconds") and replaced with a `// simple constant here` placeholder. Hard-cut instead of fade. | `CompassHud.java` render body. |
| B5 | **Toast "i" keycap is a stub.** PULSE rendered the keycap on long errors "ready for a future tooltip wire-up" — the level+timestamp tooltip was never wired. | `NotificationManager` render block, Wave 1 comment. |
| B6 | **WhisperNet screen shows a count, not the list.** `peerCount()` renders; the actual `Peer` names/IDs never do. `net send <peer>` accepts a peer argument and ignores it (broadcast). | `WhisperNetScreen` + the command's `send` handler. |
| B7 | **Dream journal records mob sounds only.** The plan's "chest opens, redstone pulses" — chest detection was never hooked (my ambience sweep only counts hostiles); redstone was explicitly skipped as "too speculative" without documenting the cut. | `VoidClientMod.journalAmbience` hostile-only. |

### P2 — dead weight + drift

| # | Finding | Evidence |
|---|---|---|
| C1 | **3 dead command aliases.** `/voidfall antibot|antiknockback|triggerbot` toggle modules that don't exist ("Anti Bot", "Anti Knockback"≠"No Knockback", "Trigger Bot"). They silently no-op (`module==null` → "Module not found"). The fallback help advertises all 6. (`killaura`, `blink`, `autobridge` work.) | registry check: 3 of 6 names absent; `VoidCommand.java:349-360`. |
| C2 | **`KeybindHelpScreen` is orphaned.** F1 opens `HelpOverlay` since Wave 4; the old screen still ships in the jar, unreferenced except by docs. | F1 handler + the file itself. |
| C3 | **2 more orphan mixins.** `GameMenuInterceptMixin`, `MinecraftClientMixin` — unregistered, likely superseded (GameMenuScreenMixin handles the pause-menu button). Two injections of dead weight that confuse every future audit. | mixins.json vs dir diff. |
| C4 | **Legacy CSS aliases are now due for deletion.** The MIRROR test pins them "until v4.4" — we ARE at 4.4.0. The STYLE.md checklist's final step is unexecuted. | `app.css` `:root` alias block + `MirrorSweepTest`. |
| C5 | **`docs/commands.md` is stale.** Written in Wave 6 — before BLACK MILK added `bestiary`, `compass`, `dream`, `wayfarer`, `replay`, `map`, `mentor`, `hermit`, `net`, `schematic`, `telemetry`, `config`, `hug`/`coffee`/`konami`/`credits`. Zero of those are in the doc. | doc vs live tree. |
| C6 | **HelpOverlay's command index is still hand-maintained.** WELD built `CommandIntrospector` precisely to kill hand-lists; `showHelp()` uses it, but the searchable F1 screen still carries its own static `addCmd()` list — the same drift class Wave 6 fixed once already. | `HelpOverlay.rebuildIndex()`. |
| C7 | **Stale version strings at runtime.** `gradle.properties` says 4.4.0 (correct in the jar) but init logs say "Initializing Void Client v4.0.0…" / "v4.0.0 initialized!". | `VoidClientMod.java:89,168`. |
| C8 | **13 screens, 0 use i18n.** PALM shipped the `LanguageManager` scaffolding; every screen (incl. all BLACK MILK ones) is hardcoded English. The scaffolding isn't a lie, but it is unused. | LanguageManager.t() callers in ui/: none. |
| C9 | **Sound matrix is uneven.** ECHO defined click/hover/toggle semantics; new BLACK MILK screens (Cartographer, BuildReplay, WhisperNet, Hermit, Mentor, HelpOverlay) are silent on interaction. Bestiary got one click; the rest got none. | sound call sites per screen. |
| C10 | **Colorblind palette covers 2 surfaces.** Wired: HUD HP bar + notification colors. Unwired: module status glyphs/chips (§-coded), KeybindHelp chips, confirm YES/ERROR fills. The a11y story is real but partial. | `AccessibilityPalette.signal()` call sites. |
| C11 | **Tooltip placement is inconsistent** (MIRROR item never landed): `VoidRender.tooltip` at one offset, SettingsUI's delayed tooltip at another, ModuleListUI at a third. Pick one anchor; sweep. | three different placement formulas. |
| C12 | **29 manual hit-test boxes in SettingsUI.** Every toggle/slider/cycle is a hand-written `if (mouseX >= …)` with copy-pasted geometry, and the Sound tab already needed a "Y-geometry mirrors the render block exactly" comment to stay honest. One widget system kills the whole class. | `SettingsUI` mouseClicked: 29 boxes. |
| C13 | **CHANGELOG is a lasagna.** Multiple `## [4.3.0]` headers (one per vein), BLACK MILK features 2–11 never got individual sections (only the batch table), ordering is prepend-chronological. Readable, but not *finished*. | CHANGELOG.md. |
| C14 | **Stray `com/` directory at repo root.** Untracked junk from an old tool run; it survives every `git add` round and confuses globbers. | `git status` untracked list. |
| C15 | **`fabric.mod.json` branding unaudited.** Icon, description, links, license, contributors — never checked in this whole train. | resource file. |
| C16 | **Timing-sensitive tests.** The LLM executor tests use `Thread.sleep` windows (50–600ms); under CI load they can flake. | `LLMBridgeBoundedExecutorTest`. |

---

## Ten waves, ordered: truth → wiring → cuts → senses → canon → grace → proof → seal

### Wave 0 — "TRUTH" (P0 fixes) ~1.5h

Nothing else matters if the browser can't be clicked and CI is red.

- **`voidclient.mixins.json`**: register `MouseMixin`, `KeyboardMixin`.
  Inspect `GameMenuInterceptMixin` + `MinecraftClientMixin` first
  (likely superseded by `GameMenuScreenMixin`): if dead, they move to
  Wave 2 for deletion, NOT registration.
- **`gradle.properties`**: remove the machine-specific
  `org.gradle.java.home` pin. Replace with:
  - a root `gradle.properties` comment documenting "daemon must run on
    JDK 21; set JAVA_HOME locally",
  - `scripts/lint.sh` gains a java-version guard (fail fast with a
    clear message if the daemon JVM is >21),
  - CI already uses `setup-java` 21 — verify the matrix goes green
    with the pin gone (this is the first real CI run of the PRISM
    matrix).
- **Stray `com/`** at repo root: delete.
- **`VoidClientMod` init logs**: read the version from build metadata
  (inject via `fabric.mod.json` / `FabricLoader.getModContainer`
  version) — never a hand-copied string again. C7 closed.
- New test: **mixin-registration guard** — every `*Mixin.java` under
  `com/voidclient/mixin` must appear in `voidclient.mixins.json` or in
  an explicit `INTENTIONALLY_UNREGISTERED` whitelist with a reason
  comment. The A1–A3 class of bug can never ship silently again.

### Wave 1 — "WIRING" (land the built-but-unwired) ~2h

- **`CrashRecoveryScreen.open()` hook** — one call site with teeth:
  `VoidScreen`'s fault handler currently logs + flips to the failsafe
  frame; escalate to `CrashRecoveryScreen.open(mc, e, screenName)`
  (it already renders the trace + KEEP PLAYING/QUIT). Plus a
  module-tick catch in `ModuleManager.tick()`'s per-module loop that
  disables the faulting module and opens the screen. B1 closed.
- **Mentor reply routing** — `MentorOrchestrator` delivery gains a
  screen-target branch: if `mc.currentScreen instanceof MentorScreen`,
  call `appendReply(sanitized)` (and drop the stale "thinking…" sys
  line); else fall back to chat injection. B2 closed.
- **`fontScale` application** — `VoidScreen.render` wraps
  `renderContent` in a matrix scale of `visuals.fontScale` around the
  screen center (clamped 0.8–1.5), HUD panels scale via the same
  factor in `HudOverlay.render` entry. Test pins: the config clamp +
  the scale actually reaching the matrix stack. B3 closed.
- **Compass fade** — last 30s of the 5-minute window multiplies the
  chip alpha by the remaining fraction (the design that was
  placeholdered). B4 closed.
- **Toast "i" tooltip** — hover over the keycap (bounds already
  computed for it) shows level + timestamp via the unified tooltip
  helper from Wave 4's placement work. B5 closed.
- **WhisperNet peer list** — screen lists actual peers (name, id,
  muted-until, last-seen ago via `VoidFormat.durationCompact`); `net
  send` either honors the peer arg (unicast datagram to the peer's
  last address) or the argument is removed — pick one, don't fake it.
  B6 closed.
- **Dream journal chests** — hook container-open while asleep
  (lightweight: poll `mc.player.currentScreenHandler != default` on
  the ambience tick, journal as `chest` with the handler's title).
  Redstone cut stays cut, but gets a documented one-liner in the
  feature doc. B7 closed.

### Wave 2 — "CLEAN CUTS" (delete the dead) ~1.5h

- **Dead aliases**: remove `antibot`, `antiknockback`, `triggerbot`
  literals + the fallback help line that advertises them (C1). Add a
  **dead-alias guard test**: every top-level literal that calls
  `toggleNamedModule` must resolve through the live module registry.
- **`KeybindHelpScreen.java`**: delete; fold its "commands" rows into
  HelpOverlay (they're already there) (C2). Sweep references
  (docs/keybinds.md).
- **Orphan mixins**: `GameMenuInterceptMixin`, `MinecraftClientMixin`
  — delete after Wave 0 inspection confirms no consumer (C3).
- **Legacy CSS aliases**: delete the `:root` `--cyan/--red/--green/
  --text/--dim` block; update `MirrorSweepTest` (its pin said
  "until v4.4" — we're there) + STYLE.md checklist ticked (C4).
- **`COLOR_*` sweep**: route remaining `VoidRender.COLOR_*` callers to
  `ColorTokens` (SettingsUI/StatusUI still use the deprecated names);
  decide with a usage count — if ≤ ~30 sites, finish the sweep and
  drop the deprecated constants in this release (the DRIFT release
  promise was "one release"); if more, keep deprecation, sweep the
  cheap half.
- New test: **no-dead-code guard** — the command tree introspector's
  output must contain no literal that fails module resolution.

### Wave 3 — "VOICE" (sound matrix everywhere) ~1.5h

Every interactive surface from the ECHO matrix, no exceptions:

- Click on: HelpOverlay result rows, Bestiary cells (has it), Mentor
  send, WhisperNet/Hermit/Cartographer/BuildReplay buttons, browser
  nav buttons (back/close — currently silent), confirm YES/NO.
- Hover on: any element with a hover state (the `VoidRender.ease`
  hover primitives already exist — sound is the missing half).
- Success/error pairing on: schematic import (success chime / error
  buzz), bestiary clear, map export, replay open, hermit enter/exit.
- Volume/mute flags ride the existing SoundPreferences — zero new
  plumbing; this is call-site work.
- Test: a sound-matrix contract test enumerating the interactive
  surfaces per screen file and asserting a `playClick`/`playToggle`
  call site exists (source-pin, like ECHO's).

### Wave 4 — "SIGHT" (finish the accessibility + placement story) ~2h

- **Colorblind coverage sweep** (C10): add a palette-aware §-code
  translator — `AccessibilityPalette.code(char)` remaps `a`→teal,
  `c`→magenta, `e`→orange at the *draw* boundary for colorblind mode,
  then route the remaining signal surfaces: module status glyphs
  (ModuleListUI ✔/✘/⚠ rows), KeybindHelp chips, ConfirmOverlay
  YES-button fill. Test: translator pins + each surface routes
  through it.
- **Tooltip unification** (C11): one placement rule (cursor +12/+8,
  clamped to screen), one hover-delay constant (300ms), implemented
  once in `VoidRender.tooltip`; SettingsUI's bespoke delayed tooltip
  and ModuleListUI's `drawTooltip` call sites converge on it. Test
  pins the constant + call-site count.
- **fontScale HUD integration** is Wave 1's; this wave verifies the
  pairing across every panel density config.

### Wave 5 — "TONGUE" (i18n adoption for real) ~2h

- Populate `en_us` bundle completely: every label, button, hint,
  empty-state, and toast string from all 13 screens + the new
  feature screens (~150 keys, mechanical extraction).
- Route the screens through `LanguageManager.t(key)` at render time
  (hot path — t() is a map lookup, cheap; bundle load is lazy-cached
  already).
- Keep the PALM promise: no translator pipeline, no other locales —
  but the scaffolding stops being decorative: swapping
  `voidclient/lang/de_de.json` in the config dir now actually
  localizes the UI.
- Test: bundle-key coverage — every `t("…")` call site's key exists
  in the default bundle (catches typos at build time).

### Wave 6 — "CANON" (one source of truth; docs stop lying) ~2h

- **HelpOverlay** switches its command index to
  `CommandIntrospector` (the module/keybind sections stay live as
  they already are). The last hand-list dies (C6).
- **Docs regeneration**: `docs/commands.md` regenerated from the
  introspector's markdown renderer; `docs/modules.md` regenerated
  from the registry; `docs/keybinds.md` regenerated from
  `registerKeybinds()` + HotkeyManager. One generator, three docs.
- **Drift guards**: tests that fail when any doc's generated section
  diverges from the live source — docs can never silently rot again
  (C5).
- **CHANGELOG consolidation** (C13): restructure into one section per
  release (4.1 / 4.2 / 4.3 / 4.4), newest first, BLACK MILK features
  each getting their proper bullet inside the 4.4 section. No
  content lost — just shaped.
- **`fabric.mod.json` branding pass** (C15): icon (generate a 128px
  void-glyph PNG if none), description, links, license, contributors,
  environment fields verified.

### Wave 7 — "GRACE" (god-class relief — mechanical, pinned) ~3h

- **SettingsUI row widgets** (C12): extract `SettingsRow` (label +
  widget slot + hit-test + focus ring) and
  `SettingsHitMap` (declarative: widget → bounds → handler). The 29
  manual boxes become ~15 declarations. Behavior-identical: pin the
  current geometry with a screenshot-style source test first, refactor
  to the widget, keep the geometry test green.
- **VoidCommand split** (1,703 lines): move each command family into
  its own registrar class (`commands/AiCommands`,
  `commands/ModuleCommands`, `commands/FeatureCommands`,
  `commands/ConfigCommands`, `commands/EasterEggCommands`) sharing
  the dispatcher root; `VoidCommand` becomes a thin registry. The
  introspector makes the split observable — its output is the
  contract that must not change.
- **AiOrchestrator prompt extraction**: `buildSystemPrompt()` +
  `getPlayerContext()` move to `ai/LlmPromptBuilder`; the
  orchestrator keeps behavior, loses ~180 lines, and the prompt
  becomes unit-testable (assert on builder output directly).
- Every split ships with an introspector/prompt output pin test
  taken BEFORE the refactor (the WELD precedent).

### Wave 8 — "PROOF" (test hardening) ~1.5h

- **Timing-robust executor tests** (C16): replace the sleep-window
  dance in `LLMBridgeBoundedExecutorTest` with `CountDownLatch`/
  `CompletableFuture` joins — deterministic, CI-load-proof.
- **Mixin guard, dead-alias guard, doc-drift guards, bundle-coverage
  guard** — all the per-wave guards land in the suite (8+ new tests).
- Full matrix locally: `gradlew build`, `go build`, `go test`,
  `scripts/lint.sh`.
- The first real **CI matrix run** (Wave 0 unpinned the CI) — all
  three OSes must be green before this wave closes.

### Wave 9 — "SEAL" (release seal) ~1h

- Version → **4.5.0**, build bump; runtime banner reads it
  (guaranteed by Wave 0's metadata injection).
- `README.md` refresh: current feature table (28 modules, 5 feature
  families, AI 18 actions incl. PREDICT/MENTOR), build/test/CI
  status, the four-plan history.
- `pack.version` + launcher-side version display checked against the
  jar.
- CHANGELOG: the `## [4.5.0] — SILK LACQUER` section, written from
  the wave commits.
- Final smoke checklist (in-game): browser click/type (the A1/A3
  proof), toast X + copy, mentor round-trip in-panel, fontScale drag,
  colorblind toggle, docs match `help`, all four easter eggs, one
  full blueprint→replay cycle.

---

## File-by-file change list

| File | Waves | Change |
|---|---|---|
| `src/main/resources/voidclient.mixins.json` | 0 | register Mouse/Keyboard (+ guard) |
| `gradle.properties` | 0 | remove machine-specific java.home pin |
| `scripts/lint.sh` | 0 | JDK-21 daemon guard |
| `VoidClientMod.java` | 0, 1, 2 | version from metadata; crash hook; delete-alias fallout; hermit/dream wiring touchups |
| `ui/CrashRecoveryScreen.java` | 1 | gain callers (VoidScreen fault path, ModuleManager tick guard) |
| `ai/MentorOrchestrator.java`, `ai/MentorScreen.java` | 1 | reply routing into the panel |
| `ui/HelpOverlay.java` | 1, 5, 6 | fade n/a; i18n; introspector index |
| `ui/ConfirmOverlay.java` | 3, 4 | sounds + palette-routed YES fill |
| `ui/HudOverlay.java` | 1, 4 | fontScale entry; palette sweep |
| `ui/VoidScreen.java` | 1 | crash escalation + fontScale matrix |
| `module/ModuleManager.java` | 1 | tick-guard → CrashRecovery |
| `feature/compass/CompassHud.java` | 1 | 30s fade |
| `notification/NotificationManager.java` | 1, 4 | "i" tooltip; palette/tooltips unify |
| `feature/whispernet/WhisperNet.java` + Screen | 1, 3 | peer list; send semantics; sounds |
| `VoidClientMod.journalAmbience` | 1 | chest-open journaling |
| `command/VoidCommand.java` | 2, 7 | dead-alias removal; split into `commands/*` registrars |
| `commands/` (new: AiCommands, ModuleCommands, FeatureCommands, ConfigCommands, EasterEggCommands) | 7 | registrar classes |
| `ui/KeybindHelpScreen.java` | 2 | DELETE (merged into HelpOverlay) |
| `mixin/GameMenuInterceptMixin.java`, `mixin/MinecraftClientMixin.java` | 2 | DELETE (post-inspection) |
| `launcher/ui/app.css` | 2 | delete legacy alias block |
| `ui/render/AccessibilityPalette.java` | 4 | `code(char)` §-translator |
| `ui/render/VoidRender.java` | 2, 4 | COLOR_* removal; tooltip unification |
| all 13 screens + BLACK MILK screens | 5 | `LanguageManager.t()` routing |
| `i18n/LanguageManager.java` | 5 | full en_us bundle |
| `docs/commands.md`, `docs/modules.md`, `docs/keybinds.md` | 6 | regenerate + drift guards |
| `CHANGELOG.md` | 6, 9 | consolidate; 4.5.0 section |
| `src/main/resources/fabric.mod.json` | 6 | branding pass |
| `SettingsUI.java` | 2, 7 | COLOR_* sweep; SettingsRow/SettingsHitMap |
| `ai/LlmPromptBuilder.java` (new) | 7 | prompt extraction |
| `test/…/LLMBridgeBoundedExecutorTest` | 8 | latch-based |
| new tests (8+) | 0–8 | mixin guard, alias guard, doc drift ×3, bundle coverage, sound matrix, geometry pins, prompt pin |

---

## Estimated total

- Wave 0 TRUTH: 1.5 h
- Wave 1 WIRING: 2.0 h
- Wave 2 CLEAN CUTS: 1.5 h
- Wave 3 VOICE: 1.5 h
- Wave 4 SIGHT: 2.0 h
- Wave 5 TONGUE: 2.0 h
- Wave 6 CANON: 2.0 h
- Wave 7 GRACE: 3.0 h
- Wave 8 PROOF: 1.5 h
- Wave 9 SEAL: 1.0 h
- **Total: ~18 h** of focused finishing work

## Order to execute

1. **Wave 0** first — the P0s are load-bearing for everything else
   (and CI must be proven green once, for real).
2. **Wave 1** — unwiring is the biggest "shipped but not landed" gap.
3. **Wave 2** — cuts before polish (less surface to sweep twice).
4. **Waves 3→4→5** — the senses, in the ECHO→PALM order they extend.
5. **Wave 6** — canon before the refactor, so the refactor's
   contract tests have a source of truth to pin against.
6. **Wave 7** — the mechanical god-class relief, pinned by Wave 6's
   introspector output.
7. **Wave 8** — harden everything this plan just added.
8. **Wave 9** — seal.

## Things explicitly out of scope

- **More features.** BLACK MILK closed the feature book; this is the
  finishing coat, not another wing.
- **Translator pipeline / non-en locales** — PALM's escape hatch
  stands; Wave 5 makes the mechanism real, nothing more.
- **God-class refactors beyond the three named** (ESPRenderer,
  WorldUnderstanding, AIDecisionEngine stay untouched — working code,
  deferred by every prior plan, still deferred).
- **IntegratedServer real-instance HERMIT** — the virtual sandbox is
  the documented decision; the real one stays a separate plan if ever.
- **Voice, cloud, per-server profiles** — out per the plans' own
  anti-feature rules.

## Risks

- **Registering Mouse/Keyboard mixins changes the browser's live
  behavior** (it starts working) — smoke-test the overlay end-to-end;
  the injectors are already written defensively.
- **Removing the JDK pin re-opens the JDK-25 Groovy trap locally** —
  mitigated by the lint.sh guard + README note; CI (its own JDK 21)
  is the canonical proof.
- **The SettingsUI widget refactor is the one genuinely delicate
  change** — mitigate exactly like WELD: pin the current geometry with
  source tests first, refactor until the pins stay green.
- **Deleting COLOR_*** could break an unmigrated screen — the sweep
  precedes the deletion in the same wave, compile catches stragglers.
- **fontScale via matrix** can blur pixel-font text at non-integer
  scales — clamp offered steps to 0.8/0.9/1.0/1.1/1.25/1.5 and
  document the snap; verify no HUD overflow at 1.5 on a small window.

## Definition of done

- All 10 waves shipped, each in its own commit
- `gradlew build` + `go build` + `go test` green; **CI matrix green
  on all three OSes (first real run)**
- The browser can be clicked and typed into (A1/A3 proven in-game)
- Toast dismiss/copy work by mouse (A2)
- Zero orphan mixins, zero dead aliases, zero stale docs (guards
  enforce all three forever)
- Every screen: sounds on interaction, tooltips in one place, labels
  through i18n
- CHANGELOG reads as four clean releases; README current
- Final smoke checklist executed end-to-end
- CHANGELOG `## v4.5.0 — SILK LACQUER`; commit message references
  this plan
