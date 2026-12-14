---
name: ui-motion
description: Make UI animation feel smooth and intentional on any platform (web, Android/Compose, iOS, Flutter). Use when adding or reviewing transitions, press feedback, list entrances, menus/popovers, sheets, page changes, or when an app "feels janky/slow".
---

# UI motion rules

1. **Ease-out for things entering or responding** (fast start, soft stop), e.g. cubic-bezier(0.2, 0, 0, 1). Ease-in only for things leaving. Avoid linear for UI movement.
2. **Durations 150–300 ms.** Small (press, toggle) ~100–200 ms; medium (menu, card) ~200–250 ms; large (page, sheet) ~300 ms. Never > 500 ms for routine UI.
3. **Press feedback:** scale down slightly (≈0.96–0.98) on press, spring back on release. Scale relative to size so big cards barely move.
4. **Stagger lists:** items enter one after another, 30–50 ms apart, short fade + small upward slide (8–16 px). Only on first appearance, not on every scroll/recompose.
5. **Menus/popovers open from their origin:** transform-origin at the button that opened them; scale from ~0.9 (or less) + fade. Flip direction when there is no room.
6. **Springs for physical things** (drag release, bounce back): moderate damping, no long wobble.
7. **One purposeful motion at a time;** don't animate everything. Respect reduced-motion settings.
8. Reuse shared motion tokens (easing, durations, press effect) instead of per-component values; apply to every similar component.
