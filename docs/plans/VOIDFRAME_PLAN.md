# VOIDFRAME — Skills-Informed Redesign (v3, the executable cut)

Session: 2026-09-01 (Mon)
Branch: master @ f77f728
Status: **planning only**

> Four design/QA skills are now installed (`~/.config/opencode/skill/`):
> **desktop-app-design**, **ui-visual-audit**, **e2e-verification**,
> **ai-studio-design**. This document is the VOIDFRAME plan re-derived
> FROM those skills — v2's phases kept, every design decision now traceable
> to a skill rule, and the audit findings baked in as fixed P0/P1 lists.
> This is the version to execute.

---

## What the skills found in the current launcher (measured, not vibes)

The `ui-visual-audit` procedure over `launcher/ui/`:

| Finding | Evidence | Skill rule violated |
|---|---|---|
| **34 distinct color literals** | app.css hex scan | >10 literals = no token system (audit P0) |
| **9 distinct font sizes** (9,10,10.5,11,12,13,17,30,34px) | font-size scan | >6 = no type scale (P0) |
| **23 letter-spacing uses; uppercase on `.micro`/nav/status** | grep | letter-spaced caps are the #1 amateur smell (desktop-app-design) |
| **29 `.chamfer` elements** | index.html scan | complex-corner identity banned (P0) |
| **`:disabled` rules: 1; `:focus-visible`: 7 but 12+ interactive elements** | state scan | six-states-per-component non-negotiable (P0) |
| **Starfield + vignette behind content** | index.html lines 10-11 | background noise behind text (P0) |
| **Home = welcome card + hero + pipeline + logs competing** | structure read | >3 equal panels, no focal point (P1) |
| **Cyan accent on borders, pills, buttons, nav simultaneously** | token review | one-accent-four-jobs violated (P0) |
| **App opens as a browser tab** | `main.go:470` = `cmd /c start` | the entire reason for SHELL (P0) |
| **AI page = settings form** (no server control, no playground, no instructions) | e2e/ai-studio read | ai-studio-design: setup must be one button; playground is the proof (P1) |
| **Golden path never executed** | session history | e2e-verification prime directive (P0) |

**73 of 80 `id=`s are referenced by `app.js`** — the full id inventory is
in the execution notes below. The new HTML must preserve every one (the
skill's selector-contract rule), or the JS change ships as an explicit task.

---

# The plan (skill-ordered: SHELL → FLOW → EASE → STUDIO → DESIGN → SETUP)

## Phase A — SHELL: a real window *(unchanged from v2, ~3h)*

`go-webview2` behind `//go:build windows`; native window, taskbar icon,
position memory (`launcher-data/window.json`), tray-while-game-runs,
external links → OS browser. Multi-size `.ico` + rsrc version info.
macOS/Linux keep the browser fallback documented.

**DoD (e2e skill):** exe → our own window (not a tab); icon in taskbar;
close → process exits, lock released; second launch yields to the first.

## Phase B — FLOW: prove the golden path *(unchanged from v2, ~3h)*

The e2e skill's procedure verbatim:

1. Golden path in user words: *install → shortcut → window → PLAY →
   MC 1.21.1 + mod appears → quit cleans up.* Six gates, executed one
   by one on this machine, clean `launcher-data`.
2. Fault injection per pipeline stage (rename assets dir, kill mid-
   download, remove java from PATH, corrupt one library): each must
   surface plain words + a one-click recovery that restores playable.
3. Process-tree: kill launcher → game orphaned or cleaned? kill game →
   state truthful? double-launch → lock yields? tasklist at the end.
4. Output: per-gate PASS/FAIL + remaining-risks list. A gate that
   "probably works" = FAIL.

## Phase C — EASE: wizard + status board *(v2 scope, ~3h)*

Three-screen wizard (system check + one-button instance download with
real per-stage progress; account; optional AI setup with "Not now"
equally prominent). Home becomes a status board: PLAY when green; every
missing piece = fix-chip with a one-click action — the desktop-app-
design skill's "no dead ends" rule. "Repair instance" re-downloads only
broken stages (reuses B's recovery verbs). RAM auto-suggests min(8GB, sys/2).

**DoD:** fresh-machine mental model = install → wizard → 3 clicks →
playing; every non-green home state has a working button (hand-verified).

## Phase D — AI STUDIO *(v2 scope, re-cut to the ai-studio skill's anatomy, ~6h)*

The AI page rebuilt to the skill's page anatomy, top to bottom:

1. **Status row** — server dot+word, endpoint, Start/Stop/Restart,
   auto-start toggle, memory used, diagnostics button.
2. **Setup hero** (runtime missing only) — one card, one Install
   button, progress, hardware note. No URLs, no terminal, ever.
3. **Model manager** — installed cards (friendly name primary, tag as
   metadata, size, tier badge with tooltip, Set-active/Delete-confirm/
   Test→playground), curated 5, custom pull with **queue**: independent
   progress bars, cancel, resume-on-restart.
4. **Playground** — same pipeline as the game (the skill's #1 anti-
   pattern rule: different code path = "works in launcher, broken in
   game"), per-reply tok/sec + ms, collapsible live system-prompt
   preview, throwaway history with clear.
5. **Instructions editor** — textarea + 2000-char counter (over-cap
   disables Save, count red), preset chips, instant playground
   preview, "how this reaches the game" line. Mod-side hook:
   `LlmPromptBuilder` appends `# Player instructions` from `llm.json`.
6. **Diagnostics card** — per-check rows: label → status → fix button.

**DoD:** an Ollama-never-heard user installs, pulls, chats, sets
instructions, sees tiers — all inside the AI page, hand-verified.

## Phase E — DESIGN *(the full rebuild, now skill-contracted, ~6h)*

`ui-visual-audit` + `desktop-app-design` rules become the build spec:

**Tokens (E1)** — 4 surfaces (`--bg #0B0D10`, `--surface-1 #13161B`,
`--surface-2 #1A1E25`, `--surface-3 #232833`), 3 text levels, ONE accent
(four jobs only), one line color, ok/err/warn with shape redundancy
(colorblind), 13px body / 11px secondary / 15px section / 24px numerals,
4px spacing grid, 8px/6px/999px radius scale. **≤6 font sizes, ≤10 hex
literals in the whole file** — the audit's P0 thresholds become the
finished state.

**Components (E2)** — btn (4 variants, all six states), card, field,
switch, chip, table-row, progress, toast, empty-state (sentence +
action), skeleton. Focus rings: 2px accent, `:focus-visible` on every
interactive element.

**Views (E3)** — rebuilt on the components: PLAY (hero + status board,
one primary button as the only saturated pixel), LIBRARY (mod cards),
ACCOUNT, **AI STUDIO** (D), SETTINGS (real form, toggles not checkboxes),
LOGS. Sidebar 200px, accent left-bar active state. Max content width
~900px. Welcome card → compact hint bar (the tour lives in-game).

**Motion (E4)** — 150ms/250ms only, `prefers-reduced-motion` collapses
all. Starfield and vignette deleted (P0 finding #5).

**Selector contract (E5)** — all 73 app.js-referenced `id=`s preserved
1:1 (the list is saved as `launcher/ui/ID_CONTRACT.md` during E; a guard
test diffs it against the HTML). New Studio/wizard elements add new ids.

**Guard tests (E6)** — flip the design pins:
- no `.chamfer` class anywhere in HTML/CSS
- `:focus-visible` rule count ≥ interactive-element count
- ≤6 distinct font-sizes, ≤10 hex literals in app.css (parsing test)
- zero `letter-spacing` on elements >10px
- `prefers-reduced-motion` present
- ID_CONTRACT coverage test

**DoD:** audit re-run against the new UI = zero P0/P1 findings; hand
check at 100%/125% scale in the real window.

## Phase F — SETUP *(unchanged from v2, ~2h, strictly last)*

Inno Setup → `%LOCALAPPDATA%\Voidfall`, replaces the broken shortcut,
uninstaller, embedded icon/version, portable zip, CI artifacts. DoD:
install → working shortcut → our window; uninstall removes everything.

---

## Execution notes (carried from the audits)

- **The 73-ID contract** (E5's input): account-list, ai-enabled,
  ai-gpu-apply, ai-gpu-detected, ai-gpu-detect-refresh, ai-gpu-layers,
  ai-gpu-layers-label, ai-gpu-mode, ai-gpu-status, ai-help, ai-model,
  ai-models-list, ai-models-refresh, ai-no-gpu, ai-out, ai-pill,
  ai-pull, ai-pull-model, ai-save, ai-test, ai-update-btn,
  ai-update-pill, auth-cancel, auth-code, auth-copy, auth-modal,
  auth-open, autoscroll, btn-msa, btn-offline, btn-play, btn-stop,
  chip-account, chip-modjar, foot-version, game-error, goto-logs,
  installed-mods, java-status, log-clear, log-copy, log-copy-errors,
  log-full, log-mini, mod-library-status, mod-refresh, mod-results,
  mod-search, mod-search-btn, mod-source, offline-name, opt-fullscreen,
  pipeline-count, play-meta, prep-progress, ram-label, root-label,
  server-input, set-clientid, set-curseforge, set-java, set-jvmargs,
  set-ram, set-save, starfield, status-account, status-bar, status-dot,
  status-stage, status-text, toasts, welcome-card, welcome-dismiss.
  (`starfield`/`welcome-*` die with their features — the JS handlers get
  removed in the same commit, listed explicitly.)
- **New Studio ids** (added, none removed): ai-server-dot, ai-server-
  endpoint, ai-server-start, ai-server-stop, ai-server-restart,
  ai-server-autostart, ai-chat-thread, ai-chat-input, ai-chat-send,
  ai-chat-metric, ai-chat-prompt-toggle, ai-preamble, ai-preamble-count,
  ai-preamble-save, ai-preamble-presets, ai-tier-badge, ai-diag-card,
  ai-diag-run, wizard-*.
- **Phase B fixes feed C**: every recovery verb B builds (re-download
  stage, install-java, repair) is the exact button C's fix-chips call.
- **Go routes** (D backend): `/api/ai/server`, `/api/ai/delete-model`,
  `/api/ai/chat` (SSE, the game's path), `/api/ai/prompt-preview`,
  `/api/ai/instructions`, `/api/ai/capability` — plus the one-file
  mod-side preamble hook.

## Estimates

A 3h · B 3h · C 3h · D 6h · E 6h · F 2h → **~23h total**, A→F in order.

## Risks (unchanged + one)

- B will surface real launch bugs (its purpose; padded)
- Studio cut order if squeezed: D1→D2→D4→D3→D5
- Design taste regression: the guard tests (E6) make it loud
- **NEW — the ID-contract guard can pass while a handler rots**: the
  contract test asserts presence, not behavior; E5 therefore also
  requires a manual click-through of every view after the rebuild.
