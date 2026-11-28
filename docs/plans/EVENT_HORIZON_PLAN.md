# EVENT HORIZON — v7.0.0 THE GRAND FINALE

_Created 2026-09-04. The everything-update: every module, every screen, the launcher.
Three deep audits (modules × 23, UI × 9 surfaces, launcher × full) found the truth below.
This plan fixes all of it. No new features on dead spines — resurrection first, then polish._

**Guiding principle: nothing ships looking alive unless it IS alive.**

---

## THE AUDIT'S HEADLINES (what the finale kills)

| # | The finding | Blast radius |
|---|---|---|
| S1 | 7 modules have a hidden internal "enabled" toggle defaulting OFF — the UI toggle does nothing | AutoMiner, InstantMine, PacketMine, Nuker, VeinMiner, AutoTool, InventorySort |
| S2 | Base-class tick throttling corrupts every module cooldown (cooldowns count module-ticks, not game-ticks) | every module with a cooldown |
| S3 | Power ladder adopted by 4/21 modules — and AutoHeal + AutoEat are INVERTED (P5 = 5× slower) | the whole power system |
| S4 | Fabricated-hit placement math places blocks in the ADJACENT cell (5 sites) | Scaffold, AutoBridge, NoFall clutch, PlayerController.placeBlock, Freecam |
| S5 | Client-only inventory mutation (setStack/equipStack/selectedSlot) = server desync — the server never sees the totem, the food, the rocket | AutoTotem, AutoHeal, AutoEat, Elytra, PlayerController |
| S6 | All 5 mining modules hand-roll O(cube) scans, ignoring the chunk-cached WorldScanner | AutoMiner scans ~72k positions per pass |
| S7 | The mixins gate fast-break on "FastBreak" — a module that doesn't exist | InstantMine's claimed backing is dead code |
| U1 | VoidUI preset buttons' hitboxes drift +59px right × +72px down from the drawn buttons; APEX has NO click handler | the hero row is decorative |
| U2 | SettingsUI has NO scrolling; Visuals ≈ 500px content in a 340px panel; GUI-Scale slider and color swatches are fake knobs | settings trust collapse |
| U3 | The diamond brand mark (VoidGlyphs.DIAMOND) is built and used by NOTHING; secondary screens are dead voids (static stars, no drift/parallax) | brand + feel |
| L1 | Launcher root = exe directory → split-brain state, "no jar in build/libs"; the UI's fix button POSTs /api/mod/build which was never implemented; logs record nothing; no Java-21 check; no Modrinth-profile support | the launcher is bypassed entirely |

---

## PILLAR 0 — THE GREAT RESURRECTION (systemic, do first)

**0.1 Kill the seven no-op gates (S1).** Remove `if (!getToggle("enabled")) return;` + its dead setting from AutoMiner/InstantMine/PacketMine/Nuker/VeinMiner/AutoTool/InventorySort. The UI toggle is the one true toggle (NoFall proved the pattern in 5.1.0).

**0.2 Fix the inverted ladders (S3) + adopt power everywhere.** AutoHeal/AutoEat: divide the interval by the power multiplier (P5 = 5× faster, as designed). Then bring the 17 power-blind modules onto the shared ladder with per-module meaning (range/coverage/speed/reaction).

**0.3 Fix the placement-math family (S4).** One correct helper — raycast from eyes to the support block, use its hit face — replaces the fabricated `BlockHitResult(air, side)` pattern in Scaffold/AutoBridge/NoFall-clutch/PlayerController.placeBlock. Blocks land where drawn.

**0.4 Server-authoritative inventory (S5).** New `core/InvOps.java`: screen-handler `clickSlot` wrappers for offhand-equip (AutoTotem), hotbar-swap (AutoHeal/AutoEat/AutoTool/Elytra/PlayerController), so the server sees every swap. Singleplayer keeps the direct path (same behavior, zero risk).

**0.5 Honest mixins (S7).** Remove the "FastBreak" gates; InstantMine's description tells the truth.

**0.6 Un-corrupt cooldowns (S2).** Safety-critical modules (NoFall, AutoTotem, AutoHeal, AutoEat, CombatGuard consumers) get a fixed 1-tick cadence — the base-class throttle stays for the rest.

---

## PILLAR 1 — THE TEN REBUILDS (worst modules, worst first)

1. **NoSlow** — implement for real: LivingEntityMixin overrides the slowdown multiplier to 1.0 for the configured cases (block + item), Food-component-based detection, all 8 settings live.
2. **Freecam** — real camera detach (position override fed by the module's math, player body stays + renders, no noClip on the player), fix both inverted range checks, wire renderPlayer/chunkCulling.
3. **AutoMiner** — the flagship bot: actually walk to ore (startPathing the A* result), auto tool-switch via AutoTool, use WorldScanner cache (S6), fix the double-break, fix tool-check (inventory-wide), strip-mine fallback at configured Y when no ores.
4. **Scaffold** — raycast placement (0.3), remove the onGround gate that kills bridging, implement Expand/Tower modes + radius lookahead, real block-slot filter.
5. **VeinMiner** — trigger from the block the player actually breaks (break hook), mine the seed block first, cross-variant ore matching (ore ↔ deepslate_ore), 1-2 breaks/tick pacing.
6. **InstantMine + PacketMine** — both become crosshair-targeted (mine what you look at), real hardness/tier checks, paced START/ABORT/STOP sequences, delete the placebo spoofProgress; honest descriptions.
7. **AutoHeal + AutoEat** — ladders fixed (0.2), clickSlot swaps (0.4), saturation-aware eating, offhand-drink when busy, strong-potion preference.
8. **Elytra Flight** — fix the infinite equip loop (chest slot via clickSlot), proper takeoff + pitch control, reactive rocket use.
9. **Nuker** — shape modes (Flat/Smash/Smart), honor the containers toggle (chests protected by default), player-occupied-cell exclusion, use WorldScanner cache.
10. **AutoBridge** — S4 fix + any-full-cube whitelist + diagonal bridging.

**Plus the second wave:** Goto (arrivalDistance + sprint + stuck detection), InventorySort (clickSlot sort, one-shot mode), AutoTool (context-aware Fortune/Silk, durability guard), Fly (real velocity flight + the speed slider finally live), ESP (block-entity map scan instead of 2M-position cube scans, passive scan fix, chams setting registered, items/xpOrbs live), StructureRecognition (heightmap fix, implement the 6 dead structure types, render through WaypointManager, prune cache), Phase (honest singleplayer-only label), Fullbright (persistence guard), AutoTotem (clickSlot offhand — 0.4).

---

## PILLAR 2 — THE INTERFACE EVENT HORIZON

1. **Fix the VoidUI preset row (U1).** One geometry truth shared by render + hit-test; APEX gets its handler; keyboard focus reaches presets. Nothing else matters if the hero row is decorative.
2. **SettingsUI: scrolling + fake-knob purge (U2).** Fling/rubber-band scroll (the ModuleListUI engine), scrollbar, then delete the fake GUI-Scale slider and dead swatches, render keyboard focus, make ENTER do what the footer promises.
3. **HUD: power visible.** 5-pip power bar on every active module row, a pulsing `◆ ENGAGED` CombatGuard chip beside the hazard strip, tabular session digits (no dancing numbers).
4. **The diamond identity (U3).** VoidGlyphs.DIAMOND everywhere it belongs: the menu wordmark lockup (mark above the letter cascade), onboarding step dots, toast icon wells, HUD empty state, tile bullets. One motif, finally used.
5. **The living void everywhere.** Secondary screens get the mid-tier backdrop (drift + parallax + events, no nebula), parallax gains the Y axis, falling stars 15-30s → 6-14s, all budget-gated.
6. **Toast iconography.** Pixel-glyph icon wells (CUBE/CHECK/WARNING/X) with type stripes replace `§7i` text.
7. **ModuleListUI polish.** Empty-state diamond + clear-filter chip, sort chips (A-Z / POWER / STATE), favorites REVIVED (the star is dead end-to-end), soft-rounded power segments, ENTER wired.
8. **Onboarding: spotlight tour.** Highlight rings on the real surfaces (module list, HUD stop button, AI chat), diamond step dots, i18n keys, RSHIFT copy fixed.

---

## PILLAR 3 — THE LAUNCHER REPAIR

1. **Root resolution (L1).** Upward probe from the exe for the marker dirs (build/libs, instances/, .git) + `--root`/`VOIDFALL_ROOT` override — the split-brain dies.
2. **`/api/mod/build` — implement it.** Spawns `gradlew build`, streams via slog/SSE; the UI's recovery button works.
3. **External profile install.** "Install into Modrinth App profile" flow: discover `%APPDATA%\ModrinthApp\profiles`, copy the newest jar (+MCEF offer), warn on version mismatch. The bypass becomes a feature.
4. **Java-21 check.** `java -version` probe vs the version manifest's requirement; red fix-chip when wrong; persist resolved javaPath.
5. **Truth in logging + artifact order.** slog pipes to launcher.log (launch/Java/game errors survive window close); findModArtifact orders by semver, then build, then mtime; asset-index cache read (offline launch works).

---

## PILLAR 4 — SOUND & FINAL POLISH
- Consistency sweep: every module description tells the truth post-rebuild; i18n keys for new strings; the Sound tab's TEST path stays.

## PILLAR 5 — PROOF + SHIP
- **GrandFinaleTest**: source-pins for every systemic fix (no internal-enabled gates remain, ladders point the right way, placement helper used by all 5 sites, InvOps adopted, hitboxes share geometry, no fake knobs, launcher root probe, build endpoint registered) + pure-math tests where applicable.
- Full suite green; **7.0.0** stamped (mod/pack/version/CHANGELOG/README); built + installed to the Modrinth profile.

---

## Execution order

```
P0 RESURRECTION (systemic) ─► P1 THE TEN REBUILDS ─► P2 THE INTERFACE
        │                              │
        └─► P3 LAUNCHER (parallel)    └─► P5 GUARDS gate every landed fix
     P4 SOUND woven through; SHIP once all gates green
```

**Priority when time runs short:** P0.1 (seven dead gates) > U1 (preset hitboxes) > P0.2 (inverted ladders) > P1.1-P1.5 (the placebo modules) > P2.2 (settings scroll) > P3.1-P3.2 (launcher root + build button) > everything else.
