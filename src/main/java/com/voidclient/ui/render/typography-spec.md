# Voidfall Typography & Color Spec

OBSIDIAN_HAND Wave 2 (DRIFT) — the one-page spec for every color and
text style in the mod. Until this file existed, colors were tribal
knowledge: half the toasts used `§7`, half used `TEXT_3`, some panels
used SURFACE alpha 220, others 235. This document is the contract.

---

## The palette

All colors are ARGB ints, defined in `VoidRender.ColorTokens`. The
flat `VOID`/`BG`/`TEXT`/… constants and the `COLOR_*` aliases still
work but are deprecated as of v4.2.0 — new code uses `ColorTokens`.

### Text

| Token | Hex | Use for |
|---|---|---|
| `TEXT_PRIMARY` | `FFF7F8FA` | Headings, labels, active values |
| `TEXT_SECONDARY` | `FFADB3BC` | Descriptions, meta rows, tooltips |
| `TEXT_MUTED` | `FF6B717C` | Hints, placeholders, empty states |
| `TEXT_DISABLED` | `FF494E57` | Disabled controls only — never hints |
| `TEXT_LINK` | `= ACCENT_BRAND` | Inline "go" affordances |

Rule: **muted for hints, disabled for controls.** A hint that looks
disabled reads as broken; a disabled control that looks like a hint
gets clicked.

### Surfaces

| Token | Hex | Elevation |
|---|---|---|
| `VOID` | `FF000000` | Screen background (THE BLACK LOCK v2.1) |
| `BG` | `FF050608` | Brand background behind panels |
| `SURFACE_1` | `FF0F1115` | Panels |
| `SURFACE_2` | `FF171A20` | Raised panels, inputs, hover fills |
| `SURFACE_3` | `FF20242C` | Popovers, dropdowns |
| `OVERLAY` | `= VOID` | Modal scrim (always with alpha) |

Alpha conventions: panel fills 220–245 (never 255 — the void shows
through), modal scrims `0xAA000000`, focus rings per-element eased.

### Lines

| Token | Hex | Use for |
|---|---|---|
| `LINE_DEFAULT` | `FF2C3038` | Hairlines, panel borders |
| `LINE_STRONG` | `FF3A404A` | Section dividers, active borders |
| `LINE_FOCUS` | `= ACCENT_DIM` | Focused element borders |

### Accents

| Token | Hex | Meaning |
|---|---|---|
| `ACCENT_BRAND` | `FF63D8D2` | The brand cyan. **Cyan is the only color.** |
| `ACCENT_OK` | `FF00E676` | Success |
| `ACCENT_WARN` | `FFFFB300` | Warning |
| `ACCENT_ERR` | `FFFF3B5C` | Error / destructive |
| `ACCENT_INFO` | `FF9BA6C2` | Neutral info — deliberately not blue |

---

## The type scale (5 styles)

| Style | Rendering | Where |
|---|---|---|
| Display | `fontDisplay()` (Russo One), `§l`, ACCENT | Screen titles, "VOIDFALL" wordmark |
| Header | `font()`, `§l`, TEXT_PRIMARY | Panel + section headings |
| Body | `font()`, plain, TEXT_PRIMARY or TEXT_SECONDARY | Values, descriptions |
| Meta | `font()`, `§7`, TEXT_MUTED | Hints, timestamps, counts |
| Signal | `font()`, `§l`, ACCENT_* | "N ON" chips, status words |

Never mix: Display is only for the wordmark and screen titles; Body is
never `§l`; Signal is always an accent color, never TEXT_PRIMARY.

---

## Chat-code (`§x`) mapping

Legacy in-chat strings should match the tokens:

| Code | Token |
|---|---|
| `§f` | TEXT_PRIMARY |
| `§7` | TEXT_SECONDARY |
| `§8` | TEXT_MUTED / TEXT_DISABLED |
| `§b` | ACCENT_BRAND |
| `§a` | ACCENT_OK |
| `§e` | ACCENT_WARN |
| `§c` | ACCENT_ERR |

If you find yourself writing a hex literal in a screen, it belongs in
`ColorTokens` instead.
