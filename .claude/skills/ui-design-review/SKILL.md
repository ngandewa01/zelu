---
name: "ui-design-review"
description: "Full UI design pass or review of a whole screen, page or app (web, Android/Compose, iOS, Flutter, mocks). Use when designing, reviewing, polishing or redesigning complete screens; runs all the UI rule skills together."
---

# UI design review (umbrella)

This skill coordinates the UI skills. Detailed rules live in each skill: load each with the Skill tool and apply its rules and audit checklist. The only rules held here are the run order, the report format and the break-UI stress test.

## When it runs
- Designing a new screen, page or app UI from scratch.
- "Review / polish / clean up / improve the UI" of a whole screen or app.
- A redesign or a before-launch visual pass.
For a single narrow task (only spacing, one button, one shadow), use just that one skill.

## How to call it
- Whole umbrella: "run ui-design-review on <screen/app>", "full UI review of <screen>", or /ui-design-review <target>.
- Selected passes: "ui-design-review, only colour and spacing on <screen>" or "ui review without motion". Run just those passes in their normal order, same report format.
- One rule only: name the single skill ("check the shadows on this card", /elevation-shadows); only that skill runs.
- Modes: audit = report only, change nothing; fix = report, then before/after mock and approval, then code changes; new design = build from scratch applying every pass, flagging 60-30-10 at the start.

## Order of passes
Skip a pass only when it clearly doesn't apply, and say so.

0. **unslop: audit and direction.** List every slop sign with its location; choose the scope (full redesign, polish, or small refinements); confirm the five-line direction (product, character, world, moments, signature) with the user. Its tokens (radius, type scale, neutral palettes, icon and app-layout sizes), copy, chart and visuals rules are then used inside the passes below. Where unslop and a pass skill overlap, the pass skill's values win.
1. **color-60-30-10:** palette and colour balance (flag at the start that 60-30-10 is applied, so it can be overridden).
2. **spacing-8pt-grid:** layout, padding, gaps, component sizes.
3. **button-hierarchy:** primary / secondary / tertiary / destructive actions.
4. **Copy:** unslop's copy rules plus **design:ux-copy** for labels, empty states, errors and confirmations.
5. **Charts and data** (if the screen has charts, stat cards, dashboards or KPI rows): **dataviz** (chart form, colour ramp, marks, tooltips) plus unslop's chart and stat-card rules; 60-30-10 still governs the accent.
6. **elevation-shadows:** card, menu, sheet and dialog shadows.
7. **ui-motion:** transitions, press feedback, list entrances. Use **design-eng-workflows** (animation review, remove, find, choreograph) inside this pass. React/Next.js sites: also **react-bits** for hero text effects, animated backgrounds and micro-interactions, with its audit checklist.
7b. **icon-motion:** animated icons whose parts act out their meaning (tab icons, toggles, success ticks): one gesture per icon, 2-3 parts, one easing, no bounce, reduced-motion fallback.
8. **apple-design:** gestures, sheets, springs, momentum, materials, typography and native feel on phones, whenever the UI has touch interactions or should feel Apple-like.
9. **dark-mode:** only if the product has or needs a dark theme.
10. **anti-ai-look** (websites, landing and marketing pages only): Floor rules must pass before shipping; gate hits are fixed or justified. Its rules agree with the passes above (accent restraint, one primary button, elevation by lightness, ease-out without bounce). Concept visuals: consider **hairline** instead of drawn illustrations or stock art (one or two per page, themed to the accent, noted as a deliberate exception to the drawn-illustration gate).
11. **design:accessibility-review:** WCAG 2.1 AA: contrast, focus order and visible focus, keyboard and screen reader, touch targets (48dp Android, 44pt iOS), reduced motion, text scaling.
12. **Break-UI stress test** (rules below): feed worst-case data and report what breaks.

## How to run it
1. Inspect the real code, tokens or mock, not assumptions.
2. Run each pass's audit checklist. Record per pass: what is off, where (file/component), the fix.
3. Present one combined report table with columns Pass, Status, Issues found, Key fixes, and one row per pass run: Unslop audit and direction, Colour 60-30-10, 8pt spacing, Button hierarchy, Copy, Charts (or N/A), Elevation shadows, Motion (+ React Bits on web), Icon motion (or N/A), Apple design / touch feel, Dark mode (or N/A), Anti-AI-look (or N/A), Accessibility, Break-UI stress test.
4. Show one combined before/after mock covering all visible changes. When the user wants options to compare, use design-eng-workflows' prototype workflow (3-5 variants with a switcher).
5. Discuss and get approval before changing any code. Then change it through shared tokens and components (colour, spacing, radius, shadow, motion tokens; shared button components), applied to every similar component, not one instance. Follow **minimal-code** for every code change.
6. If a fix from one pass conflicts with another (e.g. a colour change breaks dark-mode contrast), call it out and resolve it in the report.
7. After a session with design corrections from the user, offer design-eng-workflows' learn-taste workflow to save them as rules.
8. Websites: when the site is about to go live, the **pre-launch-security-checklist** also runs (separately from this review).

## Break-UI stress test (pass 12)
Adapted from Emil Kowalski's break-ui skill (emilkowalski/skills, MIT). Adversarial: make UI that looks right with demo data fail with realistic worst-case data.
1. Map every rendered value and its real limit (schema, API, realistic examples). Use plausible values, not random junk: very long names, one-letter names, long corporate emails with no break points, missing/null fields, count of exactly 1, counts over 1,000, huge amounts (e.g. 1,00,00,000.99), long translated labels, broken avatar images, empty lists, single-item lists, very long lists.
2. Build one worst-case fixture and a dev-only "Demo data / Worst case" toggle. Change the data, not the markup or CSS.
3. Check at the real container width, at 320 px wide, at 200% zoom, in dark mode and RTL where relevant.
4. Look for: flex items shrinking or overflowing, text overflow, unbreakable strings, action buttons pushed off-screen, wrapping badges, bad initials, placeholder text showing for missing fields, wrong plurals ("1 items"), bad number/currency formatting, unreadable truncation, slow long lists, unescaped markup.
5. Truncation: wrap names; truncate roles and previews at the end; truncate filenames and emails in the middle; clamp card previews to a few lines; never truncate numbers or dates.
6. Report a table: Severity (Broken / Ugly / Fragile), field, worst-case value, effect, fix. Then decisions for the user, what held up, and where the toggle is. Fix only after approval.

## Navigation
For any app or multi-screen flow (not single static pages), run **back-navigation** alongside the apple-design / touch-feel pass: one step per Back, tabs return home first, guarded exit, discard prompt for unsaved work, state restored after process death, back arrow = system back = swipe. Add a "Back navigation" row to the report table.

## Adding new UI skills
When a new UI skill is created (typography, icons, forms, etc.), add it to the pass order above in the right place and add its row to the report table. Video and film styles (e.g. swiss-motion-film) are not UI passes and stay outside this umbrella.