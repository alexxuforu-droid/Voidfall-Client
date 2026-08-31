# Voidfall Launcher — Style Spec

OBSIDIAN_HAND Wave 2 (DRIFT) — the launcher-side companion to
`src/main/java/com/voidclient/ui/render/typography-spec.md`. CSS tokens
live in `launcher/ui/app.css` under `:root`.

---

## Color tokens

Canonical names (defined first in `:root`). The legacy `--cyan`,
`--red`, `--green`, `--text`, `--dim` names are aliases kept for one
release (v4.2.0) — new CSS must use the canonical names.

### Text

| Token | Hex | Use for |
|---|---|---|
| `--text-primary` | `#f2f2f2` | Headings, labels, active values |
| `--text-secondary` | `#9a9aa2` | Descriptions, meta, hints (`.dim`) |
| `--text-muted` | `#6b717c` | Empty states, placeholder copy |

### Accents

| Token | Hex | Meaning |
|---|---|---|
| `--accent-brand` | `#00d4aa` | The signal cyan. Cyan is the only color. |
| `--accent-brand-dim` | `rgba(0,212,170,.14)` | Hover fills, chips |
| `--accent-ok` | `#00e676` | Success states, "INSTALLED" |
| `--accent-err` | `#ff3b5c` | Errors, "KILL GAME", danger buttons |
| `--accent-warn` | `#ffb300` | "UPDATE AVAILABLE" pill |

### Surfaces & lines

| Token | Hex | Elevation |
|---|---|---|
| `--bg` | `#000000` | Window background (THE BLACK LOCK) |
| `--panel` | `#0c0c10` | Panels (`.panel`) |
| `--panel2` | `#141419` | Raised panels, inputs |
| `--surface3` | `#1d1d24` | Popovers, dropdowns |
| `--line` | `#26262e` | Panel borders, hairlines |
| `--line-strong` | `rgba(242,242,242,.22)` | Active borders, dividers |

---

## Type scale

| Style | Font | Where |
|---|---|---|
| Display | Russo One 400 | Logo, "DESCEND" button |
| UI body | Chakra Petch 400, 13px | Everything else |
| Mono | Chakra Petch / Cascadia / Consolas, `.mono` | Logs, paths, model tags, stats |
| Micro | Chakra Petch 600, 9px, `0.24em` tracking, uppercase (`.micro`) | Section labels |
| Small | 11px, 1.5 line-height (`.small`) | Descriptions, hints |

---

## Rules

1. **Cyan is the only color.** OK-green, err-red, warn-yellow are
   signals, not decoration. Never use them for non-signal elements.
2. **Micro is always uppercase** with `0.24em` tracking — that
   `letter-spacing` is part of the identity, not a per-call tweak.
3. **Danger buttons** (`KILL GAME`, destructive actions) use
   `--accent-err` for the border + text, never a filled red.
4. **Mono is for machine text** — paths, tags, log lines, byte counts.
   If a human would read it aloud, it's not mono.
5. New hex literals in component CSS are a bug; add a token instead.

## Migration checklist (v4.3.0)

- [ ] Replace `--cyan` → `--accent-brand` across app.css component rules
- [ ] Replace `--red` → `--accent-err`
- [ ] Replace `--green` → `--accent-ok`
- [ ] Replace `--text` → `--text-primary` (careful: not the body element)
- [ ] Replace `--dim` → `--text-secondary`
- [ ] Delete the legacy alias block from `:root`
