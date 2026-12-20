# System — Personal Habit Tracker (Android v2.0.0)

System is a premium, offline-first Android habit tracker built with
Kotlin and Jetpack Compose. Deep-charcoal HabitKit-inspired cards with
pixel-style completion grids, a compact routine overview, statistics,
per-habit reminders, a personal points **Balance** economy for Good and
Bad Habits, and optional encrypted GitHub cloud backup. No account, ads,
subscriptions, social features or internet connection are required for
core features.

Package: `com.system.habits` · Version `2.0.0` (`versionCode 2`) · minSdk 26 · targetSdk 34

## Features

### V1 habit tracking (preserved)
- **Home** — habit cards with icon, name, optional description, historical
  completion grid, today's status/streak, one-tap complete/undo, reordering,
  add/edit/delete. Editing preserves history.
- **Add / edit habit** — name (validated), description, custom icon, custom
  colour, schedule (daily, selected weekdays, weekly frequency, custom
  every-N-days), targets, reminder on/off with custom time.
- **Habit detail** — current/best streaks, total completions, completion %,
  weekly/monthly progress, tappable month calendar, recent history, and a
  scoring card.
- **Overview** — every habit for a chosen date; day/week/month periods,
  date navigation and picker.
- **Statistics** — overall rate, totals, streaks, 7/30-day consistency,
  last-14-days chart, per-habit performance, and a Balance summary card.
- **Settings** — System/Light/Dark theme, accents, card density, sorting,
  notification switch, local JSON export/import, app info.
- **Reminders & persistence** — WorkManager notifications on scheduled
  days; Room + DataStore survive app close and restart.

### V2 Balance economy
- Compact **BALANCE pill in the top-right of Home** (red when negative).
  Tap it for the Balance screen.
- Every habit is **Good** or **Bad** (mandatory at creation; editable later
  with confirmation). Configuration changes apply to future events only —
  transaction history is append-only and never silently edited or deleted.
- **Good Habits:** user-set completion reward and missed-day/week penalty.
  Zero and very large values are supported (saturating `Long` math,
  comma-tolerant entry). Scoring starts on the habit's scoring-start day,
  so seeded/sampled past misses are never charged. Completing a missed day
  later appends a reversal correction instead of editing history.
- **Bad Habits:** user-set avoidance reward and occurrence penalty
  (e.g. −10,000 in a day is allowed). Penalty frequency is per occurrence,
  per day, or custom every-Nth occurrence. Occurrences are only ever
  recorded explicitly — never assumed because the app was not opened.
  Undoing an occurrence appends a reversal.
- **Automatic negative-balance charges:** at balance ≤ −1, −25 points every
  24 hours while negative (−1 → −26 → −51 → −76 …), stopping at zero or
  above. Persisted timestamps survive close/restart, missed launches catch
  up exactly once per elapsed interval with no duplicates, every charge is
  recorded, and the next charge countdown is shown on the Balance screen.
  An hourly WorkManager worker processes charges in the background.
- **Balance screen:** current balance, total earned, total deducted,
  today and this-month net, negative-charge status/countdown, append-only
  transaction history (description, habit, type, date/time, signed points),
  and manual corrections (non-zero, with optional note).

### Encrypted GitHub cloud backup (optional, off until connected)
- Local Room storage remains the primary database. GitHub is only a remote
  backup destination — backups never go into the public System source repo.
- In Settings → GitHub cloud backup, connect with your own fine-grained
  GitHub token (contents read/write on one **private** repo, default
  `system-backups`, created privately if missing; a public repo is refused).
  The token is stored only in AndroidKeyStore-encrypted storage on the
  phone — never hardcoded in the APK, never logged, never exported.
- Backups are AES-256-GCM encrypted containers (`app-backups/backup-*.json`
  in the private repo) with a SHA-256 checksum. The data key is wrapped by
  the device Keystore key and, if you set one, additionally by a
  PBKDF2-derived recovery passphrase (≥ 8 characters) — needed to restore
  on a new phone. Historical backups are kept; nothing is auto-deleted.
- Automatic backup via WorkManager (~every 5 hours; Android periodic work
  timing is approximate — this is the closest reliable behaviour Android
  permits), with CONNECTED or UNMETERED (Wi-Fi-only) constraints, backoff
  and retry when connectivity returns. Uploads are verified by size + Git
  blob SHA; failures never mark a backup complete and never touch the last
  good backup.
- **Backup now / Refresh / View backups / Restore** (confirmation dialog,
  automatic local safety snapshot first, never a silent overwrite) /
  **Disconnect**. Local JSON export/import remains available and never
  exports secrets or connection identity.

## Architecture

Single-activity Compose app:

- `data/` — Room DB v2 (migration 1→2), entities/DAOs, DataStore prefs,
  repository (mutex-guarded scoring, append-only transactions with unique
  idempotency keys, full snapshot/restore with ID remapping), JSON backup v2
  with v1 import compatibility.
- `ui/` — theme/components, `Logic.kt` (scheduling/streaks/progress),
  `BalanceLogic.kt` (pure fake-clock-testable scoring/auto-charge planning),
  screens: Home, Habit form, Detail, Balance, Overview, Statistics, Settings.
- `cloud/` — `BackupCrypto` (AES-GCM containers, PBKDF2, Git blob SHA),
  `SecureStore` (Keystore-encrypted secrets), `GitHubClient` (Contents API),
  `CloudBackupManager` + 5-hour WorkManager scheduler.
- `reminders/` — WorkManager habit reminders.

## Build & test

Requirements: JDK 17 and the Android SDK (API 34).

```sh
./gradlew testDebugUnitTest     # Logic, BalanceLogic (fake-clock 24h cases),
                                # BackupCrypto, Backup v1/v2, GitHubClient (localhost fake)
./gradlew assembleRelease       # signed (debug key, personal distribution) release APK
adb install app/build/outputs/apk/release/app-release.apk
```

The published release APK is signed with the debug key so it installs
directly; no production keystore is committed to this repository.

## Notes and limits

- First launch seeds five sample Good Habits with generated history; their
  scoring starts today, so no retroactive penalties are charged. Delete
  them anytime.
- Undoing a completion does not claw back already-awarded points (prevents
  toggle-farming); corrections are append-only transactions.
- Android does not guarantee WorkManager runs at the exact 5-hour mark.
- Live GitHub backup/restore requires your own in-app token connection to a
  private repo; sample/fake-server tests do not prove a live upload.
- Weekly habits count any-day completions toward the weekly target.
