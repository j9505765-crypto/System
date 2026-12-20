# LevelUp — UIverse design shortlist (v3.2.0)

Researched on uiverse.io (homepage, Buttons 2023, Cards 1183, Inputs 320,
Checkboxes 343, Radio buttons 181, Forms 252, Patterns 285, Loaders 1220,
Tooltips 122; `/ranges` and `/styles` returned 404 and were reached via the
site sidebar/main navigation). No sign-in, no submissions, no assets
downloaded.

Licence approach: UIverse states "100% Free for personal and commercial use"
and "MIT License — All content (UI elements) on this site are published
under the MIT License." LevelUp nevertheless takes **only visual/interaction
concepts** and recreates them originally in Jetpack Compose. No HTML/CSS,
no web code and no UIverse assets are copied into the Android project.

## Shortlist: area -> candidates considered -> chosen -> why

| Area | Candidates considered | Chosen | Rationale |
|---|---|---|---|
| Primary button | (1) restrained purple pill/gradient, (2) neon glow CTA, (3) multi-colour animated CTA | (1) single purple gradient pill | Stands out for Save/Add without noise; glow/multi-colour rejected as flashy per brief |
| Secondary button | (1) quiet glass/outline, (2) heavy gradient, (3) flat text-only | (1) quiet outline/glass | Clear hierarchy below the primary; large targets |
| Destructive button | (1) error-colour filled + confirm, (2) red text button, (3) no colour | (1) error-filled (Reset App) | Must be unmistakable and distinct from primaries |
| Icon buttons / FAB | (1) 48dp header icon buttons, (2) floating pill over content, (3) tiny 32dp icons | (1) 48dp header actions | The v3.0.0 floating pill covered cards on the real phone (screenshot A1945388); header actions never overlap content |
| Glassmorphism buttons | (1) translucent fill + soft border, (2) strong backdrop blur everywhere, (3) solid opaque | (1), used sparingly | Premium feel; per-item backdrop blur rejected for scroll performance on mid-range phones |
| Gradient buttons | (1) one purple gradient for primary only, (2) gradients on every button | (1) | Restraint; avoids the "collection of copied components" look |
| Modern cards | (1) dark glass card + thin light border, (2) heavy gradient panel, (3) flat dark card | (1) translucent surface (alpha ~0.86) + 1dp border | Consistent glass language, readable text, cheap to render |
| Glass-effect cards / dashboard panels | (1) glass card with contribution grid inside, (2) card-per-statistic grid, (3) circular-chart cards | (1) | HabitKit structure stays primary; grids are the visual focus, not charts |
| Habit cards / contribution grids | (1) small-square contribution grid (14x2 compact matrix), (2) progress bars only, (3) circular progress | (1) | Matches supplied HabitKit screenshots; renders correctly from day one (v3.1.0 real-device fix) |
| Input fields | (1) rounded dark outline fields, (2) floating-label tall fields, (3) underline fields | (1) | Compact, mobile-first; labels above fields save vertical space |
| Search bars | (1) compact 52dp rounded field, (2) oversized pill field, (3) icon-only expanding search | (1) | The v3.0.0 oversized search was a reported defect |
| Toggle switches | (1) standard Material pill switch, (2) novelty illustrated toggles, (3) checkboxes for on/off | (1) | Clarity and platform familiarity; novelty rejected |
| Checkboxes / radios | (1) standard Material radios for single-choice settings, (2) custom illustrated radios | (1) | Settings are single-choice groups; standard controls are unambiguous |
| Segmented selectors | (1) HabitKit-style pill track (Build/Quit, Yes-No/Count/Measure), (2) dropdown menus, (3) radio lists | (1) | Matches reference screenshots; context shown only for the selected segment |
| Dropdowns / selection menus | (1) full-width tappable rows opening pickers/dialogs, (2) native spinners, (3) overflowing menus | (1) | Reminder/category rows in the reference are summary rows that open working pickers |
| Navigation bars | (1) persistent 6-tab bottom bar, one-line 10sp labels, (2) 3-icon floating pill, (3) hamburger drawer | (1) | V3 section navigation is the approved structure; the screenshot pill is a view-switcher style only, never the primary nav. Labels must never wrap mid-word (A1945388 defect) |
| Tabs / navigation indicators | (1) selected-state pill/icon highlight in the bar, (2) animated sliding indicator, (3) top tabs | (1) | Simple, fast, no layout jump |
| Dialogs / confirmations | (1) rounded dark AlertDialog, destructive action error-filled with explicit label, (2) generic confirm, (3) multi-step wizards for simple actions | (1) | Reset App uses two explicit steps; deletes confirm once |
| Bottom sheets | (1) modal screens/sheets with drag handle + sticky header (icon picker, new habit), (2) full-screen replacements losing context | (1) | Matches reference modal pattern; back preserves form values |
| Loading animations | (1) none / instant local UI, (2) playful loaders, (3) skeleton screens everywhere | (1), tiny progress indicator only for real work | Local-first data is immediate; decorative loaders add nothing |
| Progress indicators | (1) contribution grids + thin progress bars, (2) circular rings as main visual, (3) animated counters | (1) | Grids carry the story; rings appear only as a secondary detail stat |
| Tooltips | (1) long-press semantics content descriptions, (2) hover tooltips, (3) always-visible hint text clutter | (1) | Hover does not exist on touch phones |
| Calendar / date selection | (1) monthly grid with coloured day indicators, (2) native date-picker dialog only, (3) list-based history | (1) | Matches HabitKit calendar feel; tap a day to correct it |
| Colour pickers | (1) grid of colourful rounded squares, selected = double outline, (2) hex input, (3) slider palette | (1) | Directly from the supplied screenshots; obvious selected state |
| Sliders | (1) steppers (+/- with value) for grace days, (2) continuous sliders for small integers | (1) | Exact values matter for penalties/grace; steppers cannot mis-set |
| Achievement / reward elements | (1) streak counts on the habit card/detail, (2) badge walls, (3) confetti | (1) | Useful information, no gamification clutter (excluded in V1 scope) |
| Empty / error / confirmation states | (1) icon + plain-language message + one working action, (2) blank screens, (3) raw error text | (1) | Self-explanatory recovery ("This habit is no longer here" -> Back) |
| Micro-animations | (1) subtle completion/button feedback, (2) springy novelty animations, (3) none at all | (1) | Satisfying without flicker or layout jump; kept lightweight |

Rejected across the board: neon/glow-heavy tiles, cartoon sticker styles,
multi-colour novelty controls, and overly animated components (childish or
performance-hostile on a mid-range phone).

## Design-system tokens (as implemented)

- Surfaces: deep charcoal/near-black background; cards are translucent
  (`surface` at ~0.86 alpha) with a 1dp light border and large corner radii
  over ONE static ambient glow layer (two radial gradients). No per-item
  backdrop blur anywhere in lazy lists/grids.
- Accent: user-chosen accent colour (default teal) + the fixed purple
  primary for Save/Add actions; habit colours are per-habit identities.
- Typography: Material hierarchy, secondary text kept readable, bottom-nav
  labels forced to one line at 10sp.
- Spacing/radii: consistent 12-16dp screen padding, 52dp search, 48dp icon
  touch targets, large rounded cards/inputs/buttons.
- Motion: short, subtle transitions only; no flicker, no layout jumps.

## Prototype

`docs/design-prototype.html` is a small, inspectable, phone-width mock of the
token system (primary/secondary/destructive buttons, glass habit card with a
contribution grid, input, switch, segmented control, bottom navigation) built
from these tokens. It is documentation only — not shipped in the APK — so the
direction can be approved before any wider visual sweep. **No major
structural/functional change from this shortlist has been applied beyond the
already-approved v3.1.0 system plus the v3.2.0 Settings glass/destructive
refinements; a full sweep follows the owner's approval of the prototype.**
