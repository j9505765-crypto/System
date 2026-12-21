# LevelUp — Personal Habit Tracker (Android v3.4.1)

LevelUp is a premium, completely local Android habit tracker built with
Kotlin and Jetpack Compose. v3.4.1 is a corrections-only release on top of
v3.4.0 in the same codebase: **same package `com.system.habits`**, same local data,
same install. Upgrading keeps all habits, history, Balance,
transactions, settings and reminders — no database schema change.

Package: `com.system.habits` · Version `3.4.1` (`versionCode 9`) · minSdk 26 · targetSdk 34

## What's new in v3.4.1

- **Corrections only — same v3.4.0 design, layout and functionality.**
  Dark-mode text is brighter and comfortably readable everywhere (primary
  and secondary text, labels, numbers/points, placeholders and disabled
  controls), headings, titles, dialogs and the habit-form preview are
  right-sized to balanced phone proportions, and the current Balance now
  sits in a compact glass pill at the top-right of the shared header on
  every main screen — always the live sum of saved transactions, updated
  immediately on earn/deduct and correct after restart. The fixed points
  engine, reminders, local-only data and package identity are unchanged.

## What's new in v3.4.0 (carried over)

- **Screenshot-style home**: gear (Settings, with Balance & corrections) at
  the top-left, sort / multi-line progress graph / purple + at the top-right,
  no PRO button, and the three-view floating switcher at the bottom.

## What's new in v3.3.0

- **Habit engine / points fix (correctness first).** Marking a habit Done
  now credits its configured reward in the same atomic Room transaction as
  the completion row, and the displayed Balance is always the sum of the
  saved transactions — no separate cached value can drift. Undo appends an
  exact reversal, re-completion pays exactly once (double taps, restarts
  and recompositions cannot double-reward), and missed-day penalties apply
  once per scheduled habit/date, respecting grace, skip and pause.
  Count/Measure corrections (lowering a value, skip-after-done, converting
  a skipped day) now settle the ledger correctly too. Editing or
  reordering a habit no longer risks its history: updates use a true
  `@Update` instead of REPLACE, which previously cascade-deleted
  completions. A small glass points pill (+20 / −10 …) above the bottom
  navigation confirms the actual persisted delta; a failed save shows
  "Couldn't save — try again" instead of a false success. The negative
  -25-per-24h rule, Reset App, reminders, package ID and local-only
  operation are unchanged; there is no database schema change (still
  Room v3), so existing data upgrades in place.
- **Engine test suite.** 23 new Robolectric repository tests run the real
  Room database end-to-end (completion, undo/re-complete, missed and
  unscheduled days, grace/skip, weekly late reversal, config-change
  immutability, multiple habits, bad-habit rules, quantified up/down
  corrections, negative-balance charges, a DB-failure rollback via fault
  injection, restart/reopen persistence, Reset wipe persistence, and
  grid/statistics agreement), on top of the existing 49 unit tests.

## What's new in v3.2.0 (carried over)

- **Completely local.** All GitHub backup/sync functionality, settings,
  client code and background backup jobs are removed — there is no cloud
  backup, no synchronisation and no replacement cloud service. The app
  declares **no `INTERNET` permission**; habit tracking needs no network.
  On upgrade, only the old cloud-sync keys, stored secrets and the legacy
  backup job are cleaned up — existing local habits, history and Balance
  are untouched. Local JSON/CSV export and import still work offline.
- **Reset App** (Settings → Data & Reset, near the bottom): tapping it
  shows a warning first; only the second, clearly labelled destructive
  confirmation ("Erase everything") permanently deletes all habits,
  history, Balance points, transactions, categories, notes and
  preferences on the device and cancels their reminder alarms. The app
  then opens on a fresh empty dashboard, and nothing reappears after
  reopening. The reminder system implementation itself is unchanged.
- **Deeper UIverse design shortlist** (`docs/DESIGN_SHORTLIST.md`, 22+
  component areas with candidates compared) plus an inspectable
  token prototype (`docs/design-prototype.html`, documentation only).
  The unified HabitKit + glass + UIverse design system from v3.1.0 stays;
  a wider visual sweep follows approval of the prototype — no major
  structural changes were made unilaterally in this release.

## What's new in v3.1.0 (carried over)

- **Real-device UI fixes** (from the v3.0.0 phone screenshot): the habit
  completion grid is now a fixed 14×2 small-square matrix, front-padded
  with neutral cells for short histories — a habit created today shows
  27 small neutral squares + today, never one giant square. Bottom-nav
  labels render on one line ("Stats" short label, 10sp, no mid-word
  wraps). Points text sits on its own line under the GOOD/BAD badge so
  it never truncates. The yellow "+ Add habit" pill that covered cards
  is gone — a purple + button in the header adds habits, and the
  completion check button (now a rounded square) is never covered.
  Search is a compact 52dp field; All/Archived/categories/Categories
  are consistent scrollable filter chips.
- **Glassmorphism, performance-first**: one static ambient glow layer
  behind the app plus translucent glass card surfaces with thin light
  borders. No per-item backdrop blur, so scrolling and grids stay fast
  on mid-range phones.
- **Dashboard quick-complete**: today's scheduled habits listed on the
  Dashboard with one-tap complete/undo and tap-to-open detail.
- **Long-press drag reorder** on the Habits tab (Manual sorting,
  unfiltered list): drag a card by its handle to reorder; order
  persists. Move up/down menu remains as an accessible alternative.
- **Official icon**: colourful ascending steps with a glowing upward
  arrow (purple→blue→cyan→green→orange) on dark navy (`#070B1A`),
  generated for all launcher densities, adaptive icons (safe-zone
  foreground) and the splash screen. Recognisable down to 36px.

## Design notes (v3.1.0)

Researched against UIverse (uiverse.io: Buttons, Cards, Inputs, Toggle
switches, Loaders, Tooltips — `/styles` redirects to a 404, categories
were reached from the site sidebar) and mistranslated deliberately into
native Compose, not copied: UIverse elements are MIT-licensed per the
site ("100% Free for personal and commercial use"), but LevelUp uses
only the visual/interaction concepts, reimplemented originally in
Kotlin — no HTML/CSS or web assets are pasted in.

Chosen patterns, and why:

- **Primary actions** (Save, Add): one restrained purple pill/gradient —
  stand-alone standouts; UIverse's flashier multi-colour/glow buttons
  were rejected as noise. Secondary actions stay quiet glass/outline,
  destructive actions use the error colour and confirm first.
- **Icon buttons / FABs**: 48dp touch targets, purple + in the header
  instead of a floating pill (the v3.0.0 pill covered completion
  buttons on the user's phone).
- **Toggles/checkboxes/radios**: standard Material pill switches and
  radios — UIverse's novelty toggles sacrifice clarity.
- **Segmented controls**: HabitKit-style pill tracks already in use
  (Build/Quit, Yes-No/Count/Measure).
- **Text fields/search**: rounded dark outline fields; compact 52dp
  search with placeholder (no floating label eating height).
- **Cards**: HabitKit contribution grids stay primary; glass surfaces
  (translucent fills, thin light borders, one static ambient glow
  layer — no per-item backdrop blur) are applied consistently.
- **Progress**: grids/progress bars, not circular charts as the main
  visual.
- **Loaders/tooltips**: no decorative loading screens (local-first UI
  is instant); long-press semantics labels serve as the mobile
  equivalent of tooltips.

## What's new in V3

- **Dashboard** (new home tab) — today's scheduled/completed/pending/missed
  counts and daily %, Balance overview (current, earned/deducted/net today,
  recent transactions) and weekly/monthly progress with streaks.
  Classic / Compact / Split layouts, show/hide cards and reorder sections
  (working Up/Down controls) in Settings.
- **Six-tab persistent bottom navigation** — Dashboard, Habits, Calendar,
  Statistics, Balance, Settings. Bottom bar stays visible on detail screens.
- **Habit tracking types** — Yes/No, Count (target + unit, +/− and manual
  entry, progress ring/bar), Measure (decimal values toward a target),
  and Quit/Bad tracking.
- **Flexible schedules** — daily, selected weekdays, weekly frequency,
  monthly day (1–28), custom every-N-days, start/end dates, pause/resume,
  and skip-a-day (distinct from missed).
- **History grids** — GitHub-style square grids everywhere, a year view on
  habit detail, tap any historical date to view/correct it, distinct
  completed / partial / missed / skipped states.
- **Calendar tab** — month navigation, per-day indicators, correct past
  entries, set Count/Measure values, skip days, and per-date notes
  (preserved in backups). Future dates can hold notes but can't be marked.
- **Categories & organisation** — custom categories (create/rename/delete),
  filter chips, habit search, sorting, archive/restore (history kept),
  custom colours, icons and emoji. Habit reordering: long-press drag
  in Manual sorting plus working Move up/down menu controls.
- **Icon picker** — the New/Edit Habit form opens a full picker with
  Icon|Emoji modes, working search, and categorised grids (AndroidX core
  icons plus emoji sets for sports, food, nature/health and study).
- **Statistics** — Week/Month/Year/All filters, completion heatmap,
  best/most-missed habits, streaks, and Count/Measure totals with charts.
- **Streaks** — current/longest, milestones, weekly-aware streaks;
  rest days, paused and skipped days never break a streak.
- **Corrections & grace period** — a configurable grace period (Settings,
  0–30 days) delays missed penalties; skipped/paused/missed are distinct;
  bad-habit penalties only ever apply to occurrences you record yourself.
- **Sharing & export** — share a progress image, weekly/monthly text
  summary, habit-history CSV, transaction CSV and statistics JSON.
- **Home-screen widget** — today's list, daily %, Balance and a
  quick-complete button for the first due habit (updates on every change).
- **HabitKit-style interface** — deep charcoal, large rounded cards,
  colourful rounded-square selectors, a sticky-header New Habit sheet
  with segmented Build/Quit and Yes-No/Count/Measure controls, fixed
  purple Save pill, and the dashboard/grid presentations inspired by
  common habit-app layouts. Original implementation and assets only.
- **Pure black theme** joins System/Light/Dark.

## Preserved from V1/V2

- Good/Bad habit Balance economy exactly as before: per-habit completion
  rewards and missed penalties (Good), avoidance rewards and
  per-occurrence/per-day/custom occurrence penalties (Bad, including very
  large values such as −10,000), Count/Measure scoring rules
  (target-only, proportional, or target-plus-penalty).
- Negative-Balance rule unchanged: at −1 or below, −25 points every
  24 hours while negative (catch-up safe, never duplicated, stops at ≥0),
  with a live countdown on the Balance tab.
- Append-only transaction history — configuration changes are future-only
  and never recalculate history.
- **Reminders are completely unchanged** from V2 — same settings, same
  scheduling, same notifications (nothing was redesigned or replaced).
- **Completely local storage** (since v3.2.0): the Room database on the
  device is the only store. No cloud backup, no synchronisation, no
  account and no internet permission. Older backup files (v1–v3, including
  "System"-era files) still import; any old cloud-sync keys inside them
  are ignored.
- Local JSON export/import (now Backup format v3; v1/v2 files still import,
  with old "System" files accepted for compatibility).

## Data & migration

Room database v3 migrates safely from v1/v2 (adds tracking types,
categories, notes, schedule extensions). v3.2.0 and v3.3.0 make **no
database schema change** (still Room v3): upgrading the v3.2.0 release
only removes the old
cloud-sync preference keys, stored GitHub secrets, cached safety-backup
file and legacy backup job. Existing reminder fields are carried forward
untouched. The package ID is unchanged, so this installs as an update
with all local data intact.

## Build

```bash
./gradlew testDebugUnitTest assembleRelease
```

The published release APK is signed with the local debug key for personal
distribution so it is installable; no production keystore is committed.

## Honest limits

- No emulator/device verification was available in the build environment
  (no `/dev/kvm`, no attached device), so on-device scroll/animation feel,
  widget rendering and battery behaviour are **not** claimed as verified.
- Reset App on-device behaviour (tap-through, erase, reopen persistence)
  is implemented and code-reviewed here but still needs confirmation on
  the user's phone — no device/emulator verification was available in the
  build environment.
- Habit reordering is genuine long-press drag-and-drop under Manual
  sorting with an unfiltered list (persisted), with Move up/down kept as
  an accessible alternative.
- The icon picker is a curated AndroidX-core + emoji set, not a full
  proprietary icon library.
- Monthly schedules use day 1–28 to avoid month-length edge cases.

## LevelUp Web (browser)

A standalone web version matching the v3.5.1 screens (compact sizing, fixed 64dp bottom bar) is in `webapp/`
(publish copy: `docs/index.html`, served by GitHub Pages from `/docs`).
It keeps data only in the browser localStorage, uses the same points
rules, and does not sync with this Android app — see `webapp/README.md`.

