---
name: design-taste-frontend
description: Anti-slop design framework — stops generic AI aesthetics. Design system inference, audit-first redesigns, strict pre-flight check. Use for Voidfall HUD/Main UI to ensure distinctive, non-generic aesthetics.
---

# Design Taste — Anti-Slop Frontend Framework

## Philosophy
Stop AI from generating generic, templated interfaces. Every design must have intentional aesthetic direction, not converge on common choices.

## Core Principles

### 1. Read the Room First
Before generating, infer:
- **Industry/Context**: Minecraft automation client → retro-futuristic, technical, dark theme
- **Audience**: Power users, automation enthusiasts → dense, functional, customizable
- **Mood**: Technical, precise, slightly futuristic → `#0a0a1e` + `#00d4aa` voidfall palette
- **Motion Depth**: High-impact entrance + subtle micro-interactions
- **Layout Family**: Panel-based, modular, data-dense → panel/split patterns

### 2. Design System Inference
When no system exists, infer one from context:
- **Tokens**: Colors, spacing, typography, radius, depth, motion
- **Components**: Buttons, inputs, cards, modals, panels, toggles, cards
- **Patterns**: Navigation, forms, tables, cards, modals, toasts
- **Voidfall System**: `#0a0a1e` bg, `#16213e` panels, `#00d4aa` accent, `#00e676` success, `#ff5f57` error

### 3. Audit-First on Redesigns
Before changing existing UI:
1. **Inventory** current tokens, components, patterns
2. **Identify** what works vs. what's generic/slop
3. **Preserve** intentional choices (Voidfall palette, panel system)
4. **Modernize** only slop (generic animations, bland panels)

### 4. Hard Pre-Flight Check
Every checkbox must honestly pass before shipping:
- [ ] **Distinctive font choice** (no Inter/Roboto/system/Space Grotesk)
- [ ] **Cohesive palette** (CSS variables, dominant + sharp accents)
- [ ] **One high-impact motion** (entrance choreography > scattered micro-interactions)
- [ ] **Atmospheric backgrounds** (no solid colors, use gradients/noise/layers)
- [ ] **Custom cursor/hover states** (surprise and delight)
- [ ] **Dual-mode parity** (light/dark contrast + hierarchy)
- [ ] **Accessibility** (WCAG AA, focus visible, semantic HTML)
- [ ] **Performance budget** (60fps animations, CSS-first)

## Anti-Slop Rules (NEVER)
- Generic fonts: Inter, Roboto, Arial, system, Space Grotesk
- Cliché palettes: Purple gradients on white, flat blue/white SaaS
- Predictable layouts: Centered card, hero + 3 columns, footer
- Cookie-cutter components: Generic buttons, inputs, cards
- Scattered micro-interactions without purpose
- Solid color backgrounds without depth/texture
- Converging on common choices (Space Grotesk, purple gradients)

## Redesign Protocol
1. **Audit** existing → document tokens/components/patterns
2. **Preserve** intentional choices (Voidfall palette, panel blur)
3. **Define** bold direction (retro-futuristic technical)
3. **Systematize** tokens → CSS variables / Java constants
4. **Componentize** → reusable panel, toggle, card, modal, toast
5. **Animate** with purpose → entrance + one high-impact motion
6. **Pre-flight** → all checkboxes pass

## Dual-Mode by Default
- **Contrast parity** across light/dark
- **Hierarchy parity** — same visual weight in both themes
- **Motion respect** — `prefers-reduced-motion` disables non-essential

## Voidfall Application
- **HUD Overlay**: Audit panels → systemize glow/pulse → entrance choreography
- **Main UI (VoidUI)**: Grid bg + particles → title glow + slide entrance + preset choreography
- **ModuleListUI**: Toggle animation (slide + glow) + expandable settings + search highlight
- **Module Cards**: Hover glow border + progress bar + dependency icons
- **Settings/Status**: Consistent theming + animated transitions
- **Texture Pack**: Infer design tokens → generate block/item/UI textures

## Pre-Generation Checklist
Before any UI code:
- [ ] What's the **one thing** user remembers? (Voidfall: animated glow panels)
- [ ] **Bold direction** chosen? (Retro-futuristic technical)
- [ ] **Tokens defined**? (Colors, spacing, type, motion, depth)
- [ ] **Components inventoried**? (Panel, toggle, card, modal, toast, button)
- [ ] **Motion budget set**? (1 entrance + 1 high-impact + subtle micros)
- [ ] **Accessibility baseline**? (WCAG AA, focus, contrast)
- [ ] **Performance budget**? (CSS-first, 60fps, no layout thrash)

## Usage
Invoke when:
- Designing new UI (HUD, Main Menu, Module List, Settings)
- Refactoring existing UI (audit first!)
- Creating design system / texture pack
- Reviewing UI for slop/generic patterns