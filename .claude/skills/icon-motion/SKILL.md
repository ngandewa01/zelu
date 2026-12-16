---
name: icon-motion
description: Design and build animated icons whose parts move to act out what the icon means (tab bar icons, toggles, success ticks, empty states) on any UI (web, Android/Compose, iOS, Flutter, mocks). Use when an icon should animate on selection or state change, or when an icon "just swaps" and should feel alive.
---

# Icon motion

An animated icon moves its own parts to say what it is. Swapping an outline for a filled icon, fading, or bouncing the whole glyph is not icon motion.

## 1. Should it animate?
- Follow ui-motion rule 0: things seen tens of times a day (tab icons) get one short beat, about 300-400 ms. Rare moments (first-run, success) can take 500-700 ms.
- Animate on a real state change only: selected, done, added, or empty. Never on hover alone, never on a loop, never on every recompose.

## 2. Find the gesture
For each icon, write one sentence: what part moves, and why it means the icon. Examples:
| Icon | Gesture |
|---|---|
| Home | the roof settles onto rising walls |
| Pie / spend | the slice swings into the pie |
| People | the second person steps in beside the first |
| Bill / receipt | the bill prints down, then its lines write in |
| Bell | the clapper swings once |
| Check | the stroke draws from start to end |
| Card | the card slides out of its slot |
| Search | the lens sweeps a small arc |
If no part can carry the meaning, don't animate the icon; let the state change through colour and weight only.

## 3. Build the parts
- Split the filled icon into 2-3 parts on its own grid (24 x 24). One part does the main move, and at most one follows it.
- Moves: translate 3-5 units, rotate up to about 90°, scale from 0.8 or above (never from 0), clip or draw-on reveals, stroke draw. Pivot at the part's natural hinge (a wall's base, the pie's centre, a person's feet).
- Follow-on parts start 25-50% into the main move. Total time stays within the budget in section 1.
- Animate only transform, opacity, clip and stroke progress; no layout properties.

## 4. Timing and feel
- One progress value 0→1 drives every part, with ease-out (e.g. cubic-bezier(.2,0,0,1) or (.23,1,.32,1)). Delayed parts remap it: `k = clamp((t - start) / (1 - start))`.
- No bounce or overshoot on UI state (anti-AI-look gate). Settle softly.
- Selecting plays the move. Deselecting snaps back to the outline icon, or fades it in under 150 ms. Exits are faster than entrances.
- Press feedback lives on the container (scale about 0.94-0.97 on press-down), not inside the icon.

## 5. States and colour
- Off: a quiet outline in the muted ink. On: filled in the one accent colour, with the label in the same colour. No circles, rings or glows added for emphasis.
- The same motion style applies to every icon in a set: same duration, same easing, same budget.

## 6. Reduced motion
With reduced motion or animations off, show the final filled icon at once (a colour change is fine). Skip the part moves entirely.

## 7. Platform notes
- **Compose:** create one `Animatable(0f)` per icon. In `LaunchedEffect(selected)` call `snapTo(0)` then `animateTo(1, tween(380, easing))`, or `snapTo(1)` when `noMotion()` is on. Draw parts in a `Canvas` scaled to the 24-unit grid using `PathParser().parsePathString(d).toPath()`, with `translate`, `rotate`, `scale` and `clipRect` around pivots. Use outlined Material icons for the off state.
- **Web:** stack the outline and filled SVGs. Each filled part gets a class and a one-shot keyframe that runs when the `.on` class is added, with `transform-box: view-box` and `transform-origin` at the hinge. Disable the part animations under `prefers-reduced-motion`.
- **iOS:** SF Symbols effects (`.symbolEffect(.bounce)` is off-limits; use `.replace`, `.drawOn` and layered `.variableColor` sparingly), or custom Shape parts driven by one animatable progress.

## 8. Checklist
- [ ] Each animated icon has a one-sentence gesture tied to its meaning
- [ ] 2-3 parts, natural pivots, never scale from 0
- [ ] Within the time budget; one easing for the whole set; no bounce
- [ ] Plays once per real state change; deselect is faster
- [ ] Reduced motion shows the final icon with no movement
- [ ] Checked frame by frame at 3x slower: the halfway frame reads clearly
- [ ] Mock approved before building
