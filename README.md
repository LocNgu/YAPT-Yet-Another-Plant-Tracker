# YAPT – Yet Another Plant Tracker

An offline-first Android app for tracking your houseplants and their care history.

## Features

- **Plant library** — Add plants with a photo, name, species, and room/location
- **Guided Add plant** — **Add plant** (and adding from a propagation) walks through four short steps — Name and location, Photo, Care, Review — with a progress bar and a short intro on each step. Only the name is required and care reminders stay off unless switched on; rarer settings (dormancy, seasonal strength, repotting) sit under a collapsed **More options** section, and an (i) icon next to the less obvious settings explains them (also on Edit Plant). The Review step summarizes everything, each line jumping back to its step, and holds the single **Add plant** save; the draft survives the app being closed in the background
- **Home tab** — The first tab and the screen the app opens on (tab order Home · Plants · Calendar · Settings): every due care item — watering, issue treatments, fertilizing, custom reminders, repotting, and optional progress photos — as a grid of square plant tiles grouped by care type, with watering split into Watering · Overdue / Today / Tomorrow (the other sections show only what is overdue or due today). A **Watered today** section right after Watering · Today lists the plants already watered today as round photos with a check badge (five, then a **+N** circle that expands the row; tap a photo to open that plant's Water tab). Section headers show how many plants they cover, stay pinned at the top while you scroll and collapse on tap; tap a tile to open the plant on the matching Plant Detail tab, or long-press it for just that task's quick actions (Water, Reschedule, Fertilize, Repot, Mark done, Take photo); Water and Water & fertilize open the same "Log watering" date picker as Plant Detail. The queue rolls over at local midnight while the app stays open
- **Care widget** — A resizable home-screen widget (from 2×2) shows how many plants need watering now and lists them under Overdue / Today / Tomorrow, using Home's own care queue (hidden and archived plants never appear). Tap a plant to open it on its Water tab (Fertilize for a water-and-fertilize task) or the header to open Home; it follows YAPT's light and dark palette and refreshes on the system's 30-minute cycle
- **Care logging** — Log watering, fertilizing, pruning, repotting, and photos from a plant's tabs or the quick-log buttons. Misting and standalone Notes can no longer be logged (free text goes in a log's notes field, a reminder or an issue), but entries you already logged stay in the history, editable and deletable, and backups containing them restore unchanged
- **Plant Detail tabs** — A plant opens on an **Overview** tab: Water, Reschedule and Fertilize (or Water + Fertilize for a liquid-fertilizer plant) buttons, a summary of last/next watering and fertilizing (relative text plus the date; "Dormant" when the schedule is suspended), and the plant's full care history at the bottom. The tab row reads Overview · Water · Fertilize · Photo, with Repot · Prune · Reminders · Issues behind the arrow (which shows an attention dot for an active issue, overdue reminder or overdue repot). The Water tab lists just its own waterings (five, then "Show more"); the care history appears only on Overview
- **Prune tab** — Log a prune on today or an earlier date from the same date picker as Repot, see how many prunings there are and when the last one was, and edit or delete this plant's prune entries
- **Propagation and plant families** — A **Propagate** tab on Plant Detail (after Prune) logs cuttings, divisions and offsets with the shared date sheet; it is log-only (no interval, reminder or Home task) and nudges the watering model to relearn a little faster. After saving, a dialog offers **New plant** (Add Plant prefilled with the species, room and "<Parent> (cutting)", already linked, with the parent's care settings copied in), **Existing plant** (a searchable picker) or **Not now**. A **Family** card shows "Propagated from" and the plants grown from this one, with link, add and unlink actions; relatives that are archived or hidden are labelled, and deleting a parent just unlinks its children
- **Fertilize without a schedule** — The Fertilize (or Water + Fertilize) button shows even when a plant has no fertilizing interval, so an occasional feeding can be logged without setting up a reminder first
- **Adaptive watering intervals** — A confidence-weighted model learns your watering interval from your own feedback, adjusting faster early on and settling down as its confidence grows; the Water tab's interval card shows how sure it is (Still learning · Getting there · Dialed in) and opens Schedule details on tap
- **Care history timeline** — Full chronological log per plant with photos
- **Care reminders** — Daily local notifications for overdue or due-today plants; an optional "Combine reminders" toggle collapses them into a single daily digest ("3 plants need care") instead of one notification per plant. A "Notify for fertilizing" toggle suppresses reminders for plants whose only due care is fertilizing
- **Check-in reminders** — A watering-due reminder is titled "Check {plant}" with two actions: **Watered**, and **Not now** (pushes the due date back a day)
- **Drain-water reminder** — After watering, YAPT reminds you 30 minutes later to check plant saucers and pour away standing water — a dismissible in-app modal while YAPT is open, or a background notification otherwise. Off in Settings → Reminders
- **Seasonal watering** — Watering intervals automatically stretch in winter and compress in summer based on your device's timezone/hemisphere, with a Mild/Standard/Strong amplitude picker (and an Off setting) in Settings. Each plant's **Seasonal strength** control (Add/Edit Plant and the Water tab) follows the app default, sets its own Custom strength (Mild, Standard or Strong, kept even when the global setting is Off), or pins the plant to opt it out of seasonal changes entirely. Plant Detail shows today's seasonally adjusted interval (e.g. "Every 9 days · winter (base 8d)") rather than the one saved at the last edit; tap it to open Schedule details. Edit Plant's watering slider starts at that same live interval, with an "Adjusted for winter · base 8 days" line under it when the season moves it off the base, and saving without moving the slider leaves the schedule alone
- **Dormancy window** — Give a plant the months it rests (e.g. Nov–Feb, wrapping the new year is fine) on Add/Edit Plant or under **More options** on the Water tab's interval card. While dormant, watering and fertilizing reminders pause, the plant shows as Dormant on the Plant List and Calendar (without counting as due), and Schedule details explains the suspended schedule. Optionally keep watering on a fixed 1–12 week dormant cadence instead of a full pause — it ignores seasonal/adaptive changes and shows up normally in due lists, Calendar, and reminders, while fertilizing stays paused. Waterings that span the rest period don't teach the adaptive model, and the first watering afterwards lowers its confidence by one step
- **Fertilizing active seasons** — Choose which of Spring, Summer, Autumn, and Winter a plant fertilizes in (default: all four), at its one fertilizing interval, on Add/Edit Plant or the Fertilize tab. A plant is never due or overdue for fertilizing during an inactive season and becomes due on the first day it re-enters an active one; seasons follow your device's timezone/hemisphere
- **Fertilizing pause after a repot** — Fertilizing is not due until 30 days after the latest repot (for fed and never-fed plants alike, then moved out of inactive seasons as usual), even if you fertilize in between. The Fertilize tab shows "Paused after repotting until <date>" while it applies, and Home, Plant List, Calendar and Plant Detail all agree on the date
- **Repotting reminder** — Give a plant its own repotting interval in months (3–36); a due or overdue repotting joins the daily care notification, and logging a Repot resets the schedule. Optionally pick preferred seasons on Add/Edit Plant so the recurring date snaps to the first day of the nearest preferred season instead of landing off-season
- **Seasonal repot planning** — The Repot tab's "Plan repot" button picks one of the next four seasons (e.g. "Planned: spring 2027", with Edit and Clear); a plan needs no repotting reminder, is due for the whole season and overdue only once it ends, shows up on Home and in the daily notification, and clears itself when you log a repot
- **Repotting overview** — A page in Settings' Overviews section listing active plants by how long ago they were last repotted — pick Never, 1+, 2+, or 3+ years (the choice is remembered; a never-repotted plant counts from the day it was added) — with planned repots grouped on top; tap a row to open its Repot tab, or long-press for Repot… / Plan repot… (Change plan… / Clear plan on a planned plant). Never adds anything to Home or notifications
- **Watering overview** — A read-only page in Settings' Overviews section showing how often every plant needs water: a count line and proportion bar, then groups for every 1–3, 4–7, 8–14 and 15+ days, plants resting for the winter, and plants with no watering schedule. Each row shows the plant's interval and next watering; tap it to open the plant's Water tab. Intervals follow today's season
- **Interval steppers** — Every interval slider (watering, fertilizing, repotting, dormant watering cadence) has −/+ buttons for exact one-step nudges plus a light haptic tick while dragging; on Plant Detail's watering and fertilizing cards, a quick burst of taps saves as a single change
- **Custom reminders** — Add any number of free-text recurring reminders to a plant (e.g. "apply neem oil every 7 days") for care no built-in type covers; mark one done to write a journal entry and start its next interval. Overdue or due-today custom reminders join the daily care notification
- **Plant issues** — Report an ongoing pest/disease/health problem on a plant from a dedicated "Active issues" card; tracks how long each issue has been ongoing and shows a purple badge on the plant list card. Optionally set up a linked treatment reminder in the same step; mark an issue resolved with an optional note
- **Adaptive watering resets on repot/room change** — Logging a Repot or moving a plant to a different room resets the adaptive model's learned confidence (a repot also freezes live learning for 4 weeks while the plant re-establishes); a plant with existing watering history but no learned confidence yet can also cold-start its estimate from that history instead of starting from scratch. Both show up in the Schedule details sheet's Recent adjustments
- **New-plant scheduling** — A plant with a watering interval but no waterings yet is due today from the start; a never-fertilized plant gets a 30-day grace period after being added before fertilizing comes due
- **Calendar view** — A bottom-nav Calendar tab shows a month view with a count badge on every day that has plants due (overdue plants roll onto today); tap a day to see the plants and quick-log water/fertilize straight from the list
- **Photo reminder** — Optional Settings toggle prompts you to photograph a plant you haven't pictured in 30 days; a one-tap "Take photo" button opens the in-app camera and saves straight to the plant's gallery
- **Room grouping** — Assign plants to rooms and filter the plant list by room; an "Unassigned" chip filters to plants with no room yet
- **Location suggestion chips** — Previously used room names appear as tappable chips on the Add/Edit Plant screen; tap to fill the field instantly
- **Countdown labels** — Each plant card shows "In X days", "Due today", or "Overdue by X days" for watering and fertilizing, colour-coded green/orange/red
- **Quick log buttons** — One-tap water and fertilize buttons on each plant card; no need to open the detail screen. On the plant detail screen, the Overview, Water and Fertilize tabs have always-visible Water/Fertilize buttons
- **Bulk actions** — Tap and hold a plant to enter multi-select mode (the selection survives switching rooms, sorting and searching; room chips holding selected plants show a dot), then apply a care action (Water, Fertilize, Prune, Repot) or move to the Graveyard for every selected plant at once from a bottom action sheet
- **Liquid fertilizer mode** — Mark a plant as using liquid fertilizer; fertilize logs automatically create a paired watering log at the same time
- **Watering actions with off-schedule reasons** — Plant Detail's **Water** and **Reschedule watering** buttons are always available. Tapping Water (or its liquid-fertilizer counterpart) opens a "Log watering" date picker pre-selected to today — confirm as-is for an instant log, or pick an earlier date to backfill a watering you forgot to log. For an on-schedule or early date the picker also offers **Soil was already too dry**, which tells the adaptive model the plant needed water sooner (and skips "Why now?"); it is hidden for a late watering or a gap that spans dormancy or an Away trip. Watering off schedule asks a reason worded for the direction it was missed: early asks "Why now?" — "The plant needed it" / "Just my schedule"; late asks "Why was it late?" — "Soil was still moist" / "Forgot, or no time" (a late watering can only hold or lengthen the interval, never shorten it). Reschedule watering opens a date picker directly with no reason prompt — Today / +1 / +2 / +3 days / a custom date — and never affects the adaptive watering model; all learning comes from the next actual watering
- **Reschedule delta chip** — When a reschedule is currently pushing a plant's watering due date out, Plant Detail shows a "Rescheduled +N days" chip above the Water/Reschedule row; tap it to revert instantly, with an Undo snackbar. Never affects the adaptive watering model — it's purely about the due date
- **Repot and Photo quick actions** — Plant Detail's Repot and Photo tabs have always-visible quick actions that open a "Log watering"-style date picker (defaulting to today) before logging: Repot anchors both the care log and the repot confidence-reset/freeze window to the picked date, and Add photo opens one sheet with an editable date plus Take photo / Choose from gallery buttons, updating the cover photo directly. The + button is gone: Add Care Log now only edits an existing log (opened from its edit button), and shows the log's type as a read-only header
- **Watering transparency sheet** — On the Water tab, tap the interval card's confidence row (marked with a trailing ">") to open **Schedule details** and see how the next watering date was derived (base interval, seasonal adjustment, learned confidence) plus a log of recent automatic adjustments; an "Ask before changing intervals" setting controls whether applying a suggested interval still asks for confirmation or applies silently with an undo option
- **Plant search** — A search icon in the Plant List top bar expands into an inline field that filters plants by name or species as you type, accent-insensitive ("grun" finds "Grünlilie"); works alongside room filters and every sort option
- **Sort controls** — Sort the plant list by Alphabetical, Watering due, Fertilizing due, or Recently added; sort direction toggleable; choice persists across restarts. An "Active issues" option filters the list to just plants with an ongoing pest/health issue
- **Cared for today** — A sort-dropdown entry that filters the list to just the plants you've logged any care for today, ordered by most-recent care first (toggle for earliest-first)
- **Date-group dividers** — When sorted by Watering due, Fertilizing due, or Both due, the plant list groups cards under Overdue / Today / Tomorrow / dated / Later / Not scheduled headers (plus a Dormant group for plants whose schedule is paused by their dormancy window)
- **Keep screen on** — Optional toggle in Settings keeps the display awake while you tend your plants
- **Watering history chart** — Line chart on the plant detail screen with a water-drop icon for each individual watering, connected at day-level precision; selectable time ranges (1M / 3M / 6M / 12M / All); care event markers show which care types were logged, and tapping a marker reveals the care type and date(s)
- **Stats** — Next-due countdown and last-care date for watering and fertilizing per plant
- **Photo gallery** — Per-plant gallery of all plant and care-log photos, sorted by date; tap any photo to open a full-screen swipe viewer that shows each photo's date; add photos via the gallery picker or by taking a new photo with the in-app camera; long-press or use the trash icon in the viewer to delete individual photos, or tap the viewer's star to make any photo the plant's cover (the current cover carries a star badge; deleting it moves the cover to the newest remaining photo). In-app camera captures are resized (max 1920 px) and saved as compact JPEGs to save storage; image files nothing references anymore (e.g. after deleting a plant or photo) are reclaimed automatically in the background
- **Plant Graveyard** — Deleted plants move to an archive in Settings; restore them or remove them permanently
- **Hidden plants** — **Hide plant** on Edit Plant takes a living plant off the Plants list, Home, reminders, the Calendar, the Watering and Repotting overviews and the away-mode sitter lists without moving it to the Graveyard (with an Undo snackbar). Settings → Hidden plants (shown while any plant is hidden) lists them with **Unhide** and opens Plant Detail on tap, where care can still be logged; hiding keeps all history, photos and schedule data
- **Away mode** — Plan a trip in Settings (edit its dates, cancel it, or tap **I'm back** to end it early). No care reminders are sent on away days and they resume by themselves the day after; due dates and learned intervals stay untouched, and waterings logged during the trip don't teach the adaptive model. A banner on Home shows while you're away and for a week before. Trip setup recommends how often a plant sitter should come; **Before you leave** opens a week before the trip and, on your last day at home, lists the plants to water (and those worth watering so they last the whole trip) in the same Home-style sections and rows as the rest of the app — before then it shows a read-only **Hold for your last day** list of plants that can wait until the last day; **Plan a sitter visit** suggests the plants to water (and those resting) in Plants-style cards you can tick or untick per room, then shares only the ticked plants as a branded offline photo PDF (with a short box of watering tips) or text; a planned visit from today on can be reopened to edit its list or deleted; afterwards, Home asks you to confirm which planned visits happened so the sitter's waterings are logged on the visit day
- **Backup & restore** — Export and import a `.yapt` ZIP file via the system file picker, with optional photo inclusion and an optional "Optimize photos" export checkbox (off by default) that compresses the backup's photo copies without touching the originals. Android's phone-to-phone device transfer also carries everything over, photos included; Google cloud backup is deliberately off on Android 12+. **Automatic backups** (Settings → Backup & Restore) write a `.yapt` file daily or weekly to a folder you pick, skip runs when nothing changed, keep the last 3, 7 or 14, and notify you if backups keep failing or the folder is no longer available
- **Developer mode** — Tap the Settings → About version row five times to unlock a hidden Developer section: build info, a feature-flag registry for opt-in experimental features (currently empty), and debug actions (reset the What's New sheet, run the reminder check now, seed/remove demo plants). Off by default and excluded from backup
- **Offline-first** — No account, no cloud, no network calls. All data stays on device

## Screenshots

> _Coming soon_

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM + Repository |
| Database | Room (SQLite) |
| DI | Manual (Application-level singletons) |
| Navigation | Compose Navigation |
| Images | Android PhotoPicker API |
| Home-screen widget | Jetpack Glance |
| Reminders | WorkManager + NotificationManager |
| Preferences | DataStore |

## Getting Started

### Prerequisites

- Android Studio Ladybug (2024.2) or newer
- Android SDK 35
- JDK 17

### Build

```bash
git clone https://github.com/LocNgu/YAPT-Yet-Another-Plant-Tracker.git
cd YAPT-Yet-Another-Plant-Tracker
./gradlew assembleDebug
```

The debug APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Install

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

Or open the project in Android Studio and run it directly on a device or emulator (API 26+).

### Debug keystore

The debug keystore is not committed to the repo. Without it, Android Studio falls back to its own default keystore at `~/.android/debug.keystore`, which works fine for local development.

If you need to install CI-built APKs over locally-built ones (or vice versa) without uninstalling first, you need the exact same keystore that CI uses. Decode it from the `DEBUG_KEYSTORE_BASE64` secret:

```bash
echo "$DEBUG_KEYSTORE_BASE64" | base64 --decode > app/debug.keystore
```

Alternatively, generate a local-only debug keystore (different identity from CI — in-place upgrades between local and CI builds will require an uninstall):

```bash
keytool -genkey -v \
  -keystore app/debug.keystore \
  -alias androiddebugkey \
  -keyalg RSA -keysize 2048 \
  -validity 10000 \
  -storepass android -keypass android \
  -dname "CN=Android Debug, O=Android, C=US"
```

## CI/CD

GitHub Actions builds a debug APK on every push to `main`, `develop`, and `claude/**` branches. A release APK is built automatically when code lands on `main` and published to the [Releases page](https://github.com/LocNgu/YAPT-Yet-Another-Plant-Tracker/releases). Debug build artifacts are also available on the Actions tab.

[![Android CI/CD](https://github.com/LocNgu/YAPT-Yet-Another-Plant-Tracker/actions/workflows/android.yml/badge.svg)](https://github.com/LocNgu/YAPT-Yet-Another-Plant-Tracker/actions/workflows/android.yml)

## Project Structure

```
app/src/main/kotlin/com/yapt/planttracker/
├── data/
│   ├── db/          # Room DAOs and Database
│   ├── entity/      # Room entities (PlantEntity, CareLogEntity)
│   └── repository/  # PlantRepository, CareLogRepository
├── domain/
│   ├── model/       # Plant, CareLog, CareType, WateringFeedback
│   └── schedule/    # CareSchedule (status + adaptive interval logic)
├── notification/    # NotificationHelper
├── ui/
│   ├── components/  # PlantCard, CareLogItem, PhotoGallery, …
│   ├── navigation/  # NavGraph, Screen
│   ├── screens/     # PlantList, AddEditPlant, PlantDetail, AddCareLog, Settings
│   └── theme/       # Color, Theme, Type
├── util/            # DateUtils, ImageUtils
└── worker/          # ReminderWorker, ReminderScheduler, BootReceiver
```

## License

Copyright © 2026 LocNgu. All rights reserved.

The source code is publicly available for viewing and reference only.
Redistribution, modification, and commercial use are prohibited without
explicit written permission from the author.
