---
name: back-navigation
description: Design and audit Back behaviour on any app (Android system back and gestures, iOS swipe-back, web history, in-app back buttons). Use when adding screens, tabs, sheets, dialogs, multi-step flows, or when "back closes the app" or users lose their place.
---

# Back navigation

Back is the most-pressed control in an app. It must feel safe and predictable.

## Rules
1. **Back means one step.** Each press undoes exactly one level: close the sheet/dialog/menu → leave selection or search mode → go to the previous screen → go to the first tab. Never jump several levels or out of the app from a deep screen.
2. **Tabs return home first.** From a non-home tab, Back goes to the home tab before it can leave the app.
3. **Ask (or guard) before leaving.** On the first screen, don't close instantly: show a small "Leave <App>?" sheet with Leave / Stay (Stay is the primary, safe action), or the platform's "press back again to exit" pattern. Never trap the user: a second clear action always leaves.
4. **Protect unsaved work.** Leaving a form or editor with changes asks "Discard changes?" (Keep editing primary, Discard destructive).
5. **Remember the place.** Returning to a screen restores scroll position, selected tab, filters, step progress and typed text, including after the OS kills the app (save state, not only in memory).
6. **Consistency.** The on-screen back arrow, the system back button and the edge-swipe gesture all do the same thing. Support predictive back animations where the platform offers them.
7. **Spatial sense.** Screens leave the way they came (pushed from the right leaves to the right; sheets slide down).

## Audit checklist
- [ ] From every screen, count presses to exit; each press visibly moves one level
- [ ] Non-home tab → Back → home tab
- [ ] First screen → Back → confirm, not instant exit
- [ ] Unsaved form → Back → discard prompt
- [ ] Scroll, tab, filter and progress restored on return and after process death
- [ ] Back arrow = system back = swipe

## Platform notes
- Android/Compose: `BackHandler(enabled)` per layer, innermost wins; `rememberSaveable` / `SavedStateHandle` and `rememberSaveable(saver = LazyListState.Saver)` for scroll; per-tab state holders; enable `android:enableOnBackInvokedCallback="true"` for predictive back.
- iOS: navigation stack + interactive swipe-back; state restoration.
- Web: one history entry per meaningful step (`pushState`), modals don't add history unless they're pages; restore scroll on popstate.
