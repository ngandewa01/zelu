---
name: elevation-shadows
description: Design shadows that show elevation correctly on any UI (web, Android/Compose, iOS, Flutter, mocks). Use when adding shadows to cards, menus, popovers, dropdowns, dialogs, sheets, FABs or toasts, or when a floating element looks flat, muddy or "stuck on".
---

# Elevation shadows

A shadow says how high an element floats. Imagine one lamp above the screen.

## Rules
1. **Light comes from above.** Shadows drop downward (positive Y, X = 0), never sideways or glowing all round.
2. **Higher = further and softer, not darker.** As elevation rises, Y offset and blur grow; opacity stays low or drops. Making a menu "darker" (27%, 35%) just looks dirty.
3. **Floating layers get two shadows:**
   - Tight / key: small Y, small blur, ~10% — defines the edge.
   - Soft / ambient: large Y, large blur, ~8% — shows height.
4. **Tint the shadow.** Use the darkest brand/ink colour (e.g. navy `#0F1E4A`) instead of pure `#000`; it blends with the palette.
5. **Keep levels consistent** across the app:

| Level | Examples | Tight | Soft |
|---|---|---|---|
| 0 | page | none | none |
| 1 | cards, rows | — | Y3 blur8 8% |
| 2 | buttons raised, FAB | Y1 blur2 10% | Y6 blur16 8% |
| 3 | menus, popovers, dropdowns | Y2 blur4 10% | Y12 blur32 8% |
| 4 | dialogs, sheets | Y4 blur8 10% | Y24 blur48 10% |

6. **Dark mode:** shadows barely show — express elevation with lighter surfaces instead (see dark-mode rules); keep only a faint tight shadow if any.

## Process
1. List floating elements and assign each a level.
2. Replace single dark shadows with the level's two-shadow pair, tinted.
3. Show a before/after mock before changing code.

CSS: `box-shadow: 0 2px 4px rgb(15 30 74 / .10), 0 12px 32px rgb(15 30 74 / .08);`
Compose: two `drawBehind` shadow layers (setShadowLayer) or `Modifier.shadow(elevation, ambientColor, spotColor)` with tinted colours.
