# Changelog

All notable changes to YAPT are documented here.

Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versioning: [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

The implementer agent adds entries to `[Unreleased]` in every PR (dev workflow step 5).
The human promotes `[Unreleased]` → a versioned heading when cutting a release.

---

## [Unreleased]

### Added
- **German translation** (#1005, technical ADR-0045) — the whole UI is available in German (`values-de/strings.xml`, a machine-drafted translation for maintainer review); other device languages keep English. What's New and the Play listing stay English (#1041). `lintDebug` now fails on `MissingTranslation`/`ExtraTranslation`, so every new English string needs a German entry or `translatable="false"`; `GermanTranslationParityTest` also checks placeholders, plural quantities and array sizes. Locale audit: exact dates (`DateUtils.formatDate`/`formatWeekdayDate`/`formatMonthYear`, the Calendar day sheet and month header, the watering chart's dates) now use the locale's field order via `DateUtils.localizedPattern(skeleton)` (e.g. "30. Okt. 2023"), and the plant-card / custom-reminder countdown ("Overdue by 2 days", "In 3 days") moved from hardcoded English in `DateUtils.formatCountdown` to resources via the new `countdownText()`. The care-reminder notification channel's name and description now come from resources too. No schema change.
- **Trips nobody waters** (#1079, product ADR-0091) — a trip now asks **Who waters?**: A sitter or Nobody. With nobody there is no sitter rhythm or visit planning; a **Trip plan** (from Settings and the Home banner) shows what to water before leaving, covering the whole trip, and what will need water on return. Logging opens on the last day at home. Switching a trip to Nobody removes its planned visits. **Edit dates** is now **Edit trip**. Existing trips stay sitter trips. DB version 24 and backup schema 27.
- **Collection insights page** (#1004, product ADR-0092) — Settings → Overviews → **Collection insights** summarises the last 30 days: plants watered late at least twice (opens the Water tab; away trips, dormancy and seasonal intervals are taken into account), care completed per type, and active health issues with how long they have run (opens the Issues tab). Empty sections say there is nothing to act on; hidden and archived plants are excluded. Read-only, no schema change.

### Fixed
- **An early watering after a trip can teach the interval again** (#1078, product ADR-0093) — a watering gap that overlaps an Away mode trip now counts when the plant needed it and the gap is no longer than the interval: "Why now?" is asked on Plant Detail, Home, Plant List and Calendar, "Soil was already too dry" is offered on Log watering, and "The plant needed it" shortens the interval as it would without a trip. Late, unanswered, sitter and bulk waterings around a trip still change nothing, and waterings already logged are not re-evaluated. No schema change.

## [0.44.0] - 2026-12-01

### Added
- **Care home-screen widget** (#923, product ADR-0088) — a resizable (from 2×2) Jetpack Glance widget shows how many plants need watering now (Overdue + Today, the same count as Care's watering headers) and lists them under Overdue / Today / Tomorrow. Tomorrow's watering is listed but not counted. It covers only watering and the combined water-and-fertilize task, read from Care's own queue (`TodayCareRepository.observeQueue()` mapped by `careWidgetState()`), so hidden and archived plants never appear. Tapping a plant opens its Plant Detail on that task's tab (Water, or Fertilize for the combined task); tapping the header opens Home. It has a first-use state and a "Nothing to water today" state, uses YAPT's light/dark palette, and refreshes on the system's 30-minute cycle for now; instant refreshes and the Watered / Not now actions follow. New dependency: `androidx.glance:glance-appwidget` and `glance-material3` 1.2.0. `MainActivity` now reads all launch intents through `Intent.appDeepLink()`. No schema change.

### Changed
- Robolectric unit tests now run on API 35 (the app's targetSdk) instead of API 33, and the redundant per-class `sdk` pins are gone; Dependabot ignores `android-all-instrumented` `>= 16` (#1070, technical ADR-0048)
- **Water tab shows the basics first** (#1038, product ADR-0090) — the interval card leads with the switch, slider, seasonal hint and confidence; seasonal strength/Pin, the dormancy window and cadence, and the seasonal curve moved into a collapsed **More options** section at the bottom of the same card. The section starts collapsed on every visit and never opens by itself; its header lists every non-default value (e.g. "Dormant Nov–Feb · Custom strength") and wraps rather than truncating. Strength and dormancy get their (i) help icon here. The card now has one way into the explanation sheet and no text link: the confidence row's "Why?" and the full-width "Why this date?" button are gone, and the confidence row itself, marked by a trailing ">", opens the sheet (a plant with no confidence row yet reaches it from the 💧 line or the seasonal hint). The sheet is now titled **"Schedule details"**, and the click label TalkBack reads for the row, the 💧 line and the hint is "Open schedule details" (`watering_explanation_click_label`, replacing `why_this_date_button`). Presentation only, no schema change.
- **The Care tab is now Home** (#944, product ADR-0089) — the first root tab's label, top-bar title and "leave it out of / back to" hint copy say Home, with `Icons.Filled.Home` selected / `Icons.Outlined.Home` unselected instead of the checklist icon. Plant Detail's "Home" tab is now **Overview**. Descriptive "care" copy, internal identifiers (`Screen.Today`, route `today`, `Today*`) and `PlantDetailTab.HOME` are unchanged. No schema change.
- **Adding a plant is a four-step guided form** (#943, product ADR-0086, technical ADR-0044) — **Add plant** and Add-from-Propagate now walk through Name and location, Photo, Care and Review ("Step N of 4", progress bar, announced to TalkBack) instead of one long form. Only the name is required, checked when leaving step 1; care reminders stay off unless switched on. The Care step shows watering and fertilizing, and a collapsed **More options** section holds dormancy, watering strength/pin and repotting (it opens by itself when a propagated plant copied a non-default value there; collapsing keeps the values). The Review step holds the optional notes and a summary whose lines jump back to their step, including any non-default More options setting, and **Add plant** there is the single save. Back (arrow and system) goes one step back; on step 1 it asks to discard when anything was entered. The draft, current step and More options state survive process death (`SavedStateHandle`). Edit Plant stays the single form. The form state is now one `uiState` StateFlow changed through setters (typed text stays synchronous), and the "Plant name is required" message moved to `strings.xml`. No schema change.
- **Add Plant explains itself** (#1039, product ADR-0087) — each wizard step shows a short intro under its title (the Photo intro replaces the old hint), and the fertilizing "Active in" seasons, Seasonal strength (which also explains Pin), Dormancy window, Repotting reminder and Prefer repotting in get an (i) icon that opens a short explanation. The same icons appear in Edit Plant. New reusable `InfoTooltip`; Plant Detail is unchanged. No schema change.
- Dependencies: the Gradle wrapper moved from 9.8.2 to 9.9.3 — within the existing 9.x line, so no user-visible change (#1037, #1053, #1068)
- Dependencies: Compose BOM 2026.09.00 → 2026.11.01 (Compose 1.13), which requires `compileSdk` 37.1 — now set via AGP 9's `release(37) { minorApiLevel = 1 }`; `scripts/cloud-setup.sh` reads that form and installs `platforms;android-37.1`. targetSdk/minSdk unchanged, no user-visible change (replaces #1054)
- Build tooling: KSP 2.3.12 → 2.3.14, kotlinx-serialization 1.11.0 → 1.13.0, MockK 1.14.11 → 1.14.12, Robolectric 4.17 → 4.18.1, and CI's `actions/setup-java` 6.2.0 → 6.3.0. AGP stays on 9.4.1: 9.5.x breaks two instrumented back-press tests, so Dependabot skips it for now. No user-visible change (#1036, #1047, #1048, #1057)
- CI: three sources of flaky failures are gone — two quick-log test fixtures now turn the seasonal curve off so they no longer fail on certain dates (#1060), Robolectric runs offline from a Gradle-resolved API 33 jar instead of downloading from Maven Central at test time (#1064, technical ADR-0046), and instrumented tests first clear any system "not responding" dialog that would steal focus (#1059, technical ADR-0047). No user-visible change (#1063)

## [0.43.0] - 2026-11-14

### Changed
- **The sitter PDF has visit pages only** (#1030, product ADR-0085) — the "Please don't water these" pages of resting plants are gone from the PDF and from Share as text, and the share caption no longer mentions pages to leave dry. A resting plant the owner ticks in the picker still lands on the visit pages; the picker's Resting section and the "+ N resting" summary count are unchanged. No schema change.
- **"Why this date?" shows one manual-edit row per day** (#799, product ADR-0082) — repeated manual watering-interval edits on the same day merge into a single "Recent adjustments" row (e.g. 7 → 12) instead of pushing other events out of the list, as long as nothing else was logged in between. No schema change.
- **One watering-suggestion gate** (#968, internal, no behaviour change) — the "does the suggested interval differ
  from today's effective interval?" check now lives only in `WateringSuggestionGate`. `AdaptiveWateringObservation`
  and Plant Detail's suggestion dialog both call it, and Plant Detail's silent apply commits the effective value the
  observation already computed instead of re-deriving it. A new test fails if the two sides ever disagree.

### Added
- **Automatic local backups** (#1001, product ADR-0081, technical ADR-0043) — Settings → Backup & Restore has an
  **Automatic backups** switch. Pick a folder (Storage Access Framework, permission persisted), choose **Daily** or
  **Weekly** (default), keep the last **3 / 7 / 14** (default 7) and whether to include (optimized) photos. A unique
  periodic WorkManager job writes `yapt-backup-YYYY-MM-DD.yapt` through the unchanged export, skips runs when nothing
  changed, and prunes only YAPT's own older files after a successful write. The status line shows the last backup,
  "N photos skipped" or "Folder unavailable, choose again"; a notification (own channel, ID `-3`) appears on the second
  consecutive failure or at once when the folder permission is lost. Settings are device-local and not part of `.yapt`
  files, so there is no schema bump.
- **A plant can follow its own seasonal watering strength** (#700, product ADR-0084) — Add/Edit Plant and the Water
  tab have one **Seasonal strength** control: **App default**, **Custom** (Mild, Standard or Strong) or **Pin**,
  which replaces the old "Pin interval" switch (a pinned plant stays pinned). Pin and Custom exclude each other.
  A plant on Custom keeps its strength even if the global setting is Off, and the Water tab's curve preview, the
  due date, the "Why this date?" season row and the learner's de-seasonalised gaps all use the plant's own strength
  through one resolver. Changing the strength keeps the base interval and logs no adjustment; only today's effective
  interval moves. Custom has no Off, since that is exactly what Pin does. Room migration 22 to 23 (nullable column);
  backup schema 26.

### Fixed
- **Before you leave leaves out plants you rescheduled today** (#1019, product ADR-0083) — a plant whose active
  reschedule (including a notification Skip) was made today is in neither **Water today** nor **Check the soil** and
  is not brought forward, whatever its new date; it counts under "other plants can wait". Adds the nullable
  `wateringDueDateOverrideMadeAt` column (DB 22, `MIGRATION_21_22`) and backup schema v25. Existing reschedules have no
  timestamp and are listed by their due date as before.
- **Quick-logging a watering no longer undoes an edit made at the same moment** (#872) — logging water or liquid
  fertilizer from Care, Plant List or Calendar, and applying or dismissing an interval suggestion there, wrote the
  whole plant row back from the screen's copy. A setting changed on Plant Detail just before (or while) the write
  ran, such as notes or the fertilizing interval, could silently revert. These writes now touch only the watering
  columns they change (confidence, base and effective interval, the reschedule override, the bootstrap's reset
  anchor), and a backdated watering learns from a fresh read of the plant. No schema change.

## [0.42.1] - 2026-11-07

### Fixed
- **Before you leave no longer suggests plants already watered today** (#1018) — on the last day at home, a plant
  with a watering logged today is in neither **Water today** nor **Check the soil**, even when its interval is short
  enough to come due again before the first visit (e.g. a 3-day plant with a 10-day sitter rhythm). A second watering
  would be rejected as a same-day duplicate anyway. A line under the lists ("3 already watered today") counts them,
  separately from "N other plants can wait", so plants just logged with **Log N as watered** leave the lists at once.
  Plants rescheduled today are still listed; that is #1019.
- **Before you leave rows open the plant** (#1018) — tapping a plant in the last-day lists or the lead-in **Hold for
  your last day** list opens its Plant Detail page; on the last day the checkbox ticks and unticks it (TalkBack: a
  checkbox labelled with the plant name, and the row as a button with an "Open plant details" action). The hold list
  stays read-only: nothing can be ticked or logged from it.

## [0.42.0] - 2026-11-04

### Added
- **Set any gallery photo as the cover** (#511, product ADR-0080) — the full-screen photo viewer has a **Set as cover**
  star next to the trash icon (shown selected and disabled on the current cover). Choosing it closes the viewer and
  shows "Cover photo updated"; the current cover's thumbnail carries a star badge. A photo added afterwards still
  becomes the cover. No schema change.
- **How sure the app is about a watering schedule, on the Water tab** (#510) — the watering-interval card now has a
  row under the slider with a five-bar meter, the level (**Still learning**, **Getting there** or **Dialed in**, the
  same labels as the "Why this date?" sheet) and "Each watering you log fine-tunes this date". Tapping it (**Why?**)
  opens "Why this date?". It is hidden for a plant the app has never adapted. Plant cards are unchanged.
- **Edit or delete a planned sitter visit** (#993, product ADR-0079) — in Settings, a planned visit from today on is
  tappable to reopen Plan a sitter visit on that day with its saved list, and has a menu with **Edit** and
  **Delete**. Delete asks first, removes the visit and its plants, and writes no care log; those plants may come up
  again on the next visit. Past, confirmed and didn't-happen visits are unchanged. Moving a visit isn't offered:
  delete it and plan the new day.
- **Choose exactly which plants go on the sitter's list** (#979 parts 2 and 3, #981, #982, product ADR-0077) — Plan a
  sitter visit now shows the Plants tab's cards (always in selection mode, no long-press, quick-log buttons,
  fertilizer line, issue badge or due-status colours) in three collapsible sections built from the suggested list:
  **On this visit** (expanded, ticked), **Not on this visit** and **Resting** (collapsed, unticked, with a one-line
  hint). Tapping a card ticks or unticks it, the summary and notes follow, and rows never move between sections.
  Room chips (All, rooms alphabetically, No room) filter all three sections without changing a tick (sticky
  selection, product ADR-0063); a chip shows the selected-plants dot when a ticked plant is in that room, and the
  summary counts ticks across all rooms. Each card shows its room, the projected date (or "Dormant" for a resting
  plant) and **Missed last time** / **Longer than usual** labels in neutral colours. **Share list (PDF)** and
  **Share as text** moved to a bottom bar so they are always reachable. Only ticked plants are shared and saved; a
  ticked resting plant goes on the visit pages and off the "don't water" pages. The selected room chip lives in
  the ViewModel in memory only.

### Fixed
- **Deleting a cover photo no longer leaves a dangling cover or skips Photo-tab photos** (#323, product ADR-0078) —
  deleting the cover now moves it to the newest remaining `plant_photos` or `PHOTO`-log photo (other logs' photos are
  never promoted), or clears it when none remain. Previously a deleted PHOTO-log cover kept pointing at the removed
  photo, and a Photo-tab-only plant cleared its cover even when other photos remained. Deleting a whole PHOTO care-log
  entry follows the same rule.
- **In Plants selection mode, tapping a card's right edge now selects it** (#990) — the hidden quick-log buttons were
  still composed as disabled `IconButton`s, and a disabled `clickable` still consumes the pointer down/up, so taps and
  long-presses over that strip (about 48 dp wide, two per card) reached neither the button nor the card's selection
  toggle. While selecting, `PlantCard` now shows `QuickLogButtonsPlaceholder` (same-size spacers, no pointer input or
  semantics) instead, so the card keeps its height and the whole card toggles. `QuickLogButtons` loses its unused
  `enabled` parameter. New instrumented tests tap the strip for real (`PlantCardSelectionModeTest`,
  `PlantListScreenTest`), since the #450 test only checked semantics.

### Changed
- **New app icon: "Dew Y"** (#984) — a white water drop holding a small Y of two leaves on a SageGreen background,
  replacing the old leaf. Themed icons (Android 13+) now get a dedicated monochrome layer (the drop with the Y cut
  out) instead of the full-colour fallback, and reminder notifications use the same mark (new
  `drawable/ic_notification.xml`, replacing `ic_plant_placeholder`). The sitter-list PDF header band shows the new
  mark too (`drawable/ic_yapt_leaf.xml` is now `drawable/ic_yapt_logo.xml`). The adaptive-icon XMLs are consolidated
  into `mipmap-anydpi-v26/`.
- **The sitter list is branded and lightly themed, with watering tips** (#978, product ADR-0065) — every PDF page now
  opens with a SageGreen header band holding the white YAPT mark (new tight-viewport `drawable/ic_yapt_logo.xml`) and
  "YAPT", room headers are SageGreen with a rule, and plant tiles are rounded WarmCream cards, all on a white page so
  it still prints cleanly (colours from `Color.kt`). Page 1 shows a fixed "Watering tips" box (four one-line tips);
  resting pages never do. Every footer gains `Made with YAPT · github.com/LocNgu/YAPT-Yet-Another-Plant-Tracker`
  (printed text, no link or QR). **Share as text** starts with the same tips and ends with the branding line.
  `SitterPdfLayout.paginate` now plans page 1 with a shorter body (`FIRST_PAGE_BODY_HEIGHT`), so it fits one tile row
  fewer. Nothing is written to the database.
- Instrumented Compose tests now use the non-deprecated `createComposeRule` from `androidx.compose.ui.test.junit4.v2` (#350).

## [0.41.0] - 2026-11-01

### Added
- **Before you leave opens a week before a trip, with a Hold for your last day list** (#969, part 2 of 2, product
  ADR-0076) — the screen, and the **Before you leave** button on the Care banner and in Settings, is now available from
  `AWAY_BANNER_LEAD_DAYS` (7) days before the trip through the last day at home, from the dates alone (never from when
  the trip was saved); it stays closed on the trip's first day and while away. Before the last day it shows a read-only
  **Hold for your last day · N** list: plants that come due before you leave, can wait until the last day and would
  then last the whole trip, under the Care section header with the real due date on each row, no ticks and no log
  button. With nothing to hold it says "Nothing to hold. Come back on <date> for your last-day plan." The hint says
  they can wait until the last day and may need water again during the trip if watered sooner; it does not claim Care
  lists them, because a hold's due date can still be a few days ahead. The last day at home is unchanged. It is a
  suggestion only: no due date moves and nothing is written to a plant row or a log. Watering a held plant from Care,
  Plant List or Plant Detail is an ordinary watering through the unchanged reason gate (on schedule from its due date
  through the last day, so no "Why was it late?"; earlier it may ask as usual). `AwayModeUiState.isLastDayAtHome` is
  replaced by `canOpenBeforeYouLeave`. No migration or backup change.
- **Fertilizing reminders pause for 30 days after a repot** (#965, product ADR-0074) — the fertilizing due date is
  now `max(usual due date, repot day + 30 days)` for both fed and never-fed plants, then shifted out of inactive
  seasons as before. It is derived from the newest REPOT log (no migration or backup change), holds even if you
  fertilize after the repot, and Plant List and Calendar now agree with Care and Plant Detail. The Fertilize tab
  shows "Paused after repotting until <date>" while it applies. Propagating has no effect.
- **Propagate: log cuttings, divisions and offsets, and keep track of plant families** (#960) — a new **Propagate**
  tab on Plant Detail (after Prune) lists the plant's propagations and logs a new one with the shared date sheet. It
  is log-only: no interval, reminder or Care task. Any number of propagations per day are accepted. Logging one lowers
  the plant's watering confidence by 2 (never below 0, at most once per plant per day, and not at all when the plant
  has not started learning), so the next waterings re-tune the interval faster if its needs changed; the "Why this
  date?" sheet lists it as "propagated — relearning faster". The base interval, due date and learning are otherwise
  untouched, and a repot plan is never cleared. After saving, a dialog offers **New plant** (Add Plant prefilled with
  the species, room and "<Parent> (cutting)", already linked, with a read-only "Propagated from" line and the parent's
  care settings copied in: dormancy, the fertilizing reminder, repotting seasons, the pin switch and the watering
  reminder starting at the parent's interval for today; the repotting reminder, repot plan, learned watering, notes
  and photo are not copied, and everything stays editable), **Existing plant** (a searchable picker) or **Not now**. A
  **Family** card on the tab shows "Propagated from" (or **Link parent…**) and the children (with **Link existing
  plant…** and **Add new plant**); rows open the relative, a long-press offers **Unlink**, and archived or hidden
  relatives are labelled. Deleting a parent just unlinks its children. The expanded tab strip now has nine tabs, so
  the last one sits on its own row. DB 20 (`plants.propagatedFromId`, self-referencing, `ON DELETE SET NULL`); backup
  schema 24 (restore applies links in a second pass and drops dangling or cyclic ones). A family-tree screen is a
  follow-up. See product ADR-0073.

### Changed
- **Before you leave lists plants like the rest of the app** (#970) — **Water today** and **Check the soil** now use
  the Care section header (tap to collapse) over Plant List-style rows with the plant's photo (or the usual
  placeholder), name, room when set and due date. Each row is still one tick, announced with its name, room, due
  date and tick state, and the bottom **Log N as watered** button, the default ticks and which plants appear where
  are unchanged. The new shared `PlantDueRow` (read-only when it has no tick) and `CareGroupHeader` are reused by the
  **Hold for your last day** list.
- **Before you leave also lists plants that would need water during the trip** (#969, part 1 of 2, product ADR-0076) —
  on the last day at home, **Check the soil** now also lists (unticked) plants that would otherwise come due inside
  the trip and are at least 70% through their interval, so they can last the whole trip without the sitter. A plant
  qualifies only if its own effective interval is at least the trip length (a plant due on the trip's last day counts)
  and its next watering is after the first visit, so it isn't already listed; resting, unscheduled, hidden, archived
  and never-watered plants are left out. Water today, the ticks and the "can wait" count are otherwise unchanged. It
  is a suggestion only: no due date moves and no plant row is written. Learning follows the existing rules (a
  watering at least 85% through its interval is an on-schedule nudge; between 70% and 85% it is
  `WATER_NOT_ATTRIBUTED`). The pure **hold for your last day** rule is shown by the lead-in list below.
  No migration or backup change.
- **Add Care Log drops the Amount field and the optional photo** (#442, product ADR-0075) — editing a log no longer
  shows an **Amount** field; Notes covers it, and Water and Fertilize logs hint "e.g. watering amount" in Notes. The
  photo block (label, preview, Take photo / Choose from gallery) now appears only when editing a **Photo** log, which
  still needs a photo and still updates the cover; the "Photo (optional)" label, the add-photo icon and its
  photo-source sheet are gone from every other type. A photo that a non-Photo log already carries is kept untouched
  on save (no thumbnail, no way to clear it here), so it stays in the gallery. DB 21 (`MIGRATION_20_21` rebuilds
  `care_logs` without `amount`, since `DROP COLUMN` needs SQLite 3.35 and minSdk is 26): existing amounts are
  discarded, not copied into Notes. `.yapt` backups drop the field too; the schema stays 24 and older backups that
  carry `amount` still restore (unknown keys are ignored).

## [0.40.0] - 2026-10-28

### Added
- **Care shows a "Watered today" section** (#939) — once the day's watering is done, Care no longer starts straight at
  Watering · Tomorrow. **Watered today · N** lists each plant watered today (a water-and-fertilize log counts) as a
  compact row of round photos with a check badge and the plant's name, newest first. It sits right after Watering ·
  Today (first when nothing is overdue or due), is sticky and collapsible like the other sections, and shows five
  photos plus a **+N** circle that expands the row (**Show less** folds it back). Tapping a photo opens that plant's
  Water tab. With no tasks left, the row sits above the "You're all caught up" message; with nothing watered and
  nothing due today but tomorrow tasks, a plain "Nothing due today" line sits above Watering · Tomorrow. No schema or
  backup change. See product ADR-0071.

### Changed
- **What's New is shorter and folds older releases away** (#958) — the sheet now opens with only the newest release
  expanded (after an update that skipped releases, the auto-shown sheet opens every release newer than the stored
  `LAST_SEEN_VERSION_CODE` instead, so nothing skipped is hidden; a fresh install and Settings open only the newest);
  every other release shows just its version header, and tapping it expands the entries (any header,
  including the newest, toggles; several can be open at once). The open set is per sheet-open and never persisted, so
  each open starts fresh, and a collapsed release composes none of its content. The header is
  a button row with heading semantics, an Expanded / Collapsed state description and an Expand / Collapse click
  label, like Care's section headers. Every entry is now one plain-language sentence (aim ~100 characters), and
  `WhatsNewContentTest` fails any entry over 120 characters, any multi-sentence or multi-line entry, and any entry that
  uses internal vocabulary (issue numbers, ADR, base interval, horizon, override). All released entries in
  `WhatsNewContent.all` and `WhatsNewLegacyReleases.kt` were rewritten once by hand to this style: related bullets
  merged, internal-only items dropped, release 0.20.1 (a build-pipeline fix only) removed, every other release kept
  under its version code and name. On-screen labels are now quoted ("Not now", "Soil was still moist"), component
  jargon ("chip", "bulk actions", "tabbed layout") replaced with what the user sees, and four layout-polish or
  developer-only entries dropped (0.25.1's margins, 0.21.0's Developer section, 0.12.1's dialog-button width, 0.7.1's
  temp-file clean-up). Entries were checked against each release's section here: two filed under the
  wrong release moved, and two that duplicated a later release's entry were dropped. `CHANGELOG.md` is unchanged
  history and stays the detailed record; What's New is no longer a mirror of it. New writing rule in
  `.claude/rules/whats-new.md`. See product ADR-0072.
- CI: `android.yml` now also runs on pushes to `develop`. `setup-gradle` writes its cache only on the default branch, so
  the Gradle cache had never been populated and every job started cold; `develop` runs now write it and PR, release-PR
  and `main` runs restore it. A newer `develop` merge cancels the older run. `org.gradle.caching` is on, and `Test` tasks
  stay non-cacheable because several tests depend on the date and clock. No user-visible change (#941, technical
  ADR-0039)
- CI: the job graph is now parallel. The `Build & Test` job is gone (the debug APK is uploaded from `Instrumented Tests`
  instead), so `Unit Tests & Lint` and `Instrumented Tests` run side by side. On a push to `main` the signed release APK
  is built by `Build Release APK` in parallel with the tests, and a separate `Publish GitHub Release` job (the only one
  with write permission) creates the release only when all three succeeded. CI's `assembleRelease` skips AGP's
  lint-vital tasks because `lintRelease` runs just before. No user-facing change (#951, technical ADR-0040)
- CI: `Instrumented Tests` now runs in two shards, each on its own emulator, and builds its APKs while the emulator boots
  instead of after. `Unit Tests & Lint` runs Detekt, the unit tests and lint in one Gradle call. A change to
  `android.yml` now also runs the instrumented tests on its PR. No user-facing change (#952, technical ADR-0041)
- Dependencies: AndroidX DataStore (`datastore-preferences` and `datastore-preferences-core`) moved from 1.2.1 to 1.3.0
  and the Gradle wrapper from 9.8.1 to 9.8.2 — both within their existing lines, so no user-visible change (#947, #948,
  #949)

## [0.39.0] - 2026-10-23

### Changed
- **Edit Plant's watering slider shows today's interval too** (#928) — like Plant Detail, the "Water every N days"
  slider now starts at the interval the schedule is using today, with a plain "Adjusted for winter · base 8 days" line
  under it when the season moves it off the base. Pin interval pins the number you see. See product ADR-0070.
- **Care section headers stay pinned while you scroll** (#931) — the title of the section you are in sticks to the top
  of the grid (below the Away banner) until the next section's title pushes it off. Tapping it collapses the section
  and scrolls so the collapsed header is the first thing on screen; a second tap expands it.
- **Care's Watering is three flat sections, and the upcoming window shrinks to tomorrow** (#931) — "Watering" is no
  longer a parent with "Today" / "Next 3 days" sub-groups: the sections read **Watering · Overdue · N**,
  **Watering · Today · N** and **Watering · Tomorrow · N**, all top-level and collapsible on their own. Only watering
  (and the combined water-and-fertilize tile) looks ahead to tomorrow; fertilizing, issue treatments, custom
  reminders, repotting and photos show only what is overdue or due today. The empty state now reads "You're all
  caught up. Nothing is due today and no watering is due tomorrow." Sitter and Away flows that widen the horizon
  are unchanged. See product ADR-0069.

### Fixed
- **Saving a plant in Edit Plant without touching its watering interval no longer reschedules it** (#928) — the
  interval is only re-anchored (and a "Watering interval edited" entry only written) when you actually move the
  slider to a different number.

## [0.38.1] - 2026-10-21

### Changed
- **Plant Detail shows today's watering interval, not the one saved at the last edit** (#927) — the 💧 line under the
  plant's name reads e.g. "💧 Every 9 days · winter (base 8d)", and the Water tab's interval card, slider and its
  screen-reader description use the same live value, with an "Adjusted for winter · base 8 days" line that opens
  "Why this date?". Pinned plants and Off amplitude show the plain interval; dormant plants show "💧 Dormant" or
  "💧 Every 3 weeks · dormant". Tap the 💧 line or the "Adjusted for" line to open "Why this date?". Add/Edit Plant is
  unchanged for now (#928). See product ADR-0068.

### Fixed
- **Releasing the Water-tab interval slider without moving it no longer rewrites the schedule** (#927) — a commit
  equal to the live interval is now a full no-op (no base re-anchor, no `updatedAt` bump, no audit row), and a
  "Watering interval edited" entry is only written when the season-neutral base actually changes.

## [0.38.0] - 2026-10-19

### Added
- **"Soil was already too dry" when logging a watering** (#838) — the Log watering date picker has an optional
  checkbox, shown while the picked date is on schedule or early and hidden for a late watering or a gap that spans
  dormancy or an Away trip. Ticked, the watering saves "the plant needed it", so the interval can shorten even when
  you watered right on time, and an early watering skips "Why now?". Water & fertilize gets the same option.

### Changed
- **Care's Water and Water & fertilize menu items open the Log watering picker** (#838) — the long-press actions no
  longer log at once; they open the same date picker as Plant Detail (one confirm tap, backdating possible), then go
  through the usual on-schedule, dormancy, Away and "Why now?" checks. See product ADR-0067.

## [0.37.0] - 2026-10-18

### Added
- **Confirm your sitter's visits after the trip** — from your first day back, Care offers the visits you planned but
  never confirmed ("2 sitter visits to confirm"), oldest first, for 14 days after your last away day or until each
  one is answered. It opens the same checklist as before: every plant ticked, untick what the sitter skipped, then
  Continue, or **The visit didn't happen**, which logs nothing and isn't offered again. Waterings are dated on the
  visit day, skip a plant already watered that day (and say so), ask no "Why now?", send no post-watering reminder
  and stay out of how YAPT learns each plant's interval, so a plant the sitter watered isn't overdue when you
  return. Settings → Away mode now lists the current or latest trip's visits with their state and lets you confirm
  a planned one at any time, during the trip or after it.
- **Hide a plant without moving it to the Graveyard** — **Hide plant** on Edit Plant (below the notes) takes a living
  plant out of the Plants list, Care, reminders, the Calendar, the Watering and Repotting overviews and the away-mode
  sitter lists, including **Please don't water these**. A snackbar offers **Undo**, and the app returns to the Plants
  tab without assuming it was on the back stack. Settings gets a **Hidden plants** row, shown only while at least one
  plant is hidden, that lists them with an **Unhide** button and opens Plant Detail on tap (care can still be logged
  there). When every plant is hidden, the Plants tab says so and points to that page. Hiding keeps all history, photos
  and schedule data and changes no learned interval; moving a hidden plant to the Graveyard unhides it. The hidden state
  is stored in the database (migration 18 to 19) and in backups (schema 23); older backups import with every plant
  visible (#915, product ADR-0066)
- **A plant-sitter list for your trip** — trip setup now asks **How often should a sitter come?** (every 4, 5, 7, 10
  or 14 days) and shows, for each rhythm, how many plants would go longer than usual (at least 1.5 times their
  usual interval, assuming everything due is watered on your last day at home). YAPT recommends the longest rhythm
  with nothing flagged, lists the plants a chosen rhythm would stretch, and writes the text to ask your sitter
  ("Could you come about once a week? The first time by Wed, Oct 7."). On your last day at home **Before you leave**
  splits the plants into **Water today** (due before halfway to the first visit, ticked) and **Check the soil**
  (unticked), and one tap logs the ticked ones as watered with no "Why now?" and no effect on learning. While
  away, **Plan a sitter visit** (Care banner and Settings) takes a day (Today, Tomorrow or a date inside the trip)
  and a rough gap to the next visit, then lists the plants due by that visit or before halfway to the next, leaning
  dry on a tie. A summary card shows the count, room counts and resting plants, and warns about plants missed last
  time, plants going longer than usual, listed plants with no photo and look-alikes (same name and room, no photo).
  **Share list (PDF)** builds an offline photo list grouped by room, with a tick box, a **Missed last time** tag
  and a last page **Please don't water these** for resting plants; **Share as text** is the fallback. Before
  planning the next visit a checklist confirms the last one (untick what the sitter skipped, or say it didn't
  happen); Back skips it and the next list assumes it was watered. Nothing here edits a plant directly: the
  waterings it logs go through the usual quick-log path (#899, product ADR-0065)
- **Away mode — plan a trip and pause reminders** — a new Away mode section in Settings (always visible, even with
  notifications off) lets you plan a trip on a date-range picker, edit its dates, cancel it before it starts, or tap
  **I'm back** when you return early (the last day becomes yesterday, or the trip is removed if it hadn't really
  begun). Each invalid trip says why: a last day in the past, more than 90 days, overlapping another trip, or another
  trip already planned. On every away day no care reminder is sent, per plant or combined, and the notification
  shade is cleared; reminders resume by themselves the day after the last away day, and the "drain the saucer"
  reminder after you water yourself is unchanged. Starting or ending a trip refreshes today's reminders at once.
  Nothing about your plants changes: due dates, intervals and confidence stay as they were, so anything that came
  due while you were away simply shows as due or overdue when you are back. Sitter visits that fall outside an
  edited or shortened trip are removed, and the count is shown (#898, product ADR-0065)
- **A Care banner while you are away** — "Away until Oct 21 · reminders paused" with an **I'm back** button, and from a
  week before a trip starts a note saying when reminders will pause; it appears and disappears at midnight without
  restarting the app (#898, product ADR-0065)
- **Waterings logged during a trip no longer skew the adaptive interval** — a watering whose gap overlaps your away
  days is left out of the learned interval the way a dormancy gap is: the interval doesn't move, no "Why now?" prompt
  appears (on Care, Plants, Calendar or a backdated Plant Detail watering), and "Why this date?" shows "away — not
  counted" (#897, product ADR-0065)

## [0.36.0] - 2026-10-15

### Added
- **A Watering overview in Settings** — a new row in a new Overviews section, right after Repotting overview (which
  moves there from Backup & restore), opens a read-only page showing how
  often every plant needs water: a count line and a proportion bar, then groups for every 1–3, 4–7, 8–14 and 15+
  days, plants resting for the winter (a paused plant reads "Watering paused", one on a reduced winter cadence shows
  it), and plants with no watering schedule. Each row shows the photo, name, room, "every N days" and when watering
  is next due; a group over five plants shows five and "Show all N", and tapping a row opens the plant's Water tab.
  The intervals follow today's season, and the page updates as you log waterings, edit plants or change the seasonal
  watering setting (#901, product ADR-0064)

### Fixed
- **Plant List multi-select now keeps your selection when the room filter changes** — switching room chips, sorting
  or searching while selecting no longer changes what is selected. Room chips holding selected plants show a small
  dot (and announce "Contains selected plants"), so you can see where hidden selections are. Select all adds the
  visible plants without dropping hidden ones, and bulk Water, Fertilize, Prune and Repot now log every selected
  plant, hidden ones included, instead of silently skipping them (#449, product ADR-0063)
- **Turning developer mode off now resets feature flags in the same write** — the switch-off and the reset of every
  flag to its default are one atomic settings write, so the app being killed at the wrong moment can no longer leave
  a flag on while developer mode reads as off (#527, product ADR-0042)

## [0.35.0] - 2026-10-07

### Added
- **A Home tab on Plant Detail** — a plant now opens on Home, the first tab, instead of Water. It carries the
  same Water and Reschedule buttons as the Water tab (with the Rescheduled chip that reverts a deferral), one
  Fertilize button (labelled "Water + Fertilize" for a liquid-fertilizer plant, never two combined buttons), and a
  summary of Last watered, Next watering and, when fertilizing is on, Last fertilized and Next fertilizing, with
  relative text plus the date. Suspended or dormant schedules read "Dormant" instead of a stale date, a dormant
  watering cadence shows its due date, and a plant that was never watered or fertilized says so. The care history
  sits at the bottom of Home. Every button runs through the Water and Fertilize tabs' own handlers, so duplicate
  guards, date pickers and reason prompts behave the same (#530, product ADR-0060, amending product ADR-0043 and
  technical ADR-0018)
- **A Prune tab on Plant Detail** — pruning gets its own tab behind the arrow, right after Repot (Home · Water ·
  Fertilize · Photo, then Repot · Prune · Reminders · Issues). A Prune button opens the same date picker as Repot
  (today by default, editable); confirming logs one prune and shows a snackbar, cancelling logs nothing. The tab
  shows how many prunings there are and when the last one was, lists just this plant's prune entries with edit and
  delete, and says so when there are none. There is no notes field and no same-day duplicate check. Prune entries
  still appear in Home's care history, and a `?tab=PRUNE` link opens the tab with the row expanded (#532 part 2,
  product ADR-0043)

### Changed
- **The full care history now appears only on a plant's Home tab, and the Water tab lists its own waterings** —
  the combined care history used to repeat under every tab. It now sits at the bottom of Home alone, where Pruned,
  Note, Photo, Misted and reminder entries still appear. The Water tab shows a "Recent watering" list of just its
  waterings (five, then "Show more"), with the same edit and delete buttons; with no waterings it shows nothing
  extra, since the chart already says so. The Water tab no longer has its own misting list; misting entries show in
  the Home tab's care history. A brand-new plant now shows its "No care logged yet" message once, on Home, instead
  of under every tab (#530, product ADR-0060, amending technical ADR-0018)
- **Repot moved behind the tab-row arrow** — the collapsed row reads Home · Water · Fertilize · Photo and the
  expanded row adds Repot · Reminders · Issues, at the same tab width. Opening a plant from a Care Repot task or the
  Repotting overview still lands on Repot with the row expanded; collapsing while on a hidden tab now returns to
  Home. The arrow's attention dot also appears for an overdue repot (a plan whose season has ended counts), as it
  already did for an active issue or an overdue reminder (#530, product ADR-0060)
- **The Water tab no longer has its own "Water + Fertilize" button** — for a liquid-fertilizer plant that button now
  lives on Home and the Fertilize tab only, so each tab shows one combined button at most; the Water tab keeps just
  Water and Reschedule (#530, product ADR-0060)
- **The Fertilize button no longer needs a fertilizing schedule** — a plant with no fertilizing interval now shows
  Fertilize (or Water + Fertilize for a liquid-fertilizer plant) on Home and the Fertilize tab, so an occasional
  feeding can be logged without setting up a reminder first. It uses the same date picker, same-day duplicate guard
  and liquid pairing as before. Home's summary still shows the Fertilizing rows only when an interval is set (#532,
  part 1 of 4)
- **Misting can no longer be logged; existing mist entries stay in your history** — Add Care Log no longer offers
  Mist when you add a care entry, and the plant list's multi-select bar no longer has a Mist action. Mist entries you
  already logged still show in a plant's Home care history, where you can edit or delete them, and still appear as
  markers on the watering chart. Editing one of those entries shows "Misted" as its read-only type and keeps it
  (see the Add Care Log change below). Nothing is converted or removed, and backups with mist
  entries restore unchanged. The demo plants no longer include a mist entry (#875, product ADR-0061, amending product
  ADR-0022 and product ADR-0060)
- **The + button on Plant Detail is gone, and Add Care Log only edits** — new care entries now come only from a
  plant's tabs (Water, Fertilize, Photo, Repot, Prune and a reminder's Mark done). Add Care Log opens only from a
  log's edit button, always titled "Edit Care Log". The row of care-type chips is replaced by the entry's type,
  shown as a read-only header, so an edit can no longer change a log's type or turn an old Note, Misted, Checked or
  Custom entry into something else; its date, notes and photo can still be edited, as can a watering's "plant
  needed it" flag and amount, and a fertilizing's type and amount. Saving a Photo log still needs a photo, a
  same-day duplicate is still refused, and snackbars on Plant Detail sit at the bottom edge again. A new entry's
  notes, amount or flags can now be added only by editing it afterwards (#532, part 3 of 4, #883)
- **Notes can no longer be logged as their own entry; existing Notes stay in your history** — with the + button and
  the care-type picker gone, nothing creates a Note any more, and the demo plants no longer include one. Notes you
  already logged still show in a plant's Home care history, where you can edit or delete them, and backups with
  Notes restore unchanged. Free text goes in a log's notes field, a reminder or an issue instead (#532, part 4 of 4,
  product ADR-0062, amending product ADR-0038, ADR-0043, ADR-0060 and ADR-0061)

### Removed
- **Dead watering-suggestion path in Add Care Log** — the edit-only screen no longer observes WATER logs or hands a
  suggested watering interval back to Plant Detail through `savedStateHandle`; `QuickLogUseCase` is now the only
  caller of `AdaptiveWateringObservation.observe()`, which loses its `isEditMode` parameter and the form-only gap
  source. Internal cleanup with no user-visible change; quick-log behaviour is unchanged (#532, part 4 of 4,
  technical ADR-0037, superseding technical ADR-0006 and technical ADR-0033)

### Fixed
- **The Repot tab's "Next repot due" date ignored your repots** — Plant Detail worked out the next repot from the day the plant was added instead of from its latest Repot log, so after repotting it kept showing the old date (and, with the new tab-row attention dot, could flag a freshly repotted plant as overdue). It now counts from the latest repot, like Care, Plant List and the daily notification (#530)
- **A quick second action on Plant Detail could silently undo the first** — applying, dismissing or undoing a suggested watering interval, reverting or applying a reschedule (and undoing that), changing the cover photo (taking, adding or deleting one), and editing the dormancy window each saved the whole plant from a snapshot that could still predate a change made a moment earlier, so tapping one right after another setting (the pin switch, an interval edit, a watering that cleared a reschedule) could quietly put the older value back. Those actions now share one lock with the interval, season, pin and liquid-fertilizer settings and read the plant fresh inside it, and the single-field ones (reschedule revert, cover photo) update only their own field. Plant Detail's reminder photo now goes through the same all-or-nothing save as the Plants, Calendar and Care reminders. The same race can still affect the adaptive watering-interval bookkeeping inside quick-water, quick-fertilize and quick-repot and the Calendar/Plant List copies of apply/dismiss, tracked as a follow-up (#872) (#808, technical ADR-0036, amending product ADR-0050)

## [0.34.0] - 2026-10-01

### Changed
- **Settings is now a tab in the bottom bar** — the bar reads Care · Plants · Calendar · Settings, so Settings
  is one tap away from every tab, including Care, which had no way to reach it. The gear icon on the Plants top
  bar is gone, and Settings no longer has a back arrow (system Back from it returns to Care). While a backup
  or restore is running the bar's tabs are disabled so you can't leave the progress dialog; they come back
  when it finishes. Restoring a backup still lands on Plants with its message (#855, product ADR-0058)

### Added
- **Repotting overview — see which plants haven't been repotted in a long time** — a new Settings row, right after
  Plant Graveyard, opens a page listing your active plants by how long ago they were last repotted. Pick Never,
  1+ yr, 2+ yr, or 3+ yr (2+ yr to start, and the page remembers your last choice); a plant that was never
  repotted is measured from the day you added it, so a new plant doesn't read as neglected, while Never lists
  every plant with no repot logged. Plants with a planned repot sit in their own Planned group on top under every
  chip (an ended plan is marked Overdue) and are left out of the list. Each row shows the photo, name, room, and
  "Last repotted March 2023" or "Never repotted · added March 2023". Tap a row to open its Repot tab; long-press
  (or use TalkBack's actions) for Repot… / Plan repot… — or Repot… / Change plan… / Clear plan on a planned
  plant — and the page updates in place. The Settings row counts the plants your saved chip matches. It works
  whether or not a plant has a repotting reminder, and it never adds anything to Care or notifications (#525,
  product ADR-0059)
- **Plan a repot for a season, and choose the seasons your recurring repotting should land in** — the
  Repot tab has a new Plan repot button: pick one of the next four seasons (for example Winter 2026, Spring
  2027, Summer 2027, Autumn 2027) and the plant reads "Planned: spring 2027" with Edit and Clear. A plan
  needs no repotting reminder, wins over the recurring date even when that is earlier, is due for the
  whole season and overdue only once the season has ended, and clears itself when you log a repot. It
  also appears in the Care tab and the daily notification. With the repotting reminder on, Add/Edit Plant
  gains season chips (all four selected by default): the recurring date then snaps to the first day of the
  nearest preferred season instead of an off-season month — last repot June 2025, every 2 years, spring
  only reads March 2027. Without a plan the Repot tab also shows the next repot date and any preferred
  seasons. Both are unset by default, so every existing repotting date stays exactly as it was (#809,
  product ADR-0057)

## [0.33.0] - 2026-09-29

### Added
- **Search the plant list by name or species** — a search icon in the Plant List top bar expands into an inline field that filters the list as you type, matching accented characters folded to their plain form (e.g. "grun" matches "Grünlilie"). It composes with the active room filter and sort option, shows a dedicated "No plants match" message when nothing fits, and resets on app restart (#512, product ADR-0055)
- **Tapping a plant in the Care tab now opens its Plant Detail on the matching tab** — Watering opens Water,
  Fertilizing and combined water-and-fertilize entries open Fertilize, and Repotting, Photos, custom reminders
  and issue treatments open their own tabs (revealing the second tab row when needed). Every other entry point still opens on Water (#843)
- **A new Care tab turns every due care item into one queue, and it is now the first tab and the screen the
  app opens on** — work through watering, fertilizing, repotting, custom reminders, linked issue
  treatments, and optional progress photos due Overdue through the next three days. Tasks are grouped by
  type with watering first (then issue treatments, fertilizing, reminders, repotting, photos). Actions
  reuse the existing care flows, and the queue rolls over at local midnight while the app stays open. The
  tab order is now Care · Plants · Calendar (#836, product ADR-0054)
- **Care is now a grid of plant photos, with watering split by date and a long-press menu for quick
  actions** — every task is a square plant tile, two to four per row depending on the screen width, and
  Watering is split into Overdue, Today, and Next 3 days. Section headers show how many plants they cover
  and collapse when tapped; they reopen when the app restarts, so a forgotten collapse can never hide
  tomorrow's care. Tiles no longer show due dates. Tap a tile to open the plant; long-press it for just
  that task's actions — Water, Reschedule, Fertilize, Repot, Mark done, or Take photo — which screen readers also get as tile actions
  (#842, product ADR-0056, amending product ADR-0054)
- **Deleted photos now free up storage instead of leaking forever** — a background sweep now reclaims camera-capture and restore-output image files once nothing in the database references them anymore (a deleted plant's cover photo and care-log photos, a deleted gallery photo, a second `.yapt` restore's leftover files from the first). Runs daily and right after a delete or restore; in-flight captures and gallery-picked photos are never touched (#736, #559, technical ADR-0031)

### Fixed
- **The "Cared for today" plant list and Calendar's due/overdue grouping now refresh right at midnight** — previously they kept showing yesterday's snapshot (e.g. a plant watered yesterday still listed as "cared for today," or Calendar's today/overdue groupings staying stale) until some unrelated change like a new care log or switching a filter forced a recompute. A shared day-change ticker now triggers the recompute on its own, self-correcting even across a device sleeping through midnight (#550)
- **Calendar's photo reminder now also records the photo in the plant's care history** — taking a photo from the Calendar reminder used to add it to the plant's gallery and cover only, while the Plants list and Plant Detail reminders also logged a Photo entry in care history; all three now save the same way, in one transaction (#836)
- **Due dates could land a day early right after a daylight saving time change** — watering, fertilizing, repotting, custom reminder, and reschedule/skip-watering due dates advancing by N days now always land on the correct calendar day, including across the once-a-year "fall back" transition where a local day is 25 hours long instead of 24 (#733, technical ADR-0034)
- **Backdating a watering in Add Care Log no longer teaches the schedule from the wrong gap** — a forgotten watering entered between two existing ones is now measured from the watering just before it, instead of from the two most recent waterings on file, which had nothing to do with the entry. A watering backdated before every existing one no longer adjusts the schedule at all, the same as the Plant Detail "Log watering" picker. Entries for today and a plant's first-ever watering behave exactly as before (#673, technical ADR-0033, amending technical ADR-0030)
- **A camera photo is no longer silently lost if Android recreates the app while the camera is open** — the in-flight capture target now survives Activity recreation (low memory, a configuration change, or "Don't keep activities"), so the photo still reaches Add Care Log, Add/Edit Plant, Plant Detail, and the Plant List/Calendar photo reminders, and a cancelled capture still deletes its temporary file (#706)
- **Phone-to-phone transfer on Android 12+ was silently moving nothing** — a mismatched internal backup rule file meant the platform rejected the whole transfer before any of your plants, history, settings, or photos could copy over. Transfer now works fully. Google's own cloud backup stays intentionally off on Android 12+ to keep YAPT's no-cloud approach — use a `.yapt` export for an off-device copy there. Android 8–11 behavior is unchanged (#824, product ADR-0053)

---

## [0.32.1] - 2026-09-25

### Fixed
- **Selected filter chips now read as "on" everywhere in the app** — the Plant List room filters, Add Care Log's care-type, fertilizer-type and "plant needed it" chips, the watering history time-range chips, and the watering reason sheet's options all now show a green fill when selected, instead of a dusty grey-brown in light theme (which made unselected chips look more "on" than selected ones) and an off-palette grey-purple in dark theme. Dark theme's plant-card and calendar badges also pick up an on-palette earth-brown instead of that grey-purple fallback (#814, product ADR-0052, amending product ADR-0051)
- **Fertilizing season chips no longer read backwards** — selected seasons now show a green fill instead of a muted grey that looked unselected (unselected chips, which had the only green in them before, are unaffected). The last remaining selected season chip stays enabled and selected instead of greying out unexplained: tapping it wiggles, buzzes, and shows a snackbar explaining that at least one season must stay active. The current season is now marked with a small dot instead of text crowding the chip label, with the wording still available to screen readers (#813, product ADR-0051, amending product ADR-0049)
- **Backup exports were missing archived plants and could silently drop unreadable photos** — an archived plant, its care history, photos, custom reminders, issues, and watering adjustments are now included in every `.yapt` export and restore archived; a photo whose source can no longer be opened (a lapsed gallery permission, a deleted image, an un-synced cloud photo) is now skipped instead of leaving a broken reference after restore, and the export success message now reports how many photos were skipped (#743)
- **A photo readable at export time but not by the time it was actually copied into the backup could still leave a dangling reference on restore, and wasn't counted as skipped** — export now opens and copies each photo in a single pass instead of a separate probe step, so this window can no longer occur for new exports, and every failure is counted. Restoring an older backup (or a zip corrupted after export) that still has this issue now resolves the affected photo to nothing instead of writing a broken reference into the database (#817)

---

## [0.32.0] - 2026-09-24

### Added
- **Interval sliders now have −/+ stepper buttons for exact 1-unit nudges** — watering, fertilizing, and repotting on Add/Edit Plant, watering and fertilizing on Plant Detail's inline cards, and the dormant watering cadence slider all gained flanking decrease/increase buttons alongside the existing slider, plus a light haptic tick while dragging across a step. Buttons are disabled at each range's bounds, each has a setting-specific accessibility label, and the slider announces its current value after every change — including on Add/Edit Plant, which now also gets a live spoken value. On Plant Detail's watering/fertilizing cards, a burst of stepper taps now coalesces into a single save and a single history entry after a brief pause, rather than one for every tap, and that pending save is never lost even if you navigate away right after tapping (#531, product ADR-0048/product ADR-0050)
- **Optional watering during dormancy** — a plant's dormancy window can now keep the existing full pause or use a fixed 1–12 week watering cadence. The dormant cadence ignores seasonal/adaptive interval changes, appears normally in due lists, Calendar, notifications, and “Why this date?”, and is preserved in `.yapt` backups; fertilizing remains paused (#785, product ADR-0046/product ADR-0047)
- **Fertilizing active seasons** — choose which of Spring, Summer, Autumn, and Winter a plant fertilizes in, at its one existing interval; an inactive season is never due or overdue, and re-entering an active season makes the plant due that day rather than "overdue by months." Seasons follow the device timezone's hemisphere and default to every season, so existing plants are unchanged. Add/Edit Plant and Plant Detail's Fertilize tab share the same inline, always-editable season chips (at least one must stay selected), `.yapt` backups preserve the choice, and a configured dormancy window independently pauses fertilizing reminders on top of this (see Changed below) (#286, #795, product ADR-0049, superseding product ADR-0045's four separate per-season intervals, which never shipped in a release)

### Changed
- **A plant's dormancy window now pauses fertilizing reminders as well as watering** — in 0.31.0, dormancy only suspended watering and fertilizing stayed on its normal schedule. A plant inside its dormancy window no longer counts as due or overdue for fertilizing: it drops out of the daily care notification's fertilizing reminders, the Plant List's Fertilizing due sort groups it under Dormant, and Calendar omits its fertilizing dates inside the window. The plant card's fertilizing label now shows Dormant in the neutral colour instead of a countdown, matching the watering label, and becomes active again once the window ends. Repotting and custom reminders are unaffected (#286, #802, product ADR-0049)

### Fixed
- **Rapid fertilizing season-chip taps on Plant Detail could silently lose a selection** — tapping two season chips in quick succession could drop the first tap's change when the second landed before Room echoed the first write back. The season selector now reports only the tapped season rather than a full replacement set, and Plant Detail applies it to a freshly read plant row inside the same lock already serializing the watering/fertilizing interval writes (product ADR-0050) — the liquid-fertilizer and pin-interval switches on the same tab share that fix too, so none of the three can undo each other or a concurrent interval edit. The "at least one season must stay selected" rule is now checked against that freshly read set rather than a possibly-stale cached one. This never reached a release — found in review on the 0.32.0 release PR before it shipped (#804)

---

## [0.31.0] - 2026-09-22

### Added
- **Per-plant dormancy window** — give a plant start and end months (Add/Edit Plant, or the Water tab's settings on Plant Detail) during which its watering reminders pause; the window may wrap the new year (e.g. Nov–Feb). A watering whose gap spans the dormancy window no longer teaches the adaptive model or asks why it was off schedule, and the first watering after dormancy lowers the model's confidence by one step rather than resetting it. The dormancy window is included in `.yapt` backups (#759, #760, #761, #762, product ADR-0044)
- **Dormancy is visible across watering surfaces** — a plant inside its configured dormancy window appears under a Dormant group in the Plant List's watering due sorts and in today's Calendar sheet, with a separate Calendar badge that does not inflate the count of plants due for care. Its watering chip says Dormant, and "Why this date?" says the watering schedule is suspended instead of presenting the stored due date as active. Fertilizing remains on its normal schedule, and dormancy exclusion/exit events appear in Recent adjustments (#763, closes #699)

### Changed
- **Adaptive watering now uses one observation path for quick logging and the Add Care Log form** — dormancy, bootstrap, confidence, and adjustment rules are shared so fixes apply consistently to both entry points (#780, technical ADR-0030)
- **Plant Detail's per-action tabs (Water, Fertilize, Repot, Photo, Custom Reminders, Issues) are now the only layout** — the older single-page layout (one long scroll of chart, photo gallery, and care history) is gone, along with the tappable watering/fertilizing stat chips it showed at the top. Every action those chips offered is still available: Water and Reschedule are always-visible buttons on the Water tab (Water works even for a plant with no configured watering schedule), and Fertilize has the same always-visible button on its own tab. Custom Reminders and Issues, previously always shown, now live behind their own tabs — collapsed by default alongside Water/Fertilize/Repot/Photo, with a badge on the expand toggle when either has something needing attention. Tap the toggle to see all six tabs at once (#704)
- **Rescheduling a watering no longer asks why, and no longer teaches the adaptive model anything** — tapping "Reschedule watering" now opens the date picker directly (Today/+1/+2/+3 days/Custom date), instead of first asking "Why put it off?" The "Soil still moist" answer used to log a `CareType.CHECK` entry and adjust the watering model's confidence; it no longer does either — a reschedule now only ever moves the due date, and all learning comes from the next actual watering, which already asks its own "why" when it's off schedule. The notification's "Still moist" action is removed for the same reason (Watered/Not now remain); existing `CareType.CHECK` history rows are kept but no longer shown in Plant Detail's care history list (#738)
- **Photos now take substantially less space in YAPT and, when requested, its backups** — new camera captures are resized to at most 1920 px on their longest side and re-encoded as 80% quality JPEGs, and existing in-app camera captures receive the same optimization once after updating. Backup export now offers an optional "Optimize photos" checkbox that compresses the copies placed in the backup—including gallery photos—without changing the originals in the system gallery; it starts unchecked so normal backups retain original fidelity. Orientation and PNG transparency are preserved, unsupported formats remain unchanged, and processing safely falls back to the original image if compression fails (#309, product ADR-0041)

### Fixed
- **A late "Soil was still moist" watering entered in Add Care Log can no longer shorten a plant's interval during its first or post-reset history bootstrap** — the form now passes that feedback to the shared bootstrap, which keeps the prior interval as a floor under product ADR-0033 (#780)
- **Reschedule watering now shows the resulting date beside each +N-day option** — the +N choices still count from the current due date (or today if it has passed), while Today uses the actual day tapped and Custom date opens the date picker; no date-setting behavior changes (#737)
- **Retyping a suggested watering interval now uses one consistent Apply-day clock** — after logging a watering for an earlier date, the dialog shows today's effective interval, and a retyped value is converted back to a seasonal base using the day Apply is tapped. The plant and adjustment timestamps use that same instant, rather than mixing a direct system-clock read with the injectable clock; reschedule's update timestamp now uses the injectable clock too. Accepting the unedited suggestion still preserves the model's precise base (#767)
- **The interval-suggestion dialog could fire purely because the season had moved on, and attribute it to whichever watering you'd just logged** — all three places that decide whether to show the dialog (Plant Detail, Calendar, Plant List) compared today's live seasonally-adjusted interval against `wateringIntervalDays`, a number only updated when you last edited the interval, applied a suggestion, or a couple of one-time migrations ran — so it silently drifted away from what your due date was actually showing between those events, worst around the spring/autumn equinoxes. Watering a day early could show "suggested +1 day" that had nothing to do with the watering at all. The comparison is now live on both sides: today's display value from before the watering versus today's display value from after it, so a suggestion only ever appears when the model itself actually moved something. "Currently N days" now reads the same live number on every screen. A follow-up fix corrected "today" itself: when logging a backdated watering (via Plant Detail's or Add Care Log's date pickers), both sides of that comparison were still being evaluated on the backdated date instead of the real day you're looking at the screen — which could either show a needless dialog for a number that wasn't actually going to change today, or, in the opposite and more concerning direction, silently apply a real change to today's display without ever asking, bypassing the "ask before changing intervals" setting entirely. Both sides now always compare against the actual current date (#716)
- **Adaptive watering no longer loses small neutral corrections or ratchets the seasonal base when a suggestion is applied** — the model now carries its unrounded `Double` base result separately from the whole-day value shown in the UI. Neutral observations can therefore accumulate below one day instead of becoming permanent no-ops for common intervals, and accepting an unchanged seasonal suggestion persists the precise model result instead of deriving a new base from the rounded display value (#717, #718)
- **Applying an adaptive watering suggestion automatically (Settings → "Ask before changing intervals" off) still ratcheted the seasonal base** — `PlantDetailViewModel.applySuggestionOrPrompt()`'s silent-apply branch picked between two `QuickLogUseCase.applyWateringIntervalSuggestion()` call shapes based on whether the model's precise base happened to equal its own rounded value, and the no-base shape re-derives the base as `deseasonalize(effectiveInterval)`. Since `effectiveInterval` is already `round(base × season)`, that round-trip threw away the exact value the caller already had — a base of 7.0 at a 1.2 seasonal factor was stored back as 6.67 — and the residual fed the next observation, which is precisely the ratchet #718 set out to remove. Behaviour was discontinuous at the integer boundary too: 7.0 took the lossy path, 7.0001 the exact one. The precise base is now passed through unconditionally. Only ever reachable with the toggle off — the product ADR-0006 dialog path was already correct, which is why #718's own fix did not catch it (#718)
- **Reschedule's "Today" option could be greyed out in a state where it would actually pull the due date in** — it was gated on `PlantCareStatus.isOverdue`, which reflects the *effective* (post-override) due date; since a reschedule override only ever wins when it's later than the schedule-computed date, a plant rescheduled out to a future date could pass its schedule-computed due date and still show "Today" disabled, even though tapping it would legitimately shorten the earlier deferral. The gate now enables "Today" whenever tapping it would actually move the due date — comparing local today against both the schedule-computed due date and the plant's current effective due date, so a second tap after the date has already been pulled to today stays correctly disabled; `isOverdue`'s own definition is unchanged. A never-watered plant with a winning future override is a known, accepted, unfixed edge case — its computed due date always tracks "now", so this gate never enables there either, matching the old behavior (#746)
- **The notification's "Not now" action could take several taps to actually clear an overdue plant** — it advanced the existing `wateringDueDateOverride` by one day, but if that override was already in the past (e.g. from ignoring the reminder for several days), one tap only moved the stale date one day closer to now instead of past it. It now anchors to `maxOf(existing override, now) + 1 day`, matching `PlantDetailViewModel.confirmRescheduleRelativeDays()`'s anchoring, so a single tap always moves the due date to at least tomorrow. Still writes only `wateringDueDateOverride` — no change to the model fields (#741)

The three entries below were all fixes to the "Soil still moist" reschedule feature — which was itself
removed later in this same unreleased cycle by #738/ADR-0039 (see the Changed entry above). None of
this behavior ever shipped to a user; kept here as the genuine development record rather than deleted,
since the fixes and the removal are both real history, just no longer separately user-visible.
- **A second same-day "Soil still moist" reschedule silently dropped the new due date** — `QuickLogUseCase.recordStillMoistCheck()`'s same-day `CareType.CHECK` duplicate guard returned early before ever writing `Plant.wateringDueDateOverride`, so re-checking a plant later the same day and picking a different date changed nothing. The duplicate branch now still commits the picked date, skipping only the CHECK log/adaptive observation/adjustment row it would otherwise duplicate; the "already checked today" message now says the date still moved. It writes the override through a new column-specific `PlantDao.updateWateringDueDateOverride()` query rather than a full-row update, so two overlapping notification deliveries can't have one revert the other's confidence write. Affects both the Plant Detail reschedule prompt and the notification's Still-moist action (#714)
- **"Why this date?" could claim an interval change that a still-moist reschedule never actually applied** — a "Soil still moist" observation only ever persists `Plant.wateringConfidence`, but its `WateringAdjustment` row wrote the model's computed (and unapplied) interval as `afterIntervalDays`, so the Recent adjustments list could show e.g. "7 → 8 days" for an interval that was still 7. The row now always writes `afterIntervalDays` equal to the current base, so it renders "unchanged", matching what was actually persisted (#715)
- **The "(suggested)" reschedule option, after answering "Soil still moist," overshot the intended date for a plant that isn't yet due** — `suggestedStillMoistDeferralDays()` computes a from-today offset ("come back when the freshly-lengthened interval says it is due"), but the dialog applied it to the current due date instead, an error that grew the earlier you checked. The option now gets its own `now`-anchored handler, matching the notification's identical "Still moist" action, which was already correct. The ordinary Today/+1/+2/+3/Custom date options are unchanged (#719)
- **Rescheduling watering to a custom date before the schedule's own due date silently did nothing** — `CareSchedule.computeWateringDue()` resolves the due date as `maxOf(computedNextDueAt, override)`, so an override earlier than the schedule's own date was written to the database and then discarded, with no chip, snackbar, or error to say so. The "Custom date…" picker now also rejects any date on or before the schedule-computed due date (in addition to the existing before-today floor), so such a date is no longer offerable in the first place. A new `PlantCareStatus.computedNextWateringDueAt` carries the pre-override due date out of `CareSchedule` for the picker to compare against (#720)

## [0.30.0] - 2026-09-14

### Changed
- **The "Log watering" date picker now slides up as a bottom sheet instead of popping up as a centered dialog** — `LogWateringDatePickerDialog` swaps its `DatePickerDialog` container for a `ModalBottomSheet` (always fully expanded) wrapping the same Material3 `DatePicker` and OK/Cancel buttons, matching the bottom-sheet style already used elsewhere on Plant Detail (the watering/reschedule reason prompts, "Why this date?"). No behavior change — same not-future-only range, same pre-selected today, same wall-clock time-of-day on the logged entry (#675)
- **The Repot and Photo tab quick actions now ask for a date before logging, instead of logging immediately** — Repot opens the same bottom-sheet date picker the Water/Fertilize tabs use (defaulting to today), and confirming anchors both the `CareLog` and the existing repot confidence-reset/freeze window to the picked date; cancelling logs and resets nothing. Photo now opens one sheet with an editable date row plus **Take photo** / **Choose from gallery**, and writes its `CareLog` directly (updating the cover photo) rather than navigating to the generic Add Care Log screen — the trade-off is no notes field on this quick path, with the full `AddCareLogScreen` flow unchanged as the canonical way to add a photo with notes. Cancelling the sheet or abandoning image selection logs nothing (#694)

### Fixed
- **Graduating `SEASONAL_WATERING` out of developer mode (#656) could silently revert a plant's watering interval to a stale value** — before graduation, `seasonalAmplitudeFlow()`/`seasonalAmplitudeOnce()` always returned `0.0` while the dev-mode flag was off (the default for every install), so every write path that dual-writes `Plant.wateringBaseIntervalDays` alongside a manual interval edit or an accepted suggestion silently skipped its `amplitude != 0.0` gate — `wateringBaseIntervalDays` stayed frozen at whatever `MIGRATION_10_11` (#569) set it to, while the visible literal interval kept moving on every subsequent edit. Now that amplitude ships unconditionally, `CareSchedule` was multiplying that stale, frozen base by the seasonal curve for real due-date math instead of the plant's actual current interval. A one-time app-start backfill (`SeasonalGraduationFixup`, gated on a new device-local one-time-run flag so it fires exactly once ever) now re-anchors every unpinned plant's `wateringBaseIntervalDays` to today, logging each affected plant's before/after via a new `WateringAdjustmentTrigger.SEASONAL_GRADUATION_FIXUP` row visible on the "Why this date?" sheet. Pinned plants, plants with no configured interval, and installs with seasonal amplitude set to Off are untouched (#702)
- **Dismissing the adaptive-interval suggestion dialog from Calendar or Plant List no longer silently changes confidence with nothing to show for it** — both screens raised `Plant.wateringConfidence` on dismissal but, unlike Plant Detail, never wrote the matching `DIALOG_DISMISSAL` row, so the change never appeared in the "Why this date?" sheet's "Recent adjustments" list. The confidence bump and row write are now a single shared `QuickLogUseCase.recordWateringSuggestionDismissal()` function all three screens call, so this class of surface-specific omission can't recur (#674)

## [0.29.0] - 2026-09-12

### Added
- **Drain-water reminder after watering** — recording a watering now schedules one standing-water reminder 30 minutes after the latest plant in the watering round, including bulk watering and liquid-fertilizer paired waterings. It appears as a dismissible modal while YAPT is foregrounded or as a system notification while backgrounded; Developer mode can show the modal immediately for testing. The reminder is generic, opens Plants filtered to "Cared for today" from the background notification without changing the saved sort, skips backdated/edited/duplicate-suppressed logs, and has a default-on Settings → Reminders toggle that round-trips through backup schema v16 (#519)
- **The Repot and Photo tabs on Plant Detail now have always-visible quick actions, matching Water and Fertilize** — Repot logs immediately through the shared quick-log path (including the existing adaptive-watering confidence reset and freeze window), while Add photo opens the existing care-log screen with Photo already selected, skipping the generic care-type picker without duplicating its image, date, notes, or cover-photo handling. The classic layout is unchanged, and the existing Custom Reminders/Issues add controls remain as-is (#658)

### Changed
- **The computed seasonal watering curve and amplitude picker are now always on** — `FeatureFlagRegistry.SEASONAL_WATERING` (`seasonal_watering`) has graduated out of developer mode: the amplitude picker on the main Settings screen and the seasonal-curve preview chart are always visible, and `CareSchedule` always multiplies an unpinned plant's `wateringBaseIntervalDays` by the seasonal curve for due-date math, with no flag to toggle it off. Existing unpinned plants without an explicit amplitude choice now default to Standard seasonal adjustment (previously equivalent to Off) — use Settings, or a plant's own "Pin interval" switch, to opt back out. No DB migration — `Plant.wateringBaseIntervalDays`/`pinIntervalToBase` and the `.yapt` backup fields already shipped unconditionally before the flag was removed (#656)
- **The "Check {plant}" watering reminder reframe (Watered/Still moist/Not now actions) is now always on** — `FeatureFlagRegistry.CHECK_REMINDERS` (`check_reminders`) has graduated out of developer mode: a watering-due reminder always shows the "Check {plant}" title with the three fixed actions, with no flag to toggle it off. No behavior change for anyone who already had the flag on. No DB migration — `CareType.CHECK` already reused the existing care-log pipeline before the flag was removed (#657)

### Fixed
- **Three backdated-quick-water edge cases in the #654 "Log watering" date picker, all only reachable when backdating to before an already-existing later watering** — flagged by an automated review of the 0.28.0 release PR. (1) `QuickLogUseCase.quickWaterWithReason`/`quickLiquidFertilizeWithReason` cleared an active reschedule (`Plant.wateringDueDateOverride`) on every WATER insert unconditionally; backfilling an old, forgotten watering from before that reschedule was made silently discarded it even though the backfilled entry has no bearing on the current due date — the override now only clears when the inserted `loggedAt` is at or after the plant's previous newest watering (`CareLogRepository.getLastTwoWaterings`, queried before the insert). (2) `PlantDetailScreen`'s on/off-schedule gate for the "Log watering" picker (and the subsequent `WateringReasonBottomSheet`'s gap-length wording) compared the chosen date against the plant's globally newest watering (`PlantCareStatus.lastWateredAt`, always "now"-relative) instead of that date's own chronological predecessor — a new `PlantDetailViewModel.previousWateringBefore()` suspend wrapper around `CareLogRepository.getLastWateringBefore()` (the same lookup `QuickLogUseCase.computeSuggestion()` already used) now feeds both. (3) A backdated quick-water triggering the #571/#662 cold-start history bootstrap (`WateringLifecycleReset.maybeBootstrap()`) converted the bootstrapped base interval to effective/seasonal space using the historical (backdated) day instead of today — reintroducing the exact staleness bug #662 fixed for the non-backdated path. `maybeBootstrap()` gained a separate, always-real-wall-clock `displayNow` parameter used only for that conversion; `WateringAdjustment.triggeredAt`/`Plant.updatedAt` are unchanged, still the historical timestamp (#679)

## [0.28.0] - 2026-09-06

### Changed
- **A plain tap on the Water button (and its liquid-fertilizer counterpart) now always opens a "Log watering" date picker first, instead of logging "now" instantly** — every quick-water entry point on Plant Detail (`WateringDueActionsRow`'s Water button in both layouts, the classic-layout watering `StatChip`, and `CombinedWaterFertilizeActionRow`/`FertilizeDueActionRow`'s liquid-fertilizer path) opens this picker pre-selected to today; confirming with today selected reproduces the old instant-log behavior in one extra confirm tap, or an earlier (never future) date can be picked to backfill a forgotten watering. The picked date, not "now", now drives the same-day duplicate guard, the `CareLog.loggedAt` write, and the adaptive-interval gap math (`QuickLogUseCase.quickWaterWithReason`/`quickLiquidFertilizeWithReason` gained an explicit `loggedAt: Long` parameter threading through all three so they can't drift from each other), and the off-schedule reason prompt (`WateringReasonBottomSheet`) is now evaluated against the picked date via new `CareSchedule.isWateringOnScheduleAt`/`isWateringGapLongAt` wrappers, reusing the existing `GAP_AGREEMENT_TOLERANCE`. Plain (non-liquid) `quickFertilize()`, `AddCareLogScreen`'s existing manual date picker, and the Plant List/Calendar quick-water surfaces are unchanged (#654)
- **The confidence-weighted adaptive watering model is now always on** — `FeatureFlagRegistry.ADAPTIVE_WATERING` (`adaptive_watering`) has graduated out of developer mode: `CareSchedule.computeAdaptiveInterval()`'s multiplicative + confidence-weighted correction (target = observed gap × multiplier, step size shrinking as `Plant.wateringConfidence` rises) is now the only watering-suggestion path for every plant, with no flag to toggle it off. The legacy fixed ±1-day nudge (`CareSchedule.computeSuggestedInterval()`, product ADR-0006) it had been gating is removed along with the flag check. No behavior change for anyone who already had the flag on, with one narrow exception: `AddCareLogViewModel`'s quick-log suggestion no longer falls back to the legacy nudge for a plant with no configured `wateringIntervalDays` — it now returns no suggestion instead, aligning with `QuickLogUseCase`'s pre-existing identical guard. Plants that never had the flag enabled now get suggestions from the confidence-weighted model going forward. No DB migration — `Plant.wateringConfidence` and the `.yapt` backup field already shipped unconditionally regardless of the flag's state (#655)

### Fixed
- **The #571 cold-start watering history bootstrap no longer leaves a stale "currently every N days" figure when seasonal watering is on** — `WateringLifecycleReset.maybeBootstrap()` wrote its base-space median-of-history estimate straight into the literal `Plant.wateringIntervalDays`, skipping the base→effective seasonal conversion `QuickLogUseCase.applyWateringIntervalSuggestion()` already performs for the equivalent interval-suggestion write (#626/#644). The due date itself was unaffected (`CareSchedule.computeStatus()` always recomputes it from `wateringBaseIntervalDays`), but the Water tab's "every N days" text, the "Why this date?" sheet's "currently" figure, and `WateringExplanationBuilder` could show a stale/off number until the next per-observation adaptation corrected it. `wateringIntervalDays` is now written as the seasonally-converted effective value (clamped to `[1, 180]`); `wateringBaseIntervalDays` and the `HISTORY_BOOTSTRAP` adjustment row's `before`/`afterIntervalDays` are unchanged (still raw base-space). No behavior change for pinned plants or when seasonal watering is off/amplitude is Off (#662)

---

## [0.27.1] - 2026-09-05

### Fixed
- **The late-watering "Why was it late?" prompt no longer offers a confusing, mis-shortening "It was dry by then" answer** — that option read as accusatory, and its `TOO_LATE` mapping usually *lengthened* the interval rather than shortening it for a genuinely late gap, extrapolating a precise point estimate from what's really an ambiguous multi-day-overdue window. It's replaced with "Soil was still moist" (`WateringReason.SOIL_STILL_MOIST` → `TOO_SOON`, lengthens), the same signal the Reschedule flow's "Soil still moist" answer already represents, for a user who checked informally rather than tapping Reschedule. A late watering can no longer shorten the interval at all — shortening only ever happens from the early ("Why now?" → "The plant needed it") direction, where the signal is precise; this also closes a gap the #571 cold-start history bootstrap had, since its plain median-of-history estimate was blind to today's reason and could otherwise still shorten the interval on a plant's first adaptive observation. See product ADR-0033 (#649)
- **A liquid-fertilizer plant's combined Water+Fertilize action is now reachable from the Water tab, not only the Fertilize tab** — on the per-action tabs layout (`plant_detail_tabs`), the Water tab now shows a second, visually distinct "Water + Fertilize" `OutlinedButton` (`CombinedWaterFertilizeActionRow`) directly below the existing "Water" button whenever `Plant.useLiquidFertilizer` is true, wired to the same `requestLiquidFertilize()` path (the paired WATER+FERTILIZE quick-log, with the same off-schedule reason prompt) that `FertilizeDueActionRow` already uses — no tab switch needed to log the one action a liquid-fertilizer plant owner takes every time they water. The existing plain "Water" button is unchanged and always calls plain `requestWater()`, regardless of `useLiquidFertilizer` — an initial version of this fix instead made that same button silently branch its behavior underneath an unchanged "Water" label, which was corrected to this visibly distinct second button. For consistency, the Fertilize tab's button (`FertilizeDueActionRow`) is now also relabeled "Water + Fertilize" (sharing the same new string resource) when `useLiquidFertilizer` is true — its `onClick` behavior was already correct and is unchanged. Non-liquid-fertilizer plants and the classic (non-tabs) layout are unaffected (#652)
- **`WhatsNewContent.kt` now has the same two-tier `unreleased`/`all` shape `CHANGELOG.md` already has** — `WhatsNewContentTest.topEntryMatchesCurrentVersionName` pinned `all.first().versionName` to the currently-released `BuildConfig.VERSION_NAME` at all times, which made following the documented per-PR workflow (appending an entry for unreleased work) always fail CI. Implementers now append to a new `WhatsNewContent.unreleased: ReleaseNotes` per PR (mirroring `CHANGELOG.md`'s `[Unreleased]`); `WhatsNewSheet` keeps reading only `all`, so nothing unreleased is ever shown to a user. Release-cut promotes `unreleased` into `all` and resets it, per the documented release-cut checklist in `release.md` (no automated check, mirroring `CHANGELOG.md`'s own `[Unreleased]` promotion). Internal tooling/process fix only — no user-visible behaviour change (#601, product ADR-0032, supersedes ADR-0010's stated mechanism)
- **The "Water every N days?" suggestion dialog's editable text box no longer shows a different number than its own "Suggested: N days" sentence** — with adaptive and seasonal watering both on, the box was pre-filled from the suggestion's raw (base-space) value while the sentence above it showed the seasonally-converted (effective) value, so the two could read e.g. "Suggested: 13 days" next to a "15" in the box; accepting the untouched box then silently produced yet a third number (13) on Apply, matching neither the box's own value nor the "currently" figure. The box (on Plant Detail, Calendar, and Plant List alike) now shows and submits the same effective value the sentence does, and `QuickLogUseCase.applyWateringIntervalSuggestion()`'s write path was inverted to match — `wateringIntervalDays` is written directly from the submitted value with no re-conversion, and `wateringBaseIntervalDays` is derived from it instead (#644)

---

## [0.27.0] - 2026-09-02

### Added
- **Plant Detail shows a "Rescheduled +N days" chip when a reschedule is currently pushing a plant's watering due date out, with tap-to-revert** — `CareSchedule.computeWateringDue()` now also reports `PlantCareStatus.rescheduleDeltaDays` (the gap in days between `Plant.wateringDueDateOverride` and the schedule-computed due date), non-null only when the override is the actual `maxOf()` winner, so a stale override the schedule has since caught up with reports no delta. A new `AssistChip` above `WateringDueActionsRow`, in both the classic layout and the Water tab, shows this delta with a trailing close icon signaling it's removable, and reverts it (clears `wateringDueDateOverride`, no confirmation dialog) on tap anywhere on the chip; a Snackbar ("Reschedule reverted" + Undo) mirrors the existing silent-interval-apply Undo pattern. The "Why this date?" sheet gains a matching **display-only** row (no tap action — the chip is the only actionable UI). Never touches `wateringIntervalDays`/`wateringBaseIntervalDays`/`wateringConfidence` and never writes a `watering_adjustments` row, preserving ADR-0029/ADR-0030's "reschedule is inert to the model" posture. No schema change (#630)

### Changed
- **Plant Detail's seasonal watering curve chart shows actual days instead of the raw multiplier** — the y-axis tick labels and the range/today captions under the chart now read `"Nd"` (`round(baseIntervalDays × multiplier)`, using `plant.wateringBaseIntervalDays` with the same `wateringIntervalDays` fallback the schedule itself uses), where two adjacent ticks that round to the same day value have the later one blanked instead of repeated. The Settings screen's chart, which has no per-plant base interval to anchor days to, is unchanged — still the raw multiplier. Visualization-only; the underlying axis range/step and the watering-interval computation itself are untouched (#622)

### Fixed
- **Plant Detail's seasonal watering curve no longer crashes the app when two adjacent y-axis ticks round to the same whole-day value** — the day-labeled axis (shown whenever `plant.wateringBaseIntervalDays` is set) used to blank a duplicate tick's label to `""` from the `CartesianValueFormatter`, which Vico 2.5.2's `VerticalAxis` treats as a fatal programming error (uncaught `IllegalStateException`, crashed the whole app on chart composition). Per Vico's own guidance, "which ticks get labeled" is now controlled by a custom `VerticalAxis.ItemPlacer` (`DayLabelItemPlacer`) instead — the formatter always returns a non-empty `"Nd"` string, and the item placer withholds the duplicate tick's *value* from `getLabelValues`/`getWidthMeasurementLabelValues`/`getHeightMeasurementLabelValues` so Vico is never asked to format it. All 5 fixed gridlines still render; only which ones get a text label changes, so the "don't repeat an adjacent duplicate day label" polish from #622 is fully preserved. The Settings screen's raw-multiplier axis is unaffected (#638)
- **A quick-water watering no longer silently reverts an active reschedule override when adaptive watering also moves confidence** — `QuickLogUseCase.quickWaterWithReason()` and `quickLiquidFertilizeWithReason()`'s paired-water branch called `clearWateringOverrideIfActive()` (which re-fetches the plant and clears `wateringDueDateOverride` in its own `updatePlant()` call), then passed the caller's **stale** pre-clear `Plant` parameter into `computeSuggestion()` → `adaptWateringInterval()`; when that observation changed `wateringConfidence`, its `.copy()` was built off the stale snapshot and carried the old `wateringDueDateOverride` value right back into the DB, undoing the clear that had just landed. `clearWateringOverrideIfActive()` now returns the freshly-fetched (and, if applicable, already-cleared) plant, and both call sites thread that fresh plant into `computeSuggestion()` instead of the stale parameter — `adaptWateringInterval()`'s confidence write, and the `maybeApplyHistoryBootstrap()` write one call deeper, now build off consistent post-clear state by construction. Same bug class as #612/#613, a different call site (#614)

---

## [0.26.1] - 2026-09-02

### Fixed
- **Applying a suggested watering interval no longer silently drifts a plant's literal `wateringIntervalDays` further out of sync on every apply, with `seasonal_watering` on and the plant unpinned** — `PlantDetailViewModel.applyIntervalInternal()` (the write path shared by the ADR-0006 dialog's Apply button and the silent-apply flow) was writing the raw, base-space adaptive suggestion straight into `wateringIntervalDays`, even though every other read site (the dialog's own "currently" figure, the Water tab slider/"every N days" text, the "Why this date?" sheet) treats that field as an effective, seasonally-adjusted value — a real user saw their plant's interval creep from 3 to 4 days after a single apply with no manual edit. `applyIntervalInternal()` now converts the suggestion through the same `CareSchedule.effectiveWateringIntervalDaysForDisplay()` conversion `pendingWateringSuggestion` already uses for display before writing it; behavior is unchanged when the plant is pinned or `seasonal_watering` is off, since that conversion already collapses to identity there. The `DIALOG_EDIT` `watering_adjustments` row deliberately keeps logging the raw base-space value (unchanged) — it's the model's own accounting, not the user-facing number. The silent-apply Snackbar and its Undo action (`Event.SilentIntervalApplied`/`undoSilentIntervalApply()`) now carry the plant's actual prior `wateringIntervalDays`/`wateringBaseIntervalDays`, captured once and threaded straight through, rather than the Snackbar showing the raw suggestion or Undo recomputing the prior base from a value that stopped being base-space once this fix landed — the latter was a live corruption risk on every Undo (#626, follow-up to #620/#623)
- **The Calendar and Plant List "Water every N days?" suggestion dialogs had their own independent copies of the apply-suggestion write path, reproducing both the #626 drift bug and the older #572/ADR-0028 missing `wateringBaseIntervalDays` dual-write** — `CalendarViewModel.applySuggestedInterval()` and `PlantListViewModel.applySuggestedIntervalFromList()` each wrote the raw base-space suggestion straight into the literal `wateringIntervalDays` and never touched `wateringBaseIntervalDays` at all, neither going through the fix #626 already applied to Plant Detail. The write path is now a single `QuickLogUseCase.applyWateringIntervalSuggestion()` function — extracted from `PlantDetailViewModel.applyIntervalInternal()`, which now delegates to it — shared by all three screens, so this class of bug can no longer recur independently on any one of them (#631)
- **Seasonal watering curve preview chart's month labels no longer crop or overlap on narrow screens** — `SeasonalWateringCurveChart` (Settings amplitude picker and Plant Detail's Water tab inline-settings card) measures its actual plot width at runtime (`BoxWithConstraints`) instead of assuming there's always room for 12 full "Jan"–"Dec" labels at a fixed size. A new pure `resolveMonthLabelStrategy()` continuously degrades through a fallback order — full "MMM" labels at normal size, then shrunk toward a 9sp floor, then single-letter labels (J F M A M J J A S O N D) re-run through the same shrink-to-floor check, and only as a last resort alternating months left unlabeled (still ticked) — stopping at the first stage that fits without cropping/overlap. The underlying curve math (`SeasonalWateringCurveSampler`/`SeasonalWatering.season()`) is untouched; both render sites are fixed automatically since they share the one composable (#621). **Follow-up:** the chart was still cut off around November on real devices even after the above fix, because a separate, deeper issue — not a label-sizing one — was masked by never having been visually checked on-device: `rememberVicoZoomState(zoomEnabled = false)`'s default `initialZoom` is `Zoom.max(Zoom.fixed(), Zoom.Content)`, which floors the chart's real content width at its un-zoomed base (~384dp, from Vico's default 32dp-per-month point spacing with no configured `pointProvider`) regardless of how narrow the container actually is. On any card narrower than that, the excess silently overflowed past the right edge — where Nov/Dec sit — and was hard-clipped, since scrolling is intentionally disabled on this always-fully-visible chart. Passing `initialZoom = Zoom.Content` (no floor) makes the chart always scale to exactly fit its measured width; `resolveMonthLabelStrategy()`'s own slot-width model needed no changes, since it was already conservative relative to Vico's real per-tick geometry once that geometry actually matches the container

---

## [0.26.0] - 2026-08-31

### Added
- **Plant List sort menu gains an "Active issues" filter** — a new `ACTIVE_ISSUES` `SortOption` value narrows the plant list to only plants with at least one active `PlantIssue` (`activeIssueCount > 0`), following the exact same filter-like-sort pattern as `BOTH_DUE`/`CARED_FOR_TODAY`. Combines with the existing room filter (AND, inherited automatically since room filtering happens upstream of `applySortOrder()`). Persists to DataStore like every other `SortOption` value. No new reactive Flow — reuses `PlantCareStatus.activeIssueCount` exactly as already computed by `buildStatus()`, so it shares the same staleness window as the `IssuePurple` badge on `PlantCard` (#617)
- **Repotting or moving a plant to a different room now resets the adaptive watering model's learned confidence, and a cold-start estimate bootstraps the model from a plant's own watering history** — a `REPOT` care log or a real `Plant.room` change (not the first time a blank room is filled in — that's data entry) resets `wateringConfidence` to 0, gated on the `adaptive_watering` flag; a repot additionally freezes live per-observation learning for 4 weeks (still logged/charted normally) since a freshly repotted plant's water use is genuinely atypical while it re-establishes. Separately, `CareSchedule.bootstrapBaseInterval()` estimates a season-neutral base interval and confidence from median de-seasonalized historical gaps (`median(gap / season)`, `confidence = min(5, gaps / 3)`) — applied once there are ≥ 3 gaps, either the first time the adaptive model evaluates a plant with existing history, or after enough history accumulates past a reset's freeze window. Both the resets and the bootstrap appear in the "Recent adjustments" list on the "Why this date?" sheet with a plain-language reason. New `wateringResetAt`/`wateringFreezeUntil` columns (`MIGRATION_12_13`, DB v12→13; `.yapt` backup schema v13→v14) ship unconditionally regardless of the flag's state (#571, technical ADR-0023)
- **Developer-mode demo dataset grows from 8 to 10 plants, to manually exercise #571** — ZZ Plant and Rubber Plant ship with a pre-adapted `wateringConfidence` (3 and 4) so logging a REPOT on the ZZ Plant, or moving the Rubber Plant to a different room, immediately shows the confidence reset (with or without the 4-week freeze, respectively) without first needing real watering history to build confidence up from scratch. Aloe Vera also gains a pre-adapted confidence (2) alongside its existing unassigned room, to demo that assigning a room for the first time does *not* reset it. The other 8 plants are unchanged and already cover the cold-start bootstrap: any of them with enough watering history and `wateringConfidence == null` bootstraps on its next WATER log once `adaptive_watering` is on (#571)

### Fixed
- **The "Water every N days?" suggestion dialog no longer compares a base-space suggestion against an effective-space "current" interval, on Plant Detail, Calendar, Plant List, and AddCareLogScreen's save flow alike** — with `adaptive_watering` and `seasonal_watering` both on, the dialog's "suggested" number was `QuickLogUseCase`'s adaptive suggestion, computed in season-neutral base space, shown directly alongside `plant.wateringIntervalDays`, which is already seasonally adjusted. Comparing the two in different unit spaces produced misleading multi-day jumps (e.g. "suggested 9, current 7" for a plant only 1 day off schedule) that were almost entirely a unit-mismatch artifact. `QuickLogUseCase.computeSuggestion()` is now the single choke point that converts the suggestion to effective space (via the same `CareSchedule.effectiveWateringIntervalDaysForDisplay()` conversion the "Why this date?" sheet already uses) and gates on that converted value — `QuickWaterSuggestion` now carries both the raw base-space `suggestedInterval` (write path, unchanged) and the new `suggestedIntervalEffective` (display/gating), so the Calendar and Plant List dialogs, which share this exact use case, are fixed by construction rather than needing their own copy of the conversion. `PlantDetailViewModel`'s own suggestions (from its quick-water/quick-fertilize actions) are converted downstream by a new `pendingWateringSuggestion` `StateFlow` that bundles the raw, effective, and current numbers into one atomically-updating value — replacing an earlier two-`StateFlow` version of this same fix that had a theoretical one-frame race where the dialog could flash an unconverted number before the converted value caught up; `PlantDetailScreen`'s now-redundant `LaunchedEffect` that used to pre-emptively clear a "stale" raw-space suggestion (a pre-existing check using the old, wrong base-vs-effective comparison) is removed, since `pendingWateringSuggestion` already suppresses the same case correctly on its own and the old effect could otherwise discard a suggestion that was genuinely different in effective space. `AddCareLogViewModel.computeSuggestedInterval()` (the AddCareLogScreen save flow, which computes its own suggestion rather than going through `QuickLogUseCase`) gains the identical effective-space gate — without it, a pure unit-mismatch artifact could reach `plant.wateringIntervalDays` ungated whenever `askBeforeChangingIntervals` is off, since that silent-apply path has no other gate to catch it. In every case the dialog no longer even appears (nor is anything silently written) when the whole apparent change was just a unit mismatch. The editable field a user can retype before tapping Apply, and the Apply/commit write path itself, are unchanged everywhere — display/gating-only fix (#620)

---

## [0.25.1] - 2026-08-30

### Changed
- **Water/Reschedule watering row and Fertilize's action button reverted to plain 16dp margins, matching every other card on Plant Detail** — #604's wide `ROW_START_INSET`/`ROW_END_INSET` (64dp/88dp, 152dp total) looked visibly broken next to every sibling card's 16dp. Instead, the pinned Edit icon button now fades out once you've scrolled substantially past the hero photo, removing the one collision risk that mattered most (Edit sits opposite the row's off-center Reschedule/Fertilize buttons); Back and the "Log care" FAB stay pinned and clickable throughout scrolling, as before. This knowingly re-accepts a narrow residual touch-collision risk with Back/FAB when the row happens to be scrolled flush against a screen edge — a deliberate visual-consistency trade-off, not an oversight (technical ADR-0022, narrows ADR-0018) (#610)
### Fixed
- **"Soil still moist" reschedule no longer silently reverts the new due date when adaptive watering is on** — `QuickLogUseCase.recordStillMoistCheck()` wrote the new `wateringDueDateOverride` in one `updatePlant()` call, then (when `adaptive_watering` was enabled and confidence changed) issued a second `updatePlant()` call built from the stale pre-write `Plant` snapshot, whose `.copy()` silently reverted the override that had just been persisted — so a plant rescheduled via the in-app Reschedule dialog or the notification's "Still moist" action kept showing as due/overdue. The override write and the confidence write are now combined into a single `updatePlant()` call built off the same up-to-date state, so this class of clobber can't recur. No DB migration, no behavior change to the adaptive model's math or to the `watering_adjustments` row it writes (#612)

---

## [0.25.0] - 2026-08-30

### Changed
- **Plant Detail's Water / Reschedule watering row is now always visible, not just when watering is due** — the row's only remaining gate is whether the plant has a watering interval set at all. Previously the row (both buttons) was omitted entirely on any day before the plant's due date; since Reschedule watering has no other entry point in the app, that made the whole reason-prompt → date-dialog flow (including the "Soil still moist" adaptive-observation path) completely unreachable while a plant wasn't yet due. Water still has the classic layout's `StatsRow` chip as a fallback, but Reschedule did not — this was a full outage of that flow, not a minor inconvenience. With the `plant_detail_tabs` flag on, the now-redundant `StatsRow` quick-log summary above the tab strip is removed (its watering chip duplicated the always-visible Water button; its fertilizing chip is replaced by a new always-visible action button under the Fertilize tab, with no "reschedule" equivalent since fertilizing has none) — the "last watered"/"last fertilized" at-a-glance text that removal dropped is restored via the tabs' per-tab insights card instead. The classic layout (flag off) is unchanged — `StatsRow` stays exactly as before. No DB migration, no behavior change to the underlying quick-log/reschedule logic itself. Recorded as product ADR-0031, amending ADR-0029/ADR-0030's due-status visibility gate without superseding either (#603)
- **The off-schedule watering reason prompt now words itself for the direction the schedule was missed** — asking *"Why now?"* is fine when you water early, but reads as an accusation once a plant is overdue, and *"Just my timing"* claims a deliberate choice that forgetting never involves. A watering whose gap has already run long now asks **"Why was it late?" — "It was dry by then" / "Forgot, or no time"**, naming forgetting outright instead of hoping you recognise yourself in an abstraction; the early case keeps **"Why now?" — "The plant needed it" / "Just my schedule"**. Both directions still record exactly the same two things — that it was about the plant, or that it wasn't — so what the adaptive model learns is completely unchanged; only the words differ. The direction comes from the same gap-versus-interval comparison that decides whether to ask at all, deliberately not from whether the plant reads as "overdue", since rescheduling moves the due date while leaving the gap long (#586)
- **Water/Reschedule watering row visual polish, on the same buttons #603 made always-visible** — with the `plant_detail_tabs` flag on, the row (and Fertilize's action button) now renders above the inline interval settings card on its tab instead of below, so it's the first thing you see. Water is now a filled, primary-colored button with a leading water-drop icon (was outlined, no icon); Reschedule watering is now an icon-only outlined button (a clock-with-plus icon, `contentDescription` only — no visible label), freeing up the row's width for Water. Purely visual — no behavior change to either action. Because this row (and Fertilize's action button) is now the first item under its tab, it can scroll flush against any edge of the screen's own permanently-pinned Back/Edit/FAB buttons; both rows now carry wider leading and trailing insets (`WateringDueActions.kt`'s `ROW_START_INSET`/`ROW_END_INSET`) so a flush-scrolled tap can never silently land on one of those pinned buttons instead (#603, #604)

---

## [0.24.0] - 2026-08-28

### Changed
- **Plant Detail's Custom Reminders and Active Issues cards moved into their own tabs, behind a collapsible tab row** — with the `plant_detail_tabs` flag on, the "Custom reminders" and "Active issues" cards are no longer always-visible; they're now their own tabs (Reminders, Issues), appended after Water/Fertilize/Repot/Photo. Since 6 tabs don't fit one row at each tab's current width, the tab row now starts **collapsed** (today's 4 tabs, pixel-identical), with a small chevron toggle to expand and reveal the 2 new tabs on a wrapped second row — no shrinking, no horizontal scrolling. A small badge appears on the toggle, but only while collapsed, when there's an active issue or an overdue custom reminder, so collapsing the row can't silently hide something urgent. Collapsing while viewing a now-hidden tab returns you to the Water tab. The classic layout (flag off) is unaffected — those cards stay always-visible there exactly as before. Purely a UI reorganization; no behavior change to reminders/issues themselves, no DB migration (#590)
- **Plant Detail's watering-due surface narrowed to two actions — Water / Reschedule watering — with a reason prompt whenever the action is off schedule** — replaces the three-action row (#508) shipped days earlier. "Did water go in, or not?" is a fact, not a judgement, so you no longer have to work out *why* you are deferring in order to pick a button; the app asks afterwards, and only when it needs to. Watering on schedule (within the same ±15% tolerance the app already uses to decide the schedule matched reality) prompts for nothing and logs immediately. Watering early or late asks **"Why now?" — "The plant needed it" / "Just my timing"**; rescheduling always asks **"Why put it off?" — "Soil still moist" / "I can't right now"**. The answer alone decides whether the observation reaches the adaptive watering model: timing cannot tell "the plant was thirsty" from "I was away", so the app stops guessing. **Still moist is no longer a top-level button** — it is now the "Soil still moist" answer, writing the same `CareType.CHECK` log through the same code path as before, so nothing about its data model changed. Also fixes the flat 1-day Still-moist deferral that could never clear "due" for a plant overdue by two or more days: the deferral is now derived from the interval the model lands on after the observation (the date picker opens on it in-app; the notification applies it directly), and **how long you reschedule for never affects what the app learns**. Declining to answer, or dismissing a prompt, records no signal at all — including through the passive gap-learning channel, so a pre-emptive holiday watering marked "just my timing" can no longer quietly shorten a plant's interval. With `check_reminders` on, the reminder notification now offers a fixed **Watered · Still moist · Not now**, the same three however overdue the plant is. No Room migration and no backup schema change — the reason reuses the existing watering-feedback field (product ADR-0030, supersedes ADR-0029) (#586)
- **Fertilizing interval slider extended from a 90-day max to 180 days** — supports long-term/slow-release fertilizers with feeding intervals beyond three months, on both the Add/Edit Plant screen and Plant Detail's Fertilize tab inline setting. The watering interval slider (1-60 days) is unaffected. No range constraint existed on `fertilizingIntervalDays` elsewhere (schedule computation, reminders, backup), so this is a pure UI-bound change with no DB migration (#588)
- **Plant Detail's watering-due surface reworked into three actions: Water / Still moist / Reschedule watering** — replaces the old single "Skip watering" button (both the classic layout and the Water tab) with a row of three, each meaning exactly one thing. **Water** opens the same feedback sheet the watering stat chip already uses. **Still moist** ("I checked; not ready yet") is now reachable in-app for the first time, not just from the #570 check-reminder notification — it routes through the same `QuickLogUseCase.recordStillMoistCheck()` the notification action calls, so both produce identical logs and identical effects on the adaptive model. **Reschedule watering** (renamed from "Skip watering", including the matching notification action label) replaces the 1-7-day stepper with **Today** (disabled when already due today, enabled when overdue) / **+1 day** / **+2 days** / **+3 days** / **Custom date…** (a date picker that excludes past dates); every option still only pushes `wateringDueDateOverride` — never the stored interval or the adaptive model's confidence — and, unlike the previous skip flow, no longer triggers the "apply this as your new interval?" follow-up dialog afterward. Removed the unused, dead-code duplicate `SkipWateringReceiver` under `worker/` that had directly mutated the watering interval (product ADR-0029, supersedes ADR-0007) (#508)

### Added
- **"Why this date?" watering transparency sheet, with an "Ask before changing intervals" setting** — a new sheet, reachable from the Plant Detail Water tab's inline settings card, shows exactly how the next watering date was derived: base interval + "learned from N waterings", the seasonal multiplier (when `seasonal_watering` is on and the plant isn't pinned), the effective interval, last watered, and a labelled confidence indicator ("still learning" → "dialed in") — plus a "Recent adjustments" log of the last few automatic corrections (date, trigger, before → after), backed by a new `watering_adjustments` table rather than a `CareLog` replay, since dialog dismissals and manual edits change the model's state without ever logging a care event. With `adaptive_watering` off, the sheet shows only the plain interval — nothing invented. A new "Ask before changing intervals" setting (main Settings screen, visible only while `adaptive_watering` is on; default **on**) controls whether applying a suggestion still shows today's confirmation dialog — off applies it silently with an undo Snackbar, with every change (silent or dialog-confirmed) appearing in the adjustments log. Also fixes a bug in the already-shipped adaptive + seasonal watering models: applying a suggested interval while `seasonal_watering` was on previously updated only the plain interval, leaving the seasonal base stale so the actual due date silently never moved; every adaptive-model call site now reads the live season-neutral base instead of a value that only updated on a manual edit. Room DB migrated to v12 (new `watering_adjustments` table, ships unconditionally regardless of `adaptive_watering`'s state); round-trips through backup/restore (backup schema v13) (#572)
- **"Check" reminders with a Still-moist action (developer mode, off by default)** — a new `check_reminders` feature flag reframes the watering reminder notification from an instruction ("Water Monstera") to a prompt ("Check Monstera") with two actions: **Watered** and **Still moist**. Still moist is a single tap, no screen shown — it records the observation as a new `CareType.CHECK` care-log entry (reusing the existing pipeline, no new table or backup fields needed) and pushes the next check out by a day, same default as the existing Skip-watering action; when the `adaptive_watering` flag (#568) is also on, it feeds the observation into that model's confidence tracking. CHECK entries show up in a plant's care history like any other logged action, but are excluded from the watering-history chart's markers. The watering feedback control on the Add Care Log screen and the quick-water sheet collapses from a 3-way "How was the soil?" chip to a single optional "Plant was dry / stressed" flag — nothing is pre-selected, and existing logs with the old Still wet/Just right values are unaffected. `CareSchedule.computeAdaptiveInterval()` (#568) now accepts a nullable feedback value so a WATER log with the flag left untouched still moves the learned interval toward the observed gap, at a capped, slower rate than an explicit answer would. Off by default and gated entirely behind the flag — flag off is byte-for-byte identical to today's behavior. No Room migration, no backup schema change (#570)
- **Seasonal watering curve preview chart** — a small chart now sits directly under the amplitude picker in Settings, and in the Plant Detail Water tab's inline settings card next to "Pin interval" (#569/#578), showing the computed `season(date)` multiplier across the year so the effect of Off/Mild/Standard/Strong is visible before committing to a setting, rather than just a label. Redraws live as you tap between amplitudes; a dashed guideline + dot mark today's position on the curve; a caption surfaces the inferred hemisphere ("Based on your device's timezone — Northern hemisphere, peak in January"). The Plant Detail variant grays the curve out with an inline note when the plant is pinned, since a pinned plant's due dates ignore the curve entirely. Visualization only — no change to due-date computation. Only visible while the `seasonal_watering` flag is on (#579)
- **Computed seasonal watering factor (developer mode, off by default)** — a new `seasonal_watering` feature flag stretches each plant's watering interval in winter and compresses it in summer using a computed cosine curve (`effectiveInterval = round(base × season(date))`), rather than learning per-month values from user data — the curve needs no training data, has no month-boundary discontinuities, and can't be permanently skewed by one unusual heatwave. A new global amplitude setting (Off / Mild / Standard (default) / Strong) on the main Settings screen — visible only while the flag is on — controls how strongly winter/summer stretch the interval; hemisphere is derived from the device's timezone, no location permission needed. Per-plant "Pin interval" switch (Add/Edit Plant and Plant Detail's Water tab) opts a plant out of the curve entirely. Migrating existing plants de-seasonalizes each one's stored interval to migration day, so every plant's *effective* interval is unchanged the moment the update ships, regardless of what month that happens to be. When both this and the adaptive-watering flag (#568) are on, the observed watering gap is de-seasonalized before it's fed into the confidence-weighted learning step, so a seasonal swing isn't misread as a permanent change in the plant's thirst. Room DB migrated to v11 (new `Plant.wateringBaseIntervalDays`/`pinIntervalToBase` columns, ship unconditionally regardless of flag state); round-trips through backup/restore (backup schema v12) (#569)
- **Adaptive watering interval (developer mode, off by default)** — a new `adaptive_watering` feature flag replaces the watering interval suggestion's fixed ±1-day nudge with a multiplicative correction (target = observed gap × 1.25 still-wet / 1.00 just-right / 0.82 too-dry) whose step size shrinks as a per-plant confidence counter (0-5) rises — fast to adapt early, calmer once the schedule proves itself. Confidence rises only from the observed watering gap matching the predicted interval or from dismissing the suggestion dialog (capped at 3), never from the feedback chip's value alone; it falls when two-or-more corrections in a row point the same direction. Editing the interval on Add/Edit Plant is a full reset; retyping the number inside the suggestion dialog before applying is a smaller correction, not a reset. Every result is clamped to 1-180 days and to ±40% per step. Off by default and gated entirely behind the flag — flag off is byte-for-byte identical to today's behavior. Room DB migrated to v10 (new `Plant.wateringConfidence` column, ships unconditionally regardless of flag state); round-trips through backup/restore (backup schema v11) (#568)

---

## [0.23.0] - 2026-08-19

### Added
- **Plant issues** — track an ongoing pest/disease/health problem on a plant as a status with a start date, distinct from the recurring custom-reminders feature (#232). Plant Detail's new always-visible "Active issues" card lets you report an issue (free-text name, e.g. "Spider mites") and shows how many days it's been ongoing for each active one; a plant can have multiple simultaneous active issues. Reporting an issue can optionally also create a linked treatment `CustomReminder` in the same step (a "set a treatment reminder" toggle with a name + plain-days interval) — the two stay independent afterwards, so resolving or deleting the issue never touches the linked reminder. Mark an issue resolved from its row (confirm dialog, optional free-text resolution note). The plant list card shows a new purple bug badge (icon + count when more than one) for plants with active issues — deliberately a different color from the green/orange/red due-status badges, since this is a health-problem axis, not a care-due axis. No notifications — this is a passive visual status only. Room DB migrated to v9 (new `plant_issues` table); round-trips through backup/restore (backup schema v10; older backups restore issues as empty) (#564)

---

## [0.22.0] - 2026-08-18

### Added
- **Custom reminders** — each plant can now have an unbounded number of free-text, recurring reminders (Plant Detail → new "Custom reminders" card), for anything not covered by a built-in care type — disease/pest treatments ("apply neem oil every 7 days") as well as anything else you want to track. Add/edit/delete a reminder and mark it done from the card; marking one done writes a visible journal entry (linked back to that reminder's name) and resets its schedule, same as watering/fertilizing/repotting. Interval is set in plain days (no months toggle). `ReminderWorker` includes overdue/due-today custom reminders in the daily notification, joined with the existing " · " separator; no per-reminder icon or notification category. Room DB migrated to v8 (new `custom_reminders` table plus a `CareLog.customReminderId` column); round-trips through backup/restore (backup schema v9; older backups restore reminders as empty and log links as unset) (#232)

### Fixed
- Watering and fertilizing can no longer be logged twice for the same plant on the same calendar day. A stray double-tap on a quick-log button (PlantCard, Plant Detail stat chips, Calendar day sheet, or bulk multi-select) now silently no-ops with an "Already watered/fertilized today" snackbar instead of creating a duplicate `CareLog`; bulk actions skip only the already-logged plants and say so in the summary snackbar (e.g. "Watered · 3 of 5 plants (2 already logged today)"). Liquid-fertilizer plants that were already watered today can still be fertilized — the paired watering that ADR-0008 normally auto-inserts is suppressed instead of double-counting. The Add Care Log screen (including edit mode) enforces the same rule with an inline error on Save rather than a dialog or a disabled button; editing a log's own note/photo on the same day is unaffected, but moving its date or care type onto a day that already has that type is rejected. No schema change — enforced at the repository/use-case layer, not a DB constraint (#509)
- The "How was the soil?" quick-water bottom sheet's feedback chips (Still wet / Just right / Too dry) now behave like every other deselectable chip group in the app: tapping the already-selected chip clears it instead of doing nothing. "Log" stays enabled either way — logging with no chip selected records the watering with no feedback, same as the full Add Care Log screen already allows (#549)

---

## [0.21.0] - 2026-08-10

### Added
- **Repotting reminder**: each plant can now have its own repotting interval (Add/Edit Plant → toggle with a slider, alongside watering and fertilizing). It's set in **months** (3–36, default 12), since repotting cadence is a seasons-and-years thing rather than a day-precise one. When set, an overdue/due-today repotting is included in the daily care notification, and logging a Repot care event resets the schedule. For a plant that has never been repotted, the first reminder is anchored to the plant's creation date plus one interval, so a newly added plant isn't flagged immediately (see product ADR-0022). Room DB migrated to v7; the interval round-trips through backup/restore (backup schema v8; older backups restore it as unset). A misting reminder was also built but deliberately dropped before release — misting does little for humidity and can encourage fungal leaf spot, so the app won't schedule it; you can still log a Mist care event manually. Free-text custom reminders remain a separate follow-up (#232)
- Settings → Reminders now has a **Notify for fertilizing** toggle. When turned off, the daily reminder no longer notifies for a plant whose *only* due care is fertilizing — but a plant that is also watering-due still gets its full reminder, fertilizing line included. Defaults to on (no change for existing users) and round-trips through backup/restore (backup schema v7) (#223)
- **Developer mode**: tapping the Settings → About version row 5 times unlocks a hidden **Developer** section at the bottom of Settings, with an AOSP-style tap countdown ("You are 2 taps away…", "…1 tap away…", "Developer mode enabled"). The section has a master on/off switch and four read-only build-info rows (version name/code, build type, Room DB version, device API level). Available in both debug and release builds, defaults off, and is not included in backup/restore. No feature flags or debug actions yet — this ships the unlock gesture and shell only (#520)
- Developer mode now has a **feature flag registry**: a generic, registry-driven flag list renders below the build-info rows (title, description, and a switch per flag, persisted immediately via DataStore). The registry ships **empty** — no flags are available yet — so the flag area shows "No feature flags in this build" for now; the first real flag arrives with the first experimental feature. Turning developer mode off resets every flag to its registry default. Not included in backup/restore (#521)
- Developer mode's Developer section now has two **debug actions**: "Reset What's New seen state" (clears the stored last-seen version so the What's New sheet auto-shows on the next launch) and "Run reminder check now" (runs the daily reminder check immediately instead of waiting for the scheduled time — it posts real notifications, and shows an explanatory Snackbar instead of a crash when notification permission is denied). Neither writes to the plant database or needs a confirmation dialog (#522)
- Developer mode's Debug actions now include **Seed demo plants** and **Remove demo plants** — the only two debug actions that touch the plant database, so both sit behind a confirmation dialog. Seeding inserts a fixed 8-plant demo set (all named with a `[Demo] ` prefix) with back-dated care-log history covering every card/list/calendar state — overdue, due today, due soon, not scheduled, never-watered, unassigned room, and a liquid-fertilizer plant — and reports the inserted count via Snackbar. Re-seeding is idempotent: it replaces the existing demo set rather than stacking duplicates. Removal hard-deletes every `[Demo] `-prefixed plant (including archived ones) and its care history, and reports the removed count via Snackbar. No Room migration — demo plants are identified purely by name prefix, so DB stays at v7 (#523)
- Plant Detail tabs now let you adjust a plant's schedule **inline**: change the watering interval on the Water tab, and the fertilizing interval and liquid-fertilizer mode on the Fertilize tab — no need to open the Edit screen. Changes save immediately and the tab's stats/chart update right away; the Edit screen stays the place to change a plant's name, room, notes, and photo (#436)
- Each Plant Detail tab now shows a small **insights** summary: the Water/Fertilize/Repot tabs show how many times you've done that care and the average interval between events (Repot also shows when it was last done), and the Photo tab shows the photo count and the first/latest photo dates (#436)

### Changed
- Plant Detail now organises care into per-action tabs — **Water · Fertilize · Repot · Photo** — shown below the plant photo. The watering-history chart lives under the Water tab (with recent misting), the photo gallery under the Photo tab, and each of Fertilize/Repot shows its own care history; Prune and Note stay in the full care-history list below the tabs. The quick-log stat chips and the **+** log button are unchanged. First step of the larger Plant Detail restructure (#436)
- The Plant Detail per-action tabs (#436) now ship **behind a feature flag**, off by default. Turn it on via Settings → (tap the version row 5 times) → Developer → **Plant Detail tabs** to switch between the new tabbed layout and the classic single-page Plant Detail at any time (#436)
- Dependencies: the watering-history chart library (Vico) moved from 2.0.0 to 2.5.2, and the calendar library from 2.7.0 to 2.10.1 — both within their existing API lines, so no user-visible change. Vico **3.x is deliberately not adopted**: it is a Kotlin Multiplatform rewrite that drops the `vico.core.*` packages and swaps AndroidX Compose for JetBrains Compose Multiplatform, which would mean rewriting the whole chart component. Dependabot is now configured to skip Vico major versions so it stops proposing that migration weekly (#515 #518)
- Build tooling: Gradle wrapper 9.6.1 → 9.7.0, KSP 2.3.10 → 2.3.11, `desugar_jdk_libs` 2.1.4 → 2.1.5, and CI's `actions/setup-java` 5.6.0 → 5.7.0. No user-visible change (#517 #536 #537 #539)

### Fixed
- Plant Detail: the watering-history chart's axis labels, axis lines, and guidelines were rendered in white on the light chart surface when the app's in-app theme was set to **Light** while the device's system theme was **Dark**. Vico's default chart theme derives those colours from `isSystemInDarkTheme()` rather than the app's Light/Dark/System toggle (#139), so a forced-Light app on a Dark device drew dark-theme (white) chart chrome. The chart now provides an M3-derived Vico theme (`ProvideVicoTheme(rememberM3VicoTheme())`) so its colours follow the app's actual Material theme in both light and dark modes
- Settings: rapid taps on the version row (developer-mode unlock countdown), the Developer mode switch, backup export/import results, and the new debug actions could each post a Snackbar on the same host at once, so one message could dismiss or immediately supersede another before it was readable. All Settings snackbar messages now go through a single ordered queue with one collector, so a newer message still replaces an older one but never races it (#522)

---

## [0.20.1] - 2026-07-30

### Fixed
- CI: the release job's `Run release unit tests` step (`gradle testReleaseUnitTest`) was failing on `main` after the AGP 9 toolchain bump, because AGP 9.0 defaults `android.onlyEnableUnitTestForTheTestedBuildType` to `true` and no longer creates unit-test tasks for the release build type. Restored the pre-AGP-9 behaviour via `gradle.properties` so `testReleaseUnitTest` exists again; no user-facing change (#496)

---

## [0.20.0] - 2026-07-29

### Changed
- Build toolchain upgraded to **Android Gradle Plugin 9.3.1, Gradle 9.6.1, Kotlin 2.3.10, and KSP 2.3.10** (from AGP 8.13.2 / Gradle 8.14.5 / Kotlin 2.1.21). Newer AndroidX libraries require it — `androidx.core:core-ktx` 1.19.0 mandates AGP 9.1.0+ — and this bump also pulls in lifecycle 2.11.0, Compose BOM 2026.06.01, kotlinx-coroutines/serialization 1.11.0, and MockK 1.14.11. No user-facing behaviour changes; this is a developer/build-tooling update (#201)
- Developer tooling: added **Detekt** (with the `detekt-formatting` plugin, wrapping ktlint's formatting rules) for automated code-style and code-smell enforcement. Runs on every PR via a new `Run Detekt` step in the `test` CI job and fails the build on new violations. Configuration lives in `config/detekt/detekt.yml` (formatting rules on; the noisy `FunctionNaming` and `MagicNumber` rules are disabled as false-positives for `@Composable`/test naming and Compose `dp`/`sp` literals). Existing non-auto-fixable smells are frozen in `config/detekt/baseline.xml` so only newly-introduced issues fail. All auto-fixable formatting was applied across the codebase in the same change; no runtime behaviour changed (#85)

### Added
- Settings → **Appearance** (new section at the top): a **Theme** segmented control to choose **Light**, **System**, or **Dark**. "System" (follow the device) is the default and preserves the previous behaviour; the choice applies app-wide immediately and persists across launches and through backup/restore (backup schema v6) (#139)
- Backup/restore now includes the **Photo reminder** ON/OFF setting (Settings → Reminders), so moving to a new device no longer silently resets it to the default. Backup schema bumped to v5; older backups without the field restore it to the default (off) (#480)
- Full-screen photo viewer now shows each photo's exact capture/log date (e.g. "Jun 10, 2026") as a labelled chip near the bottom, below the "N / M" page indicator. The date is shown for every photo — including when there's only a single photo and the position indicator is hidden — and reads from the photo's own timestamp so swiping updates it per page. Grid thumbnails are unchanged (#445)
- Settings → Reminders: new "Combine reminders" toggle lets you get a single digest notification ("3 plants need care") instead of one notification per overdue/due-soon plant. Default is off (one per plant, unchanged behaviour); the combined notification opens the Plants list and doesn't offer the per-plant "Skip watering" action. Round-trips through backup/restore (backup schema bumped to v4) (#474)

### Fixed
- Bulk multi-select actions (bulk care logging, "Move to Graveyard", and its undo) now apply as a single atomic database transaction. Previously each selected plant was written one at a time, so a process kill mid-action could leave the batch partially applied (e.g. 3 of 5 plants archived); the change is invisible in normal use but prevents that inconsistent state (#448)

---

## [0.19.0] - 2026-07-23

### Changed
- Add Care Log: selecting the **Photo** care type now reveals **Take photo** and **Choose from gallery** buttons inline, right in the photo section, so a single tap goes straight to the camera or the system picker — no intermediate pop-up sheet and no separate add-photo tap. Other care types (where a photo is an optional attachment) keep the compact add-photo icon that opens the source sheet. The redundant "a photo is required" hint was dropped — the two prominent buttons make the requirement self-evident, and the Save button stays disabled until a photo is added. The camera permission rationale / settings deep-link behaviour is unchanged (#443)

### Fixed
- Full-screen photo viewer no longer reveals a thin strip of the PlantDetail screen under the status/notification bar. Everything behind the viewer is now painted solid black (including the status-bar area, with light status-bar icons on top), so it reads as one deliberate full-dark overlay; the close/delete buttons stay clear of the status bar (#444)

---

## [0.18.0] - 2026-07-21

### Added
- Plant list sort dropdown: new "Cared for today" entry (below the existing sort options) that filters the list to only plants with at least one care log recorded today (`loggedAt.toLocalDate() == today`, any care type — Water, Fertilize, Prune, Mist, Repot, Note, or Photo). Rows are ordered by most-recent care-log timestamp; the ASC/DESC toggle acts on that recency (DESC = most-recently-cared first, ASC = earliest-in-the-day first). The selection persists in DataStore alongside the other sort options, room filter chips still apply on top, no date-group headers are shown, and an empty state ("No plants cared for yet today") appears when nothing has been cared for today. No new database column or migration — computed from existing `care_logs` (#415)
- Plant list: tap and hold a plant to enter multi-select mode. A checkbox indicator appears on every plant card (cards keep the same height as normal) and the top bar switches to a contextual bar showing the selected count, a clear button, and a select-all action. A compact bulk action sheet slides up from the bottom immediately and stays up while you keep selecting, offering the bulk care actions as a horizontally-scrollable chip row (Water, Fertilize, Prune, Mist, Repot — mirroring the Add Care Log selector) plus an inline "Move to Graveyard", each applied to every selected plant. The Plants/Calendar bottom navigation is hidden while selecting so the sheet and the list above it get more room. Bulk care logs directly with sensible defaults (watering uses "Just right" feedback) and skips the per-plant interval-suggestion and photo-reminder dialogs; bulk "Move to Graveyard" asks for confirmation and shows an undo snackbar.

### Fixed
- `CareSchedule.computeSuggestedInterval()` no longer suggests a 0-day watering interval when two waterings land on the same calendar day (`JUST_RIGHT` branch). The result is now clamped to a minimum of 1 day for all feedback branches (#446)
- Watering history chart: displayed watering intervals are now floored at 1 day, so two waterings less than 24h apart no longer produce a sub-1 "Average interval" (e.g. "0.5 days") or a fractional chart point. The interval y-axis now shows whole-number, de-duplicated "Nd" labels instead of repeated truncated values like "0d" appearing twice (#446)

---

## [0.17.0] - 2026-07-15

### Added
- Plant Detail: the Watering and Fertilizing stat chips are now tappable to quick-log care in place, so common care actions no longer require opening the separate Add Care Log screen. Tapping the Watering chip opens the water-feedback bottom sheet (soil-state question) and logs a watering; tapping the Fertilizing chip logs a fertilizing directly for regular plants, or opens the combined "Water & fertilize" sheet for liquid-fertilizer plants (paired water+fertilize, ADR-0008/ADR-0017). Reuses the shared `QuickLogUseCase` and the interval-suggestion / photo-reminder dialogs already on the screen (photo reminder suppressed while the suggestion dialog is showing, matching PlantListScreen). The `+` FAB and full Add Care Log screen are unchanged for other care types (#434)

### Fixed
- Calendar: liquid-fertilizer plants in the day sheet now show a water-only quick-log button alongside the combined water+fertilize button, mirroring the plant list card. Previously the only quick action was water+fertilize, forcing a fertilizing log even on a day when only watering was due.

### Changed
- The quick-log water/fertilize buttons are now a single shared `QuickLogButtons` component used by both the plant list card and the calendar day sheet, so the two surfaces stay identical in appearance and behaviour. The calendar day-sheet buttons adopt the plant card's styling (vertical stack, combined water+fertilize button with a `+`).

---

## [0.16.0] - 2026-07-15

### Changed
- `CareSchedule`: a plant with a watering interval configured but no watering history is now reported as due today (instead of "Not scheduled"), so it shows the due-today treatment on the plant list, the daily reminder run, and the calendar; a `wateringDueDateOverride` (skip watering) still takes precedence. A plant with a fertilizing interval configured but never fertilized becomes due 30 days after the plant was added (`createdAt + 30d`), giving newly acquired plants a grace period before feeding, then follows normal overdue math thereafter. Plants with no interval configured remain "Not scheduled". The plant list chip still shows "Never watered" / "Never fertilized" until the first corresponding log exists — only the due-status/sort/calendar/notification treatment changes, not the chip wording (#428, supersedes #391)

---

## [0.15.1] - 2026-07-14

### Fixed
- Calendar: plants with liquid fertilizer enabled no longer show a standalone fertilize entry — since fertilizing happens together with watering (ADR-0008/ADR-0017), these plants now contribute to the Calendar only via their watering due date, and the day sheet no longer sorts them into "Overdue" solely because fertilizing is overdue (#423)

---

## [0.15.0] - 2026-07-13

### Added
- Calendar tab with month view showing plants due per day, with quick-log from the day sheet (#414)

### Fixed
- Photo reminder: taking a photo from the reminder dialog now also creates a `PHOTO` care log entry (not just a `plant_photos` row). The photo shows up in the plant's care history and as a marker on the watering-history chart, matching the "Add photo care log" flow (#416)

---

## [0.14.0] - 2026-07-10

### Added
- Plant list: date-group dividers (Overdue / Today / Tomorrow / dated / Later / Not scheduled) when sorting by Watering due, Fertilizing due, or Both due; toggling ASC/DESC reverses the whole group sequence, including Not scheduled moving to the front on ASC. Alphabetical and Recently added stay flat (#399)

### Changed
- Watering history chart line is now a smooth cubic (Catmull-Rom) curve through the watering points instead of straight zig-zag segments (#125)
- Photo reminder now also triggers after using the quick water/fertilize buttons on the plant list — not just when opening Plant Detail; the reminder still respects the Settings toggle, the 30-day interval, and the once-per-session-per-plant rule (shared with Plant Detail), and its "Take photo" button launches the in-app camera and saves to the plant's gallery (#407)

### Fixed
- Plant Detail (and every other screen with a back arrow): rapidly double-tapping the back button no longer leaves the app on a blank white screen. `popBackStack()` calls are now guarded on the owning back stack entry's lifecycle so a second same-frame tap no-ops instead of popping a second entry off the stack (#408)

---

## [0.13.0] - 2026-07-03

### Added
- Watering events now appear as individual water-drop icons on the watering history chart; the chart line connects each individual watering at day-level precision (instead of monthly averages) so each icon sits exactly on the line (#362 #366)
- Tapping a care event marker icon on the watering history chart now opens a popup showing the care type and the date(s) of the event(s) at that position (#363)
- Photo reminder: optional global toggle in Settings that prompts you to take a photo when a plant hasn't been photographed in 30 days; shown once per session per plant when opening Plant Detail; "Take photo" button launches in-app camera and saves to the plant's photo gallery (closes #233)

### Fixed
- Reminders now fire at the user-configured time instead of always at 09:00; `MainActivity` was calling `ReminderScheduler.schedule()` without hour/minute on every launch, resetting the periodic work to the 9:00 default

---

## [0.12.1] - 2026-06-20

### Fixed
- BackupManager: skip photo file cleanup after a successful DB transaction to prevent dangling URI references (fixes #175)
- build.gradle.kts: add file-existence guard for release signing config; revert `?: error(...)` env-var fallbacks to `?: ""` so `assembleDebug` never breaks on machines that have `release.keystore` but no env vars set (fixes #129)
- Skip watering stepper dialog: the +/− row now fills the dialog width with centred layout, visually balanced with the Cancel/Confirm action row (#170)
- Confirmed `quickLog()` clears `wateringDueDateOverride` on all WATER paths (direct quick-water, paired WATER for liquid-fert, `quickLiquidFertilizeWithFeedback`) — fix was previously landed in #264 and #345 (#211)

### Changed
- Care history list and Plant Graveyard now show an exact date (e.g. "Jun 10, 2026") for events older than 14 days; the PlantCard "last watered/fertilized" chips and Plant Detail stats always show relative days (#387)
- WateringHistoryChart: extract hardcoded date format patterns to named constants (fixes #109)
- Skip watering button on Plant Detail is now an `OutlinedButton` below the watering stats row; previously a plain `TextButton` (#170)
- Extracted `BackupManagerInterface` from `BackupManager` and injected it into `SettingsViewModel` constructor (default remains the real `BackupManager`) to enable unit-testing with a fake; `importBackup()` now keeps `isBackupInProgress` true while the `FutureSchemaWarning` dialog is shown; added 5 `SettingsViewModelTest` cases covering all `isBackupInProgress` state transitions (#372)
- Refactored `clusterMarkersByCx` in `WateringHistoryChart.kt` to use a named `PositionedMarker(cx, marker)` data class instead of `Pair<Float, CareEventMarker>`, improving readability (#359)

---

## [0.12.0] - 2026-06-15

### Added
- Plant Graveyard: deleting a plant now moves it to an archive; restore or permanently delete archived plants from Settings → Plant Graveyard (#329)

### Fixed
- Navigation is now blocked during backup export and import; a non-dismissable progress dialog prevents leaving the Settings screen mid-operation, avoiding corrupt exports and incomplete restores (#365)

---

## [0.11.0] - 2026-06-13

### Added
- Care event markers on the watering history chart: per-care-type Material icons drawn inside the chart (via Vico `Decoration` API) at the bottom of the plot area, positioned at day-level precision within each month column; same-day events stack vertically; markers scroll with the chart and update with time-range chip changes (#231)
- Care event icons now stack when logged on consecutive days (proximity-based clustering groups icons within 14 dp of each other, not just exact same-day events) (#355)

### Fixed
- Reminder could fire at 09:00 instead of the user-configured time on installs where the time picker was never explicitly confirmed; default reminder time is now written to DataStore on first launch so rescheduling paths always use the correct hour (#356)
- "Last: x days ago" on watering and fertilizing chips (PlantDetail, PlantList cards, care-log history) now uses calendar-day comparison instead of a rolling 24-hour window, so a late-evening care event correctly shows "Yesterday" the following morning (#351)
- Watering chart now updates immediately when a new watering is logged while the detail screen is open (#114)

### Changed
- CI: opt into Node.js 24 for all actions via `FORCE_JAVASCRIPT_ACTIONS_TO_NODE24=true` before June 16 deadline (#336)
- CI: remove redundant `ANDROID_HOME` env override from Gradle steps
- Code: replace deprecated `Icons.Filled.Notes` with `Icons.AutoMirrored.Filled.Notes`
- Code: suppress deprecated `statusBarColor` API in Theme.kt
- Tests: add `@OptIn(ExperimentalCoroutinesApi::class)` to ViewModel test classes
- Combined quick-water-fertilize button on liquid-fertilizer PlantCards now opens a feedback bottom sheet before logging, matching the standalone quick-water button behaviour; adaptive interval suggestion fires after save (#344)

---

## [0.10.0] - 2026-06-11

### Added
- Delete individual photos from the plant gallery: long-press a thumbnail or tap the trash icon in the full-screen viewer; deleting a care-log photo preserves the log entry (#306)

### Changed
- Saving a Photo care log entry now updates the plant's cover photo to the attached image (#304)
- Quick-water button on plant cards now opens a feedback bottom sheet (Still wet / Just right / Too dry) with Just right pre-selected; tapping Log in the default state still requires only 2 taps. Feedback other than Just right can now be recorded without opening the Add Care Log screen, and the adaptive watering interval suggestion fires from this path too (#126).

### Fixed
- Adding the same photo URI twice in Add/Edit Plant no longer shows a duplicate thumbnail (#317)
- `BackupSerializerTest.fullRoot()` now includes all `BackupPlant` fields so future nullable additions are caught by the round-trip test (#288)

---

## [0.9.0] - 2026-06-08

### Added
- Photo gallery: delete individual photos from the full-screen viewer; a confirmation dialog removes the photo from the care log entry (the log is preserved; the photo file stays on the device); if the deleted photo was the cover, the cover falls back to the next most-recent gallery photo (#306)
- Tapping the cover photo on Plant Detail opens the full-screen photo viewer (#307)
- Full-screen photo viewer now supports swipe left/right to navigate all gallery photos; opens at the tapped photo's index; shows a "2 / 5" position indicator when there are multiple photos (#308)
- Per-plant photo gallery: adding a photo in AddEditPlant now appends to a gallery instead of replacing the cover; Plant Detail shows a unified scrollable gallery of plant and care-log photos sorted by date, with a full-screen viewer on tap; backup/restore includes all gallery photos (#290)
- In-app camera capture for plant and care log photos; tapping the photo button shows a bottom sheet with "Take photo" and "Choose from gallery"; runtime CAMERA permission requested with rationale dialog on first denial and Settings deep-link on permanent denial; graceful Snackbar error on devices without a camera (#134)
- `AddEditPlantScreenTest` and `AddCareLogScreenTest`: 5 new Compose screen tests per screen covering camera paths — bottom sheet on photo button tap, gallery option visible, no-camera Snackbar, permission rationale dialog, permanent-denial settings dialog (#294)
- Robolectric migration test for MIGRATION_3_4 verifies plant_photos seeding from coverPhotoUri (#303)

### Fixed
- Photo care log entry: save button is now disabled (dimmed) until a photo is attached; an inline error hint is shown below the photo picker when `CareType.PHOTO` is selected and no photo has been chosen (#305)
- Unique constraint on `(plantId, uri)` in `plant_photos` prevents duplicate gallery entries; DB v4→5 (#301)

### Changed
- Extracted shared camera/permission/file-cleanup logic into `rememberCameraPhotoState` + `CameraPhotoDialogs`; `AddEditPlantScreen` and `AddCareLogScreen` each call the shared composable instead of duplicating the ~80-line camera block (#293)
- `BackupSerializerTest`: add assertion that `encodeDefaults = true` emits explicit `null` keys in serialized JSON, guarding against silent regression if the setting is ever removed (#59)
- `SettingsViewModelTest`: fix defaults tests to stub non-default DataStore values (`false`/`21`/`30`) so assertions can only pass if the DataStore mapping path was actually followed; remove untestable `null`-key tests where the fallback default equals the `stateIn` initial value (#63)
- `AddCareLogViewModelTest`: add `advanceUntilIdle()` before assertions in the edit-mode tests so synchronisation is explicit and not reliant on `UnconfinedTestDispatcher` eagerness (#64)
- `ReminderWorker.buildCareBody()`: move all five hardcoded notification body strings to `strings.xml`; overdue counts now use `R.plurals` resources consistent with existing plurals patterns (#281)

---

## [0.8.1] - 2026-06-04

### Added
- Care history on plant detail screen collapses to 5 most recent logs by default; a chevron chip below the list expands to show all logs and collapses back, with animated rotation (#253)

### Changed
- All hardcoded UI strings moved to `strings.xml`; extracted shared `SettingsItemRow` composable in SettingsScreen (#220, #272)
- Move quick-log else-branch Snackbar message to `strings.xml` (#248)
- `WateringFeedback` and `CareType` domain enums are now plain Kotlin enums; `displayName`, `emoji`, `icon` moved to `ui/util/EnumResources.kt` extension functions; all display strings routed through `strings.xml` (#276)
- `strings.xml`: remove 12 duplicate/redundant keys introduced in #274; update all call sites to canonical keys; rename `settings_back_content_description` → `cd_back` (#275)
- Reviewer NON-BLOCKING findings now tagged SMALL/LARGE; orchestrator asks human with a recommendation before filing a new issue or fixing in-PR (#259)

### Fixed
- WhatsNewSheet: "Got it" button is now always visible at the bottom of the sheet even when many release entries are present; `LazyColumn` constrained with `Modifier.weight(1f)` so it cannot push the button off-screen (#214)
- PlantCard fertilizing chip for liquid-fertilizer plants now shows a time-based label instead of static "With watering": shows "Due with next watering" when due/overdue, or the regular countdown ("In X days") when not yet due (#267)

---

## [0.8.0] - 2026-06-02

### Added
- Per-plant liquid fertilizer toggle on Add/Edit Plant screen; FERTILIZE logs with Liquid type auto-create a paired WATER log at the same timestamp (#56)
- Fertilizer type selector (Liquid / Solid chips) on the Add Care Log screen, pre-selected from plant default (#56)
- PlantCard and PlantDetail fertilizing chip shows "With watering" label for liquid-fertilizer plants; quick-fertilize button on the plant list card auto-creates a paired watering log for liquid-fertilizer plants (#56)
- Reminder notifications: liquid-fertilizer plants show "Fertilize with watering" in the watering alert instead of a standalone fertilizing notification (#56)
- What's New sheet now shows the full release history, grouped by version, newest first, and is scrollable (#212)
- "What's New" row in Settings — reopens the release history sheet at any time without affecting the auto-show trigger (#212)

### Changed
- Watering feedback chips reframed around observable plant/soil state: "Still wet" (was "Too soon"), "Just right" (unchanged), "Too dry" (was "Too late"); feedback question changed to "What did you find?" (issue #161)
- Move hardcoded quick-log content descriptions and Snackbar messages to strings.xml (issue #91)
- Move hardcoded SettingsScreen section-header strings to strings.xml (issue #158)
- Move hardcoded interval-suggestion AlertDialog strings to strings.xml (issue #154)
- WhatsNewSheet: move hardcoded UI strings (title, dismiss button, section headings) to strings.xml (issue #215)
- WhatsNewContent: enforce newest-first ordering by adding `versionCode` field to `ReleaseNotes` and sorting at render time (issue #219)
- CI: gate release job on `test` job (unit tests + lint); release job now also runs `testReleaseUnitTest` and `lintRelease` before producing the APK (#84)
- WateringHistoryChart: remove unreachable `coerceAtLeast(0)` on totalMonths (issue #113)
- Agent definitions in `.claude/agents/` refactored (#221, PR #222): removed dead `gh` CLI blocks; `reviewer.md` slimmed; trigger-style `description` and `model:` field added per agent; subagents granted read-only MCP GitHub tools
- BackupManager: add comment explaining why `CURRENT_SCHEMA_VERSION` was not bumped when `wateringDueDateOverride` was added (issue #188)

### Fixed
- `quickLog()` now clears `wateringDueDateOverride` after logging WATER (and liquid-fertilizer auto-paired WATER), matching `AddCareLogViewModel` behaviour (issue #210)
- PlantCard: add accessibility contentDescription to liquid-fertilizer quick-log button (issue #251)
- `SkipWateringReceiver.onReceive()` now guards on `intent.action == ACTION_SKIP_WATERING` before processing, consistent with `BootReceiver` convention (issue #178)
- Hardcoded strings in the skip-watering stepper dialog and button moved to `strings.xml`; day count uses a proper `pluralStringResource` resource (issue #179)
- "What's New" row title and subtitle in `SettingsScreen` moved from hardcoded literals to `strings.xml` entries (`settings_whats_new_title`, `settings_whats_new_subtitle`) (issue #216)
- CI: `gh release create` now passes `--target "${{ github.sha }}"` so the release tag is anchored to the exact main commit that triggered the push, not the default branch HEAD; fixes incorrect release notes when the repo's default branch is `develop`

---

## [0.7.2] - 2026-05-25

### Changed
- CI: release job now automatically creates a GitHub Release with the signed APK attached and auto-generated release notes on every push to `main`

---

## [0.7.1] - 2026-05-25

### Changed
- Dependency upgrades: AGP 8.7.3 → 8.13.2, Kotlin 2.0.21 → 2.1.21, KSP 2.0.21-1.0.28 → 2.1.21-2.0.2, Gradle 8.9 → 8.14.5, Compose BOM 2024.11.00 → 2026.05.01, Room 2.6.1 → 2.8.4, Lifecycle 2.8.7 → 2.10.0, Navigation 2.8.4 → 2.9.8, DataStore 1.1.1 → 1.2.1, WorkManager 2.10.0 → 2.11.2, core-ktx 1.15.0 → 1.18.0, activity-compose 1.9.3 → 1.13.0, desugar_jdk_libs 2.1.3 → 2.1.4, kotlinx-coroutines 1.9.0 → 1.10.1, kotlinx-serialization 1.6.3 → 1.8.1, Robolectric 4.13 → 4.16.1, Turbine 1.2.0 → 1.2.1; compileSdk bumped 35 → 36 (#16)

### Fixed
- BackupManager: restore no longer loads all photo bytes into memory at once; each photo is now streamed to a temp file during ZIP traversal and deleted immediately after copying to the destination, preventing OOM crashes on large backups (#193)
- BackupManager: temp photo files are now cleaned up when the user cancels the FutureSchemaWarning dialog; `onDismiss` callback added to `FutureSchemaWarning` and called from all dismiss paths in SettingsScreen (#195)
- BackupManager: partial temp photo file no longer orphaned in `cacheDir` if `copyTo` throws mid-write; map entry is inserted before the write so the outer `finally` can always reach the file (#196)
- BackupManager: export with photos to cloud SAF destinations (e.g. Google Drive) no longer produces a broken 0 KB ZIP; the full ZIP is now written to a local temp file first, then streamed to the destination URI in a single copy; photos restored from a previous import (stored as bare absolute paths) are now opened via `FileInputStream` so they are no longer silently skipped during re-export (#144)

---

## [0.7.0] - 2026-05-24

### Added
- Location suggestion chips on Add/Edit Plant screen: previously used room names appear as tappable chips below the Location field; tapping fills the field with the exact stored string; chips with a case-insensitive match to the current field text are highlighted (#137)
- Skip watering: tap "Skip watering" on the plant detail screen to push the next due date forward 1–7 days via a stepper dialog; the app then asks whether to permanently extend the watering interval (#168, #169)
- `wateringDueDateOverride` column on plants: when set, the effective due date is `max(computed, override)`; cleared automatically when a watering is logged (#169)
- "Unassigned" filter chip on plant list: shows only plants without a room assigned; chip is hidden and selection resets to "All" when all plants have rooms; single shared `getAllPlants()` Room subscription via private `allPlants` StateFlow; auto-fallback test added (issues #183, #184)

### Fixed
- Fix #180: `CareSchedule.daysBetween()` now uses calendar-day arithmetic (`ChronoUnit.DAYS.between`) instead of millisecond division, eliminating the spurious "interval − 1" suggestion when watering exactly on the due day with Just Right feedback.
- Watering history chart no longer shows "not enough data" or a blank area for infrequently-watered plants: predecessor outside the range window is used to anchor the first in-window interval; when no waterings fall inside the window the last two pre-range waterings produce an interval; single data points (2 total waterings) now render as a visible circle dot via Vico `PointProvider` (#117)
- Backup error message when importing a file without backup.json is now readable — was "not compatible File" (#38)
- Reminder schedule now updates to the restored time immediately after importing a backup (#41)
- Orphaned photo files are cleaned up when a backup restore fails mid-import (#35)
- Unreadable photos are silently skipped during export instead of producing malformed zip entries (#40)
- Backup export now fetches all care logs in a single query instead of one per plant (#36)
- Backup & Restore UI strings moved to strings.xml (#39)

### Changed
- CLAUDE.md dev workflow: reviewer step now correctly names `mcp__github__issue_write` for NON-BLOCKING findings; documents the 3-step inline comment API flow; notes that `APPROVE` and `REQUEST_CHANGES` are both blocked on same-account PRs — use `COMMENT` event; step 5 clarifies that `chore:`/docs-only PRs may omit CHANGELOG and `WhatsNewContent.kt` entries (#173, #174)

---

## [0.6.0] - 2026-05-20

### Added
- What's New bottom sheet — shown on first launch after each update, summarising changes for that version (issue #147)
- Interval suggestion shown as an editable AlertDialog instead of a Snackbar — tap Apply or adjust the value before confirming (issue #138)
- `CHANGELOG.md` — feature history now tracked per release (issue #143)
- MIT License file and README license section
- Keep screen on toggle in Settings — screen stays awake while the app is in the foreground; preference persists and round-trips through backup/restore (issue #140)

### Changed
- Keystores managed via GitHub Actions secrets; release signing set up in CI (issue #127)

### Fixed
- Overdue plants always show "Overdue" (not "Due today") when the due date has passed, regardless of time of day (issue #136)
- Adaptive watering interval suggestions (JUST_RIGHT / TOO_SOON) now correctly reflect the actual vs. stored gap (issue #105)
- TOO_LATE feedback: suggestion base is clamped to the stored interval when the user waters late, keeping the suggestion within the expected range (issue #159)
- StatChip no longer shows a "next:" prefix when care is overdue (issue #151)
- Soft keyboard no longer obscures the Notes field on AddEditPlant and AddCareLog screens (issue #135)
- Due-date comparisons now use calendar-day granularity — a plant watered at 08:00 no longer goes overdue at 08:01 on day 7 (issue #141)

---

## [0.4.2] - 2026-05-14

### Fixed
- Room now hard-crashes at startup if a DB schema version bump ships without an explicit `Migration` object; `1.json` baseline schema committed (issue #8)

---

## [0.4.1] - 2026-05-14

### Added
- "Water + Fertilize due" combined filter in the sort dropdown — shows only plants where both watering and fertilizing are due or overdue (issue #78)
- Unique per-plant notification IDs; tapping a reminder deep-links directly to that plant's detail screen (issue #7)

---

## [0.4.0] - 2026-05-13

### Added
- Larger plant images — 90 dp edge-to-edge thumbnail on list cards; 280 dp hero image bleeding behind the status bar on the detail screen (issue #29)

---

## [0.3.0] - 2026-05-11

### Added
- Watering history line chart on the plant detail screen (Vico); time-range chips 1M / 3M / 6M / 12M / All; auto-scrolls to the latest data (issue #18)

### Changed
- Release builds now enable R8 minification and resource shrinking (issue #4)

### Fixed
- Photo gallery refactored to accept a URI list instead of a `CareLog` list (issue #6)

---

## [0.2.0] - 2026-05-08

### Added
- Version management — `version.properties` file and `bump-version` GitHub Actions workflow
- Sort-order controls on the plant list: Alphabetical, Watering due, Fertilizing due, Recently added — persisted via DataStore (issue #21)
- Countdown labels on plant list cards and the detail screen: "In X days", "Due today", "Overdue by X days" with colour coding (issues #32, #55)
- Quick Water and Fertilize buttons on each plant card (issue #19)
- "Water + Fertilize due" filter in sort dropdown (issue #78)

---

## [0.1.0] - 2026-04-30

### Added
- Plant library — add, edit, and delete plants with a cover photo
- Care logging — WATER, FERTILIZE, PRUNE, MIST, REPOT, NOTE, PHOTO types with timestamps and optional notes
- Adaptive watering interval — the app suggests adjusted intervals based on user feedback (Too soon / Just right / Too late) after each watering
- Daily care reminders via WorkManager — survives process death; configurable time in Settings
- Settings screen — notifications toggle, daily reminder time picker
- Nature-themed Material 3 light/dark theme
- Local backup and restore — export and import a `.yapt` ZIP via SAF with optional photo inclusion (issue #22)
- Photo gallery per plant; care history timeline
- DataStore preferences for all user settings
- GitHub Actions CI/CD — debug APK on every push; release APK on push to main
- In-place APK upgrade support via a committed debug keystore (issue #17)
- Custom care log dates and the ability to edit existing log entries (issue #20)
- Default watering-feedback chip pre-selected to "Just right" on new WATER logs (issue #30)
- Post-restore navigation: after a successful restore the app navigates to the plant list and shows a count Snackbar (issue #37)
- Phase 1 unit tests: `CareSchedule` and `DateUtils`; JaCoCo coverage enabled (issue #46)
- ViewModel unit tests for all five screens using MockK + Turbine (issue #48)
- BackupManager instrumented integration tests (issue #50)
- Compose / UI screen tests for all five screens (issue #51)
- CI instrumented tests on PRs when relevant files change (issue #87)
- Instrumented tests run on PRs that touch app source or test source (issue #87)
