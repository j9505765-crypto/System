# LevelUp — Personal Habit Tracker (Android v3.0.0)

LevelUp is a premium, offline-first Android habit tracker built with
Kotlin and Jetpack Compose. v3.0.0 is a full upgrade of the previous
System v1/v2 app: **same package `com.system.habits`**, same local data,
same install — just rebranded from System to LevelUp with a new
"Level Steps" launcher icon (colourful ascending staircase blocks on
deep charcoal). Upgrading from v2.0.0 keeps all habits, history,
Balance, transactions, settings and reminders.

Package: `com.system.habits` · Version `3.0.0` (`versionCode 3`) · minSdk 26 · targetSdk 34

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
  custom colours, icons and emoji. Habit reordering uses working
  Move up/down controls (there is no fake drag-and-drop claim).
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
- Encrypted automatic GitHub backup (~every 5 hours via WorkManager,
  approximate timing as Android requires) to your own **private**
  repository, with manual Backup Now / Restore, safety snapshot before
  restore, multiple historical versions, and no token ever hardcoded in
  the APK. Local Room database remains the primary storage.
- Local JSON export/import (now Backup format v3; v1/v2 files still import,
  with old "System" files accepted for compatibility).

## Data & migration

Room database v3 migrates safely from v1/v2 (adds tracking types,
categories, notes, schedule extensions). Existing reminder fields are
carried forward untouched. The package ID is unchanged, so this installs
as an update over System v2.0.0 with data intact.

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
- Live GitHub cloud backup still requires your own in-app connection
  (fine-grained token for a private repository, default `system-backups`);
  nothing is uploaded during development or by this release.
- Habit reordering is Move up/down, not true drag-and-drop.
- The icon picker is a curated AndroidX-core + emoji set, not a full
  proprietary icon library.
- Monthly schedules use day 1–28 to avoid month-length edge cases.
