---
name: color-60-30-10
description: Apply and audit the 60-30-10 colour rule on Zelu screens (Compose). Use when designing or changing any screen's colours, adding cards, buttons, tags, charts or category colours, or when asked to check a screen's colour balance.
---

# 60-30-10 colour rule for Zelu

Every screen splits its colour by area:

- **60% neutral** – page (`ZColor.Paper`) and cards (`ZColor.Card`), text in `Ink` / `InkSoft` / `Muted`, dividers in `Line`.
- **30% brand tint** – soft tints of the theme accent: hero / Safe-to-spend card, selected tab or chip, tags, chart and category bars, icon tiles. Text on a tint uses the darker accent, never white.
- **10% solid accent** – only for actions: the + button, Save, Pay, the one primary button on a screen. Never for decoration, headers or selected state.

## Meaning colours (outside the split)
- Green (`Income`) only for money coming in.
- Red (`Warn`) only for overdue, over-limit or destructive. Prefer the soft tint (`WarnSoft`) with red text over solid red.
- No amber or other hues for tags; use the accent tint.

## Rules when building
1. One solid-accent element per screen if possible; secondary actions are outline buttons (`Card` bg, `Line` border).
2. Category colours come from one ramp of the theme accent (darkest = biggest share), not unrelated hues. Real brand logos (PAY_LOGOS, BrandLogos, bank_*, net_*) stay as they are.
3. No gradients on content cards; a flat tint instead.
4. Use ZColor tokens, never raw hex, so every palette (Sand, Aurora, etc.) and dark mode still work.
5. Apply the same change to every similar place (all tabs, chips, tags, sheets).
6. Show a mock first (Artifact, before/after phones) before changing layouts or colours in code.

## Audit checklist
- Count solid-accent elements; more than one or two → demote to tint/outline.
- Any solid red/green used for non-money meaning → change to tint or neutral.
- Any white text on a tint → switch to accent-dark text.
- Category/chart colours outside the accent ramp → map onto it.

Reference mock: https://claude.ai/artifact/HBd59cVCe6Cn7bVty3ws8Z
