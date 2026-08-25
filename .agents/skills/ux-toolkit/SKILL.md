---
name: ux-toolkit
description: Comprehensive UX toolkit with 25 skills + 18 agents for usability heuristics, accessibility, visual design, interaction patterns, game UI, and parallel review workflows. Use for HUD/Module UI audits, accessibility checks, and design system work.
---

# UX Toolkit — Comprehensive UX Review & Design System

## Overview
25 skills + 18 specialized agents covering the full UX lifecycle: heuristics, accessibility, visual design, interaction patterns, mobile/game UI, editor/workspace patterns, and parallel review workflows.

## Core Skills (25)

### Foundation
- **ux-heuristics** — Nielsen's 10 usability heuristics with evaluation methodology
- **wcag-accessibility** — WCAG 2.2 compliance checklist and ARIA patterns
- **visual-design-system** — Layout, typography, color theory, spacing systems
- **interaction-patterns** — Micro-interactions, loading states, feedback mechanisms
- **mobile-responsive-ux** — Touch targets, gestures, responsive patterns

### Page & Layout Patterns
- **page-structure-patterns** — Base requirements for page states, layout, structure
- **list-page-patterns** — Filters, sorting, pagination, grid/table displays
- **detail-page-patterns** — Headers, tabs, multi-column layouts, related data
- **navigation-patterns** — Sidebar, mobile drawer, breadcrumbs, app shell
- **search-patterns** — Search UX, filters, facets, results display

### Component Patterns
- **modal-patterns** — Confirmation, edit, selector, wizard modals
- **form-patterns** — Validation, field layouts, multi-step wizards
- **data-density-patterns** — Dense layouts, z-index, overflow, readability
- **toast-notification-patterns** — Toast types, timing, queuing, accessibility
- **card-patterns** — Info cards, stat blocks, badges, density levels

### Interaction & Input
- **keyboard-shortcuts-patterns** — Command palette (Cmd+K), shortcut registry
- **drag-drop-patterns** — Drag preview, drop zones, keyboard alternatives
- **editor-workspace-patterns** — Multi-tab editors, dirty state, undo/redo, auto-save
- **comparison-patterns** — Side-by-side comparison, diff highlighting
- **split-panel-patterns** — Resizable panels, dividers, collapsible sidebars
- **keyboard-shortcuts-patterns** — Command palette, shortcut registry

### Data & Visualization
- **data-visualization-patterns** — Charts, tables, heatmaps, sparklines
- **status-visualization-patterns** — Health bars, progress meters, heat gauges, pip displays
- **event-timeline-patterns** — Activity feeds, audit logs, chronological events
- **info-card-patterns** — Compact/standard/expanded cards, stat blocks, badges

### Game UI (Critical for Voidfall)
- **canvas-grid-patterns** — Hex grids, tactical maps, pan/zoom, tokens, coordinates
- **turn-based-ui-patterns** — Phase banners, turn indicators, action bars, game state
- **playback-replay-patterns** — VCR controls, timeline scrubbing, speed selection
- **status-visualization-patterns** — Health bars, progress meters, heat gauges, pip displays
- **info-card-patterns** — Compact/standard/expanded cards, stat blocks, badges

### Framework-Specific
- **react-ux-patterns** — React/Next.js specific UX patterns

## Specialized Agents (18)

### Analysis Agents (Read-only)
- **ux-auditor** — Full UX audit against heuristics
- **ux-engineer** — UX analysis + implements fixes
- **accessibility-auditor** — WCAG 2.2 compliance review
- **accessibility-engineer** — Accessibility fixes
- **visual-reviewer** — Design system consistency check
- **interaction-reviewer** — Micro-interactions and feedback review

### Page-Type Reviewers
- **list-page-reviewer** — List/browse page UX review
- **detail-page-reviewer** — Detail/entity page UX review
- **navigation-reviewer** — Navigation and routing review
- **form-reviewer** — Form and input UX review
- **density-reviewer** — Data density and layout review
- **search-reviewer** — Search UX review
- **navigation-reviewer** — Navigation and routing review

### Specialized Reviewers
- **editor-reviewer** — Editor/workspace UI with multi-tab, drag-drop
- **comparison-reviewer** — Side-by-side comparison and diff UIs
- **settings-reviewer** — Settings, preferences, configuration pages
- **card-reviewer** — Info cards, stat blocks, entity displays with density levels
- **panel-reviewer** — Resizable panels, collapsible sidebars, split views
- **game-ui-reviewer** — Tactical maps, turn-based combat, hex grids, status displays
- **replay-reviewer** — Playback controls, timeline scrubbing, speed selection
- **card-reviewer** — Info cards, stat blocks, entity displays

## Commands
- `/ux-audit` — Comprehensive UX audit
- `/ux-a11y-check` — Quick accessibility scan
- `/ux-design-review` — Visual consistency check
- `/ux-screenshot-review` — Visual review from screenshot

## Parallel Review (Recommended)
Dispatch multiple specialized agents simultaneously for comprehensive review:
```
@list-page-reviewer Review /items page
@navigation-reviewer Review sidebar navigation  
@density-reviewer Review dashboard layout
@accessibility-auditor Check WCAG compliance
@interaction-reviewer Review micro-interactions
```

## Voidfall Application
- **HUD Overlay** → `game-ui-reviewer` + `status-visualization-patterns` + `interaction-patterns`
- **ModuleListUI** → `editor-workspace-patterns` + `form-patterns` + `modal-patterns` + `card-patterns`
- **VoidUI Main Menu** → `visual-design-system` + `interaction-patterns` + `page-structure-patterns`
- **HUD Panels** → `split-panel-patterns` + `panel-reviewer` + `data-density-patterns`
- **Accessibility** → `wcag-accessibility` + `accessibility-auditor`
- **Design System** → `visual-design-system` + `design-tokens.css` reference