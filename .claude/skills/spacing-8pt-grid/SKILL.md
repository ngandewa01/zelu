---
name: spacing-8pt-grid
description: Apply and audit the 8-point spacing grid on any UI (web, Android/Compose, iOS, Flutter, mocks). Use when laying out screens, forms, cards or lists, setting padding/margins/gaps, or when a design "looks messy" or uneven.
---

# 8-point spacing grid

## Three rules
1. **Every spacing is a multiple of 8:** 8, 16, 24, 32, 40, 48… Use 4 (half step) only for tiny gaps (icon to text, badge padding); 12 allowed as a 1.5 step. No 5, 6, 7, 9, 10, 13, 14, 18, 22…
2. **Same kind of gap is always the same size:** every field-to-field gap equal, every card padding equal (usually 16 or 24), every list-row gap equal. Consistency creates rhythm.
3. **Inside < outside:** things that belong together sit closer than things that don't. E.g. label → its field 8, field → next label 24; title → subtitle 4–8, section → section 32.

## Building
- Define spacing tokens (e.g. xs 4, s 8, m 12, l 16, xl 24, xxl 32) and use them instead of raw numbers.
- Component sizes (buttons, inputs, icons, touch targets) also land on the grid: 32/40/48 heights, 16/24 icons, ≥48 touch targets.
- Apply a change to every similar component, not one screen.
- For visible changes, show a before/after mock first.

## Audit
- Grep all padding/margin/gap/spacer values; list off-grid ones with counts and the grid value each maps to.
- Check same-type gaps are equal and grouping follows inside < outside.
