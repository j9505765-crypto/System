# LevelUp Web

Standalone browser version of LevelUp, matching the Android v3.5.0 screens
(Home wide/Table/Month, + Add/Edit form, Graph, Settings) with the v3.5.1
exact sizing/theme targets (16px page padding, 56px header, 14px cards,
42px buttons, 10px nav labels on the switcher, dark palette
#111318 / #1B1F27 / #222733 / #F5F6FA / #B4BAC7 / #929AAA / #8B7CFF / #343A46).

- Data lives only in this browser's localStorage (`levelup-web-v1`).
  Balance is always the sum of saved transactions. No account, no backend.
- Points rules match the Android app: rewards, missed penalties once per
  habit+date (or week), undo reversals, Count/Measure settlement,
  bad-habit avoidance/occurrence rules, manual corrections, and
  −25 every 24h while Balance is ≤ −1.
- Web data is **not** shared with the Android app automatically.
  Settings → Export/Import JSON backs up / moves this web data
  (web format, not the Android database).
- Reminders use browser notifications where supported and only fire
  while the webapp/tab is open. They are not Android alarms.
- Reset App asks twice, then erases all web data in this browser to a
  fresh empty state. It does not touch the Android app.

Publishing: `docs/index.html` is an identical publish copy of
`webapp/index.html` for GitHub Pages (source: main /docs).
Keep the two in sync when editing (`cp webapp/index.html docs/index.html`).

Live URL is enabled from the `/docs` folder on the `main` branch.
