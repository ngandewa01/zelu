---
name: dark-mode
description: Design or audit a dark theme the right way on any UI (web, Android/Compose, iOS, Flutter, mocks). Use when adding dark mode, choosing dark palette colours, converting a light design to dark, or when a dark screen looks harsh, flat, glowing or hard to read.
---

# Dark mode the right way

Dark mode is its own design, not an inverted light theme.

## Rules
1. **No pure black.** Background is a dark grey, e.g. `#121417` (roughly 6–10% lightness). Pure `#000` causes harsh contrast and smearing on OLED scroll.
2. **Elevation = lighter surface.** Shadows vanish on dark. Each raised level gets a slightly lighter surface: background `#121417` → card `#1C1F24` → raised/sheet `#262A31`. Borders/lines one step lighter again.
3. **Soften text.** Primary text off-white (e.g. `#E6E8EB`), not `#FFFFFF`. Secondary text a mid grey (e.g. `#9AA0A6`).
4. **Desaturate brand colours.** Saturated accents "vibrate" on dark. Lower saturation and raise lightness a bit (e.g. `#FF6A3D` → `#E8896A`). Same for status colours (red, green) and gradients.
5. **Check contrast.** Body text ≥ 4.5:1 against the surface it sits on (WCAG AA); large text/icons ≥ 3:1. Check secondary text on cards, and button text on the accent.
6. **Don't just invert.** No glowing shadows, no neon outlines; keep hierarchy from surface tone, not light effects.

## Process
1. List every dark token (background, surface levels, line, text, muted, accent, on-accent, success, error, gradients).
2. Audit each against rules 1–5; compute contrast ratios with the WCAG formula (relative luminance, (L1+0.05)/(L2+0.05)).
3. Propose fixed values; change colours only, never layout.
4. Show a before/after mock with the contrast numbers before editing code.
5. Leave the light theme untouched unless asked.

## Quick audit checklist
- [ ] Background is not #000 / near-black
- [ ] Card lighter than background; sheet lighter than card
- [ ] Primary text is off-white
- [ ] Accent and status colours desaturated
- [ ] All body text ≥ 4.5:1
- [ ] No glows or shadow-based elevation
