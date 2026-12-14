---
name: color-60-30-10
description: Apply and audit the 60-30-10 colour rule on any UI (web, Android/Compose, iOS, Flutter, slides, mocks). Use when choosing a palette, designing or recolouring screens, adding cards, buttons, tabs, chips, tags, charts or category colours, or when asked to check a design's colour balance.
---

# 60-30-10 colour rule

Split every screen's colour by area:

- **60% neutral (dominant)** – page background, cards, surfaces, body text and dividers. Off-white/white in light mode, deep neutral in dark mode, ideally leaning slightly toward the brand hue.
- **30% brand secondary (tint)** – soft tints of the brand colour: hero/summary cards, selected tabs and chips, tags and badges, chart fills, icon tiles, section headers. Text on a tint uses a darker shade of the brand colour, not white.
- **10% accent (solid)** – only for the actions the user should take: the primary button, FAB/+, Save, Pay, Submit, links. Never use it for decoration, headers or "selected" state.

## Meaning colours (outside the split)
- Green only for success / money in / positive change.
- Red only for errors, overdue, over-limit or destructive actions. Prefer a soft red tint with red text over solid red fills.
- Don't introduce extra hues (amber, teal…) for tags or decoration; use the brand tint.

## Rules when building
1. Aim for one solid-accent element per screen; secondary actions are outline or tint buttons, tertiary are text-only.
2. Category/chart colours come from one ramp of the brand colour (darker = bigger/more important), not a rainbow, unless the categories must be told apart at a glance in a dense chart.
3. Third-party logos and brand marks keep their own colours.
4. Prefer flat tints over gradients on content cards.
5. Use the project's colour tokens/variables, never raw hex in components, so themes and dark mode keep working. If tokens for "brand tint" and "brand deep" don't exist, add them.
6. Apply a change to every similar component (all tabs, chips, tags, sheets), not one instance.
7. For visible changes, show a before/after mock first and get approval.

## Audit checklist
- Count solid-accent elements per screen; more than one or two → demote to tint/outline/text.
- Solid red/green used for non-status meaning → tint or neutral.
- White text on a pale tint → switch to deep-brand text.
- Chart/category colours outside the brand ramp → map onto it (or justify).
- Rough area check: background/surfaces ≈60%, tints ≈30%, solid accent ≈10%.
