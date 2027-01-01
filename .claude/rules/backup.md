---
description: .yapt backup/restore internals and backup schema version history
paths:
  - "app/src/main/kotlin/com/yapt/planttracker/**/backup/**/*"
  - "app/src/main/kotlin/com/yapt/planttracker/**/BackupManager*.kt"
  - "app/src/androidTest/**/backup/**/*"
  - "app/src/test/**/backup/**/*"
  - "app/src/main/res/xml/*rules*.xml"
  - "app/src/main/AndroidManifest.xml"
  - "app/src/test/**/BackupRulesTest*.kt"
---

# Backup / Restore rules

`.yapt` ZIP export/import via SAF; optional photo inclusion and opt-in-at-export lossy photo optimization; settings
round-trip; forward-compat warning dialog. Optimization changes only the copies written into the archive, never a
gallery-owned source image.

## Mechanics (don't regress these)
- **Export builds the ZIP in a `cacheDir` temp file**, then streams it to the SAF destination; this prevents 0 KB exports to cloud providers (technical ADR-0014, #144).
- **Export includes archived plants** (`PlantDao.getAllPlantsIncludingArchived()`, #743) with their full history. `BackupPlant.archivedAt` round-trips verbatim, so archived stays archived.
- **Bulk queries:** fetch logs and reminders once (`getAllLogs()`/`getAllReminders()`) and group by `plantId` in memory; never N+1.
- **Photos are write-then-map in one pass (#817):** each candidate URI gets `openPhoto()` exactly once. Only after a successful zip copy is `photoMapping[uri] = zipPath` added; otherwise `skippedPhotoCount` increments.
  - There is no separate probe step: a gap between probe and write left dangling manifest paths.
  - `backup.json` is built from the final mapping and written **last**; import finds entries by name.
  - An exception during the copy still aborts the export.
  - `ExportSuccess.skippedPhotoCount` (default 0) selects `backup_export_success` or the `backup_export_success_with_skipped_photos` plural.
- **Restore streams photos to `cacheDir` temp files** (never into memory). They are tracked before copying, so `finally` always cleans up (#193/#195/#196).
- **Restore tolerates dangling photo paths** (old or corrupt backups): `coverPhotoUri` and `CareLogEntity.photoUri` use `zipPathToLocalPath[it]` with **no** `?: it`, so a missing entry becomes `null`. `PlantPhotoEntity.uri` keeps `?: it`, because it must preserve a raw device URI from an `includePhotos = false` backup.
- **`performImport` guards cleanup with `dbCommitted`:** written photo files are deleted only if the DB transaction did **not** commit (#175).
- A non-dismissable progress dialog (`SettingsScreen`'s `isBackupInProgress` block, plus a `BackHandler`) blocks navigation during export/import (#365). The Settings tab also disables the bottom bar (`rules/navigation.md`).
- After a successful restore, `BackupManager.onImportCompleted` schedules the orphan photo sweep (`rules/photos.md`).

## Automatic local backups (#1001, product ADR-0081, technical ADR-0043)
- `AutoBackupWorker` (unique periodic `yapt_auto_backup`, 1 or 7 days, re-enqueued with `UPDATE` on a frequency change) drives `AutoBackupRunner`, which calls `BackupManager.exportBackup` **unchanged** (technical ADR-0014) into `yapt-backup-YYYY-MM-DD.yapt` inside the `OpenDocumentTree` folder (persisted read+write grant, `SafBackupFolder`).
- **Skip unchanged:** `AutoBackupFingerprint` (row lists + backed-up settings + photo toggles) is stored on success; an equal value skips the run. Choosing a folder clears it.
- **Retention** (3/7/14, default 7) prunes only after a successful write and only names matching the exact pattern (`AutoBackupFiles.selectPrunable`). The export writes to a unique `<final>.<millis>.partial` temp; only after `ExportSuccess` is the old same-day file deleted and the temp renamed to the exact name (never `(1)`), so a complete archive always exists. A failure after the old file is gone keeps the temp; stale temps are swept only after a successful run.
- **Failure state** (`auto_backup_*` DataStore keys, **excluded from `BackupSettings`**, no schema bump): consecutive-failure counter, last kind, notified flag. Success resets all three. Notification rule: `AutoBackupPolicy.shouldNotify`.
- Constraints: battery-not-low + storage-not-low, no network; waiting is not a failure. A real export calls `setForeground` (dataSync, best effort: failure tolerated, not counted) via the runner's `beforeExport` hook; `AutoBackupSchedulerTest` pins the constraints.
- A photo the sweeper deleted mid-export is the benign `skippedPhotoCount` case; there is no locking.
- UI: `AutoBackupSettingsSection` / `AutoBackupViewModel` in the Backup & Restore block. Tests: `AutoBackupRunnerTest`, `AutoBackupPolicyTest`.

## Schema version history (all new fields carry defaults for forward-compat)
| v | Added | Old backups deserialize to |
|---|---|---|
| v2 | liquid-fertilizer flag round-trip | — |
| v3 | `plantPhotos: List<BackupPlantPhoto>` | `emptyList()` |
| v4 | `BackupSettings.combineNotifications: Boolean` | `false` (#474) |
| v5 | `photoReminderEnabled: Boolean` | `false` (#480) |
| v6 | `themeMode: String` | `"SYSTEM"` (#139) |
| v7 | `fertilizingNotificationsEnabled: Boolean` | `true` (#223) |
| v8 | `BackupPlant.repottingIntervalDays: Int?` | `null` (#232) |
| v9 | `BackupRoot.customReminders: List<BackupCustomReminder>` + `BackupCareLog.customReminderId: Long?` | `emptyList()` / `null` (#232) |
| v10 | `BackupRoot.plantIssues: List<BackupPlantIssue>` | `emptyList()` (#564) |
| v11 | `BackupPlant.wateringConfidence: Int?` | `null` (#568) |
| v12 | `BackupPlant.wateringBaseIntervalDays: Double?` + `BackupPlant.pinIntervalToBase: Boolean` | `null` / `false` (#569) |
| v13 | `BackupRoot.wateringAdjustments: List<BackupWateringAdjustment>` + `BackupSettings.askBeforeChangingIntervals: Boolean` | `emptyList()` / `true` (#572) |
| v14 | `BackupPlant.wateringResetAt: Long?` + `BackupPlant.wateringFreezeUntil: Long?` | `null` / `null` (#571) |
| v15 | `BackupSettings.seasonalAmplitude: String` | `"STANDARD"` (#656) |
| v16 | `BackupSettings.postWateringReminderEnabled: Boolean` | `true` (#519) |
| v17 | `BackupPlant.dormancyStartMonth: Int?` + `BackupPlant.dormancyEndMonth: Int?` | `null` / `null` (#759, product ADR-0044) |
| v18 | `BackupPlant.fertilizingSeasons: String?` (comma-separated `FertilizingSeason` names; redefined in place from #286's original four nullable interval fields — never released) | `null` = every season (#795, product ADR-0049) |
| v19 | `BackupPlant.dormantWateringIntervalDays` | `null` (#785, product ADR-0046) |
| v20 | `BackupPlant.archivedAt: Long? = null` | `null` (unarchived) (#743) |
| v21 | `BackupPlant.repotPlanSeasonStartAt: Long?` + `BackupPlant.repotPlanMadeAt: Long?` + `BackupPlant.repottingSeasons: String?` (comma-separated `FertilizingSeason` names via `SeasonalFertilizing.encode`/`decode`) | `null` / `null` / `null` = no plan, every season (#809, product ADR-0057) |
| v22 | `BackupRoot.awayPeriods: List<BackupAwayPeriod>`; each trip carries its `visits` and their `plants`, dates as ISO-8601 strings | `emptyList()` = no trips (#896, product ADR-0065) |
| v23 | `BackupPlant.hiddenAt: Long?` (hidden from operational surfaces; export already includes every plant) | `null` = visible (#915, product ADR-0066) |
| v24 | `BackupPlant.propagatedFromId: Long?` (plant-family parent link); PROPAGATE logs round-trip as plain `careType` strings | `null` = no recorded parent (#960, product ADR-0073) |
| v25 | `BackupPlant.wateringDueDateOverrideMadeAt: Long?` (when the active reschedule was made) | `null` = made on an earlier day (#1019, product ADR-0083) |
| v26 | `BackupPlant.wateringAmplitudeOverride: String?` (per-plant seasonal strength, a `SeasonalAmplitude` name) | `null` = follow the global setting (#700, product ADR-0084) |
| v27 | `BackupAwayPeriod.wateredBy: String` (#1079, product ADR-0091) | `"SITTER"` |
| v28 | `BackupPlant.lightLevel: String?` + `potMaterial: String?` (enum names) + `potDiameterCm: Int?` (growing conditions) | `null` = unset (#1003); restore also drops unknown enum names and a diameter outside 1-200 to `null` |

**Removing a field needs no version bump** (#442): `BackupCareLog.amount` was dropped, the version stays at v24, and `BackupCareLogAmountRemovalTest` pins that an older backup carrying `amount` still deserializes (`ignoreUnknownKeys = true`). Older apps reading a newer backup see the field default to `null`. Only additions get a row above.

The device-local `post_watering_reminder_pending_at` modal token is transient operational state and is intentionally
excluded from `BackupSettings`; import clears it together with pending post-watering work and notification state.

- **Restore applies parent links in a second pass (#960):** plants are inserted with `propagatedFromId = null`, then `sanitizePropagatedLinks()` (`PlantFamilyRestore.kt`) keeps only links whose parent is in the backup, isn't the plant itself and isn't on a cycle, and `PlantDao.setPropagatedFrom` applies them inside the same transaction. Dangling, self and cyclic links become `null`; a tail leading into a cycle keeps its link.

## Tests
- `BackupSerializerTest` asserts that `encodeDefaults = true` emits explicit null keys. `fullRoot()` sets every non-null field, so a new nullable field is caught by the round-trip test (#288).
- `PlantFamilyBackupTest` (plain JVM) pins `CURRENT_SCHEMA_VERSION == 28` and covers v28 (growing conditions round trip, a v27 backup -> `null`), v26 (the strength override round trip, a v25 backup -> `null`), v25 (`wateringDueDateOverrideMadeAt` round trip, a v24 backup -> `null`), v24 (link and PROPAGATE round trip, old backup -> `null`) and `sanitizePropagatedLinks()`; the instrumented `plantFamily_roundTrip_*` test covers the real restore.
- `AwayPeriodBackupTest` (plain JVM) covers the away-trip restore rules: bad dates skipped, visits re-filtered into their trip, visit plants of missing plants dropped.
- Instrumented `BackupManager` tests cover:
  - round-trips with and without photos, an empty DB, and settings
  - a future-schema warning, a corrupt ZIP, a missing `backup.json`, and zip-slip
  - photo SHA-256 checks
  - an archived plant's history (#743)
  - unreadable photos → `null` + `skippedPhotoCount`
  - a manifest path with no zip entry → `null` (#817)
  - trips, visits and visit plants: round trip, replace-on-import, a backup without the field, and bad dates (#896)

## Backup-rule XML files (#824, product ADR-0053)
- **Two files:**
  - `data_extraction_rules.xml` (root `<data-extraction-rules>`, `android:dataExtractionRules`) governs API 31+. Cloud backup is off (nine-domain exclude-all, no `<include>`); device-transfer is left empty, so it carries everything, photos included.
  - `backup_rules.xml` (root `<full-backup-content>`, `android:fullBackupContent`) governs API 26–30 and stays unchanged.
- **The root tag must match the manifest attribute.** A mismatch makes `verifyTopLevelTag()` throw, which silently disables both cloud backup and device-transfer on API 31+ (the pre-#824 bug).
- `BackupRulesTest` (plain JVM) parses the manifest and both files.
