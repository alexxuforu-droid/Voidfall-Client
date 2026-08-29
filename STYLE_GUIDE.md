# STYLE GUIDE — Voidfall visual conventions (§6, THE BLACK LOCK)

> Single base res, palette, direction. Generated art must obey this or it doesn't ship.

## Palette (THE VOIDFALL LOCK — graphite, ivory, restrained signal cyan)

The v4 visual system uses near-black graphite surfaces, ivory-white primary
text and controls, and restrained signal cyan for state, focus, and atmosphere.
Historical all-cyan examples below remain useful for geometry, but new UI and
pack work must use the v4 tokens from `VoidRender` and `VoidTheme`.
| Token | Hex | Use |
|---|---|---|
| VOID | #000000 | deepest bg |
| BG | #050507 | screen bg |
| SURFACE | #0C0C10 | card/panel |
| SURFACE_2 | #141419 | hover |
| LINE | #26262E | hairline/border |
| TEXT | #F2F2F2 | body |
| TEXT_2 | #9A9AA2 | secondary |
| TEXT_3 | #5C5C64 | caption/hint only (2.9:1, never body) |
| ACCENT | #00D4AA | the only color |
| ACCENT_HI | #B8FFF2 | tip/highlight |
| ACCENT_DIM | #00806A | dim accent |
| Semantic | #FF3B5C error, #FFB300 warn, #00E676 ok | HUD only |

Stars: pure white. Never tinted. No navy, no blue darks. If a dark surface shows blue under picker, it's wrong.

## Geometry
- Chamfered only (cut TL/BR). No rounded. Cut 5-6px on panels, 3px on toggles.
- Corner brackets (8px arms) = signature focus/hover.

## Typography
- Display: Russo One (wordmark, titles, big numbers)
- UI: Chakra Petch (body, labels)
- Numbers: tabular 0-9 bitmap (6px) — no dancing
- Scale: 18 display / 11 section / 9 body / 8 caption, line-height 1.25, min 8px
- Caps labels +1px letterspace, TEXT_3

## Motion
- Gravity points DOWN into the black. Enters from above, exits down + fade. Stars drift down.
- Springs, not tweens: SNAP/FALL/HEAVY/FLICK/WOBBLE (see `THEME.md`).
- Intensity floor: ≥2px or ≥15% delta or it doesn't ship. Video-verifiable at 30fps.
- Reduced motion: all falls become instant, starfield static, no showers.

## Textures
- Base res: 16² for blocks/items, 9² for HUD icons, 200×20 for nine-slice buttons (border 5, chamfer 5).
- Pack: forward-slash zip, deterministic, `pack_format 34` (1.21/1.21.1), `pack.mcmeta` stamped `vX.Y.Z`.
- Generate via skills, never source from web/Mojang/other packs.

## Launcher TUI
- Same palette: black bg, cyan accents, neutral grays. No navy.
