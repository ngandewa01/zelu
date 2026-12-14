---
name: button-hierarchy
description: Apply button hierarchy (primary / secondary / tertiary / destructive) on any UI. Use when a screen has more than one action, when designing forms, checkouts, dialogs or confirm flows, or when reviewing buttons for clarity.
---

# Button hierarchy

Users should know the main action in under a second. If several buttons look the same (same colour, same size), they have to think.

1. **One primary per screen:** the single action the user most needs. Solid brand colour, full width or prominent, usually at the bottom / thumb zone.
2. **Secondary:** outline or soft tint, same height or smaller. Never the same solid fill as primary.
3. **Tertiary:** text only — no fill, no border (Continue shopping, Skip, Later).
4. **Destructive actions are never primary.** Don't make Delete/Cancel order a big solid red button. Make it tertiary/outline red text, and confirm in a dialog where the safe choice (Keep) is prominent and the destructive one is red text/outline.
5. Order: primary last/rightmost (or bottom), secondary before it. Keep labels as verbs ("Pay ₹1,598", "Save").
6. Apply consistently to every screen and dialog; use shared button components.

## Audit
- Count solid filled buttons per screen; > 1 → demote extras to secondary/tertiary.
- Any solid red button → make it quiet and add confirmation.
- Same-looking buttons side by side → differentiate by hierarchy.
