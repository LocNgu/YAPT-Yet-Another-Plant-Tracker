package com.yapt.planttracker.data.backup

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import com.yapt.planttracker.data.db.PlantDatabase
import com.yapt.planttracker.data.entity.CareLogEntity
import com.yapt.planttracker.data.entity.CustomReminderEntity
import com.yapt.planttracker.data.entity.PlantEntity
import com.yapt.planttracker.data.entity.PlantIssueEntity
import com.yapt.planttracker.data.entity.PlantPhotoEntity
import com.yapt.planttracker.data.entity.WateringAdjustmentEntity
import com.yapt.planttracker.data.preferences.SettingsDefaults
import com.yapt.planttracker.data.preferences.SettingsKeys
import com.yapt.planttracker.domain.model.FertilizerType
import com.yapt.planttracker.domain.model.LightLevel
import com.yapt.planttracker.domain.model.PotDiameter
import com.yapt.planttracker.domain.model.PotMaterial
import com.yapt.planttracker.domain.schedule.SeasonalFertilizing
import com.yapt.planttracker.notification.PostWateringReminderPresentation
import com.yapt.planttracker.util.ImageUtils
import com.yapt.planttracker.worker.PostWateringReminderScheduler
import com.yapt.planttracker.worker.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Schema 28 (#1003): lightLevel, potMaterial (enum names) and potDiameterCm added to BackupPlant — growing
// conditions. Old backups deserialize them to null (unset); restore also drops unknown enum names and an
// out-of-range diameter to null.
// Schema 27 (#1079, product ADR-0091): wateredBy added to BackupAwayPeriod — a sitter or nobody waters during
// the trip. Old backups deserialize it to SITTER, which is how every earlier trip behaved.
// Schema 26 (#700, product ADR-0084): wateringAmplitudeOverride added to BackupPlant — the per-plant
// seasonal strength (SeasonalAmplitude name). Null (every older backup) means follow the global setting.
// Schema 25 (#1019, product ADR-0083): wateringDueDateOverrideMadeAt added to BackupPlant — when the active
// reschedule was made, for Before you leave. Old backups restore it as null ("made on an earlier day").
// Schema 24 (#960, product ADR-0073): propagatedFromId added to BackupPlant — the plant-family parent link.
// Restore inserts plants unlinked and applies the links in a second pass, dropping dangling and cyclic
// ones. Old backups deserialize it to null: no recorded parent.
// Schema 23 (#915, product ADR-0066): hiddenAt added to BackupPlant — when the owner hid a living plant
// from operational surfaces. Old backups deserialize it to null: every plant visible.
// Schema 22 (#896, product ADR-0065): awayPeriods added to BackupRoot — each trip carries its sitter
// visits and their plants, dates as ISO-8601 strings. Old backups deserialize to emptyList(): no trips.
// Schema 21 (#809, product ADR-0057): repotPlanSeasonStartAt, repotPlanMadeAt, and repottingSeasons added
// to BackupPlant — the one-off planned-repot target (season first day + when it was made) and the
// recurring repotting interval's preferred seasons (same comma-separated FertilizingSeason encoding
// as fertilizingSeasons; null = every season). Old backups deserialize all three to null: no plan,
// every season — exactly a plant that never used the feature.
// Schema 20 (#743): archivedAt added to BackupPlant, and export now sources plants from
// PlantDao.getAllPlantsIncludingArchived() instead of the active-only getAllPlants() — every
// derived collection (careLogs, photos, reminders, issues, watering adjustments) is keyed off the
// full plant list, so archiving a plant no longer silently drops its history from future backups.
// Old backups deserialize archivedAt to null (unarchived), the correct reading of a backup written
// before archiving round-tripped. Also (#743, folded into a single write-then-map pass by #817 —
// see the Mechanics section in .claude/rules/backup.md): the photoMapping entries populated during
// export are gated on a successful open+write of the source URI, so an unreadable photo is omitted
// from the manifest rather than left as a dangling reference after restore; BackupResult.ExportSuccess
// gained skippedPhotoCount to surface that instead of reporting unqualified success.
// Schema 19 (#785, product ADR-0046): dormantWateringIntervalDays added to BackupPlant — null keeps
// the full watering pause established by product ADR-0044.
// Schema 18 (#795, product ADR-0049, redefined in place — never released, superseding #286's
// original four-column shape from product ADR-0045): a single nullable BackupPlant.fertilizingSeasons
// comma-separated FertilizingSeason-name string. Null means every season is active.
// Schema 17 (#759, product ADR-0044): dormancyStartMonth and dormancyEndMonth added to BackupPlant —
// round-trip the per-plant dormancy window unconditionally (same posture as wateringResetAt/
// wateringFreezeUntil below).
// Schema 16 (#519): postWateringReminderEnabled added to BackupSettings.
// Schema 15 (#656 review): seasonalAmplitude added to BackupSettings — round-trips the user's
// Off/Mild/Standard/Strong choice for the (now-unconditional, graduated #656) seasonal watering
// curve. Old backups deserialize to "STANDARD", matching seasonalAmplitudeFlow()'s own default for
// an unset preference, so a restore never silently un-defaults a plant that was actually adjusting
// seasonally pre-backup.
// Schema 14 (#571): wateringResetAt and wateringFreezeUntil added to BackupPlant — round-trip the
// REPOT/room-change lifecycle-reset anchor and the REPOT-only freeze-window marker unconditionally
// (same posture as wateringConfidence).
// Schema 13 (#572): wateringAdjustments: List<BackupWateringAdjustment> round-trips the
// watering_adjustments table (the "Recent adjustments" source for the "Why this date?" sheet), and
// askBeforeChangingIntervals added to BackupSettings.
// Schema 12 (#569): wateringBaseIntervalDays and pinIntervalToBase added to BackupPlant — round-trips
// the computed-seasonal-watering reference interval and per-plant opt-out unconditionally (the
// seasonal watering curve itself ships unconditionally too, graduated #656).
// Schema 11 (#568): wateringConfidence added to BackupPlant — round-trips the adaptive-watering
// confidence counter unconditionally.
// Schema 10 (#564): plantIssues: List<BackupPlantIssue> round-trips the plant_issues table (ongoing
// pest/disease/health status, distinct from the recurring custom_reminders table).
// Schema 9 (#232): customReminders: List<BackupCustomReminder> round-trips the custom_reminders
// table, and customReminderId added to BackupCareLog to trace a CUSTOM log back to its reminder.
// Schema 8 (#232): repottingIntervalDays added to BackupPlant.
// Schema 7 (#223): fertilizingNotificationsEnabled added to BackupSettings.
// Schema 6 (#139): themeMode added to BackupSettings.
// Schema 5 (#480): photoReminderEnabled added to BackupSettings.
// Schema 4 (#474): combineNotifications added to BackupSettings.
// Schema 3 (PR #290): plant_photos table added — bump signals this backup may contain per-plant photo gallery data.
// Schema 2 (PR #209): useLiquidFertilizer added.
// wateringDueDateOverride (PR #176) was nullable with a default — backward-compatible, no bump was needed then.
const val CURRENT_SCHEMA_VERSION = 28
private const val BACKUP_JSON_ENTRY = "backup.json"
private const val PHOTOS_DIR = "photos/"

sealed class BackupResult {
    data class ExportSuccess(
        val plantCount: Int,
        val logCount: Int,
        val skippedPhotoCount: Int = 0
    ) : BackupResult()
    data class ImportSuccess(val plantCount: Int, val logCount: Int) : BackupResult()
    data class FutureSchemaWarning(
        val schemaVersion: Int,
        val onProceed: suspend () -> BackupResult,
        val onDismiss: suspend () -> Unit,
    ) : BackupResult()
    data class Error(val message: String) : BackupResult()
}

interface BackupManagerInterface {
    suspend fun exportBackup(
        destinationUri: Uri,
        includePhotos: Boolean,
        optimizePhotos: Boolean = false
    ): BackupResult
    suspend fun importBackup(sourceUri: Uri): BackupResult
}

/**
 * [onImportCompleted] fires once per successful [importBackup] (after the DB transaction commits) —
 * a second restore's leftover first-restore `restored_photos` files, and any `images`-directory files
 * a restore's overwritten plant/care-log rows no longer reference, are only reclaimed once the sweep
 * runs (#736). Defaulted to a no-op so the instrumented `BackupManagerTest` construction is unaffected.
 */
class BackupManager(
    private val context: Context,
    private val database: PlantDatabase,
    private val dataStore: DataStore<Preferences>,
    private val onImportCompleted: () -> Unit = {}
) : BackupManagerInterface {

    // Pre-existing export orchestration debt; photo URI opening/optimization/ZIP streaming is extracted below.
    @Suppress("LongMethod", "CyclomaticComplexMethod")
    override suspend fun exportBackup(
        destinationUri: Uri,
        includePhotos: Boolean,
        optimizePhotos: Boolean
    ): BackupResult = withContext(Dispatchers.IO) {
        runCatching {
            val plantDao = database.plantDao()
            val careLogDao = database.careLogDao()
            val plantPhotoDao = database.plantPhotoDao()
            val customReminderDao = database.customReminderDao()
            val plantIssueDao = database.plantIssueDao()
            val wateringAdjustmentDao = database.wateringAdjustmentDao()

            val plants = plantDao.getAllPlantsIncludingArchived().first()
            val allLogs = careLogDao.getAllLogs().first().groupBy { it.plantId }
            val careLogs = plants.flatMap { allLogs[it.id].orEmpty() }
            val plantIds = plants.map { it.id }.toSet()
            val allPlantPhotos = plantPhotoDao.getAllPhotos().first().filter { it.plantId in plantIds }
            val allReminders = customReminderDao.getAllReminders().first().groupBy { it.plantId }
            val customReminders = plants.flatMap { allReminders[it.id].orEmpty() }
            val allIssues = plantIssueDao.getAllIssues().first().groupBy { it.plantId }
            val plantIssues = plants.flatMap { allIssues[it.id].orEmpty() }
            val allAdjustments = wateringAdjustmentDao.getAllAdjustments().first().groupBy { it.plantId }
            val wateringAdjustments = plants.flatMap { allAdjustments[it.id].orEmpty() }
            val awayPeriodDao = database.awayPeriodDao()
            val awayPeriods = buildBackupAwayPeriods(
                awayPeriodDao.getAllPeriods(),
                awayPeriodDao.getAllVisits(),
                awayPeriodDao.getAllVisitPlants().filter { it.plantId in plantIds }
            )

            val prefs = dataStore.data.first()
            val notificationsEnabled = prefs[SettingsKeys.NOTIFICATIONS_ENABLED] ?: true
            val reminderHour = prefs[SettingsKeys.REMINDER_HOUR] ?: SettingsDefaults.REMINDER_HOUR
            val reminderMinute = prefs[SettingsKeys.REMINDER_MINUTE] ?: SettingsDefaults.REMINDER_MINUTE
            val keepScreenOn = prefs[SettingsKeys.KEEP_SCREEN_ON] ?: false
            val combineNotifications = prefs[SettingsKeys.COMBINE_NOTIFICATIONS] ?: false
            val photoReminderEnabled = prefs[SettingsKeys.PHOTO_REMINDER_ENABLED] ?: false
            val themeMode = prefs[SettingsKeys.THEME_MODE] ?: "SYSTEM"
            val fertilizingNotificationsEnabled = prefs[SettingsKeys.FERTILIZING_NOTIFICATIONS_ENABLED] ?: true
            val askBeforeChangingIntervals = prefs[SettingsKeys.ASK_BEFORE_CHANGING_INTERVALS] ?: true
            val seasonalAmplitude = prefs[SettingsKeys.SEASONAL_AMPLITUDE] ?: "STANDARD"
            val postWateringReminderEnabled = prefs[SettingsKeys.POST_WATERING_REMINDER_ENABLED] ?: true

            val photoMapping = mutableMapOf<String, String>()
            var skippedPhotoCount = 0

            val tempFile = File(context.cacheDir, UUID.randomUUID().toString())
            try {
                tempFile.outputStream().buffered().use { tempOut ->
                    ZipOutputStream(tempOut).use { zip ->
                        // Write-then-map (#817, folding the #743 probe into the real write): each
                        // candidate photo is opened exactly once, right where it's actually copied into
                        // the zip, so photoMapping can never claim a photo exists that wasn't written —
                        // there's no longer a window between "probed OK" and "written" for a photo to
                        // become unreadable in. skippedPhotoCount counts every openPhoto() failure at this
                        // single point, subsuming what used to be separate probe-stage and write-stage
                        // counts (an exception thrown during the copy itself, rather than openPhoto()
                        // returning null, still aborts the whole export — unchanged from before #817).
                        if (includePhotos) {
                            val candidateUris = linkedSetOf<String>()
                            for (plant in plants) plant.coverPhotoUri?.let { candidateUris.add(it) }
                            for (log in careLogs) log.photoUri?.let { candidateUris.add(it) }
                            for (photo in allPlantPhotos) candidateUris.add(photo.uri)

                            for (uri in candidateUris) {
                                val input = openPhoto(uri)
                                if (input == null) {
                                    skippedPhotoCount++
                                    continue
                                }
                                val zipPath = buildZipPhotoName(uri)
                                input.use {
                                    zip.putNextEntry(ZipEntry(zipPath))
                                    if (optimizePhotos) copyOptimizedPhotoToZip(it, zip, zipPath) else it.copyTo(zip)
                                    zip.closeEntry()
                                }
                                photoMapping[uri] = zipPath
                            }
                        }

                        val backupPlants = plants.map { entity ->
                            BackupPlant(
                                id = entity.id,
                                name = entity.name,
                                species = entity.species,
                                room = entity.room,
                                coverPhotoUri = if (includePhotos) {
                                    entity.coverPhotoUri?.let { photoMapping[it] }
                                } else {
                                    null
                                },
                                notes = entity.notes,
                                wateringIntervalDays = entity.wateringIntervalDays,
                                fertilizingIntervalDays = entity.fertilizingIntervalDays,
                                repottingIntervalDays = entity.repottingIntervalDays,
                                createdAt = entity.createdAt,
                                updatedAt = entity.updatedAt,
                                wateringDueDateOverride = entity.wateringDueDateOverride,
                                wateringDueDateOverrideMadeAt = entity.wateringDueDateOverrideMadeAt,
                                useLiquidFertilizer = entity.useLiquidFertilizer,
                                wateringConfidence = entity.wateringConfidence,
                                wateringBaseIntervalDays = entity.wateringBaseIntervalDays,
                                pinIntervalToBase = entity.pinIntervalToBase,
                                wateringAmplitudeOverride = entity.wateringAmplitudeOverride,
                                wateringResetAt = entity.wateringResetAt,
                                wateringFreezeUntil = entity.wateringFreezeUntil,
                                dormancyStartMonth = entity.dormancyStartMonth,
                                dormancyEndMonth = entity.dormancyEndMonth,
                                fertilizingSeasons = SeasonalFertilizing.encode(
                                    SeasonalFertilizing.decode(entity.fertilizingSeasons)
                                ),
                                dormantWateringIntervalDays = entity.dormantWateringIntervalDays,
                                archivedAt = entity.archivedAt,
                                repotPlanSeasonStartAt = entity.repotPlanSeasonStartAt,
                                repotPlanMadeAt = entity.repotPlanMadeAt,
                                repottingSeasons = SeasonalFertilizing.encode(
                                    SeasonalFertilizing.decode(entity.repottingSeasons)
                                ),
                                hiddenAt = entity.hiddenAt,
                                propagatedFromId = entity.propagatedFromId,
                                lightLevel = entity.lightLevel,
                                potMaterial = entity.potMaterial,
                                potDiameterCm = entity.potDiameterCm
                            )
                        }

                        val backupLogs = careLogs.map { entity ->
                            BackupCareLog(
                                id = entity.id,
                                plantId = entity.plantId,
                                careType = entity.careType,
                                loggedAt = entity.loggedAt,
                                notes = entity.notes,
                                photoUri = if (includePhotos) entity.photoUri?.let { photoMapping[it] } else null,
                                wateringFeedback = entity.wateringFeedback,
                                fertilizerType = entity.fertilizerType,
                                customReminderId = entity.customReminderId
                            )
                        }

                        val backupCustomReminders = customReminders.map { entity ->
                            BackupCustomReminder(
                                id = entity.id,
                                plantId = entity.plantId,
                                name = entity.name,
                                intervalDays = entity.intervalDays,
                                lastDoneAt = entity.lastDoneAt,
                                createdAt = entity.createdAt
                            )
                        }

                        val backupPlantIssues = plantIssues.map { entity ->
                            BackupPlantIssue(
                                id = entity.id,
                                plantId = entity.plantId,
                                name = entity.name,
                                startedAt = entity.startedAt,
                                resolvedAt = entity.resolvedAt,
                                resolutionNote = entity.resolutionNote,
                                linkedReminderId = entity.linkedReminderId
                            )
                        }

                        val backupPlantPhotos = allPlantPhotos.map { entity ->
                            BackupPlantPhoto(
                                id = entity.id,
                                plantId = entity.plantId,
                                uri = if (includePhotos) photoMapping[entity.uri] else entity.uri,
                                capturedAt = entity.capturedAt
                            )
                        }

                        val backupWateringAdjustments = wateringAdjustments.map { entity ->
                            BackupWateringAdjustment(
                                id = entity.id,
                                plantId = entity.plantId,
                                triggeredAt = entity.triggeredAt,
                                trigger = entity.trigger,
                                beforeIntervalDays = entity.beforeIntervalDays,
                                afterIntervalDays = entity.afterIntervalDays
                            )
                        }

                        val backupRoot = BackupRoot(
                            schemaVersion = CURRENT_SCHEMA_VERSION,
                            exportedAt = System.currentTimeMillis(),
                            appVersion = runCatching {
                                context.packageManager.getPackageInfo(context.packageName, 0).versionName
                            }.getOrNull() ?: "1.0",
                            plants = backupPlants,
                            careLogs = backupLogs,
                            plantPhotos = backupPlantPhotos,
                            customReminders = backupCustomReminders,
                            plantIssues = backupPlantIssues,
                            wateringAdjustments = backupWateringAdjustments,
                            awayPeriods = awayPeriods,
                            settings = BackupSettings(
                                notificationsEnabled = notificationsEnabled,
                                reminderHour = reminderHour,
                                reminderMinute = reminderMinute,
                                keepScreenOn = keepScreenOn,
                                combineNotifications = combineNotifications,
                                photoReminderEnabled = photoReminderEnabled,
                                themeMode = themeMode,
                                fertilizingNotificationsEnabled = fertilizingNotificationsEnabled,
                                askBeforeChangingIntervals = askBeforeChangingIntervals,
                                seasonalAmplitude = seasonalAmplitude,
                                postWateringReminderEnabled = postWateringReminderEnabled
                            )
                        )

                        val jsonString = backupJson.encodeToString(BackupRoot.serializer(), backupRoot)

                        // JSON manifest is written last, after every photo has been attempted — nothing
                        // in this codebase depends on zip entry order; import scans all entries by name
                        // regardless of position (see the ZipInputStream loop in importBackup below).
                        zip.putNextEntry(ZipEntry(BACKUP_JSON_ENTRY))
                        zip.write(jsonString.toByteArray(Charsets.UTF_8))
                        zip.closeEntry()
                    }
                }
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    tempFile.inputStream().copyTo(out)
                } ?: error("Could not open output stream for URI: $destinationUri")
            } finally {
                tempFile.delete()
            }

            BackupResult.ExportSuccess(plants.size, careLogs.size, skippedPhotoCount)
        }.getOrElse { e ->
            BackupResult.Error(e.message ?: "Export failed")
        }
    }

    override suspend fun importBackup(sourceUri: Uri): BackupResult = withContext(Dispatchers.IO) {
        val photoTempFiles = mutableMapOf<String, File>()
        // When FutureSchemaWarning is returned, onProceed owns cleanup; skip the finally block.
        var deferCleanup = false
        try {
            runCatching {
                val jsonBytes: ByteArray

                context.contentResolver.openInputStream(sourceUri)?.use { inputStream ->
                    ZipInputStream(inputStream.buffered()).use { zip ->
                        var entry = zip.nextEntry
                        var foundJson = false
                        val jsonHolder = mutableListOf<ByteArray>()
                        while (entry != null) {
                            when {
                                entry.name == BACKUP_JSON_ENTRY -> {
                                    jsonHolder.add(zip.readBytes())
                                    foundJson = true
                                }
                                entry.name.startsWith(PHOTOS_DIR) && !entry.isDirectory -> {
                                    val tmp = File(context.cacheDir, UUID.randomUUID().toString())
                                    photoTempFiles[entry.name] = tmp
                                    tmp.outputStream().use { out -> zip.copyTo(out) }
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                        if (!foundJson) error("Backup file is not compatible: backup.json not found")
                        jsonBytes = jsonHolder[0]
                    }
                } ?: error("Could not open input stream for URI: $sourceUri")

                val backup = backupJson.decodeFromString(BackupRoot.serializer(), jsonBytes.toString(Charsets.UTF_8))

                if (backup.schemaVersion > CURRENT_SCHEMA_VERSION) {
                    deferCleanup = true
                    return@runCatching BackupResult.FutureSchemaWarning(
                        schemaVersion = backup.schemaVersion,
                        onProceed = {
                            try {
                                performImport(backup, photoTempFiles)
                            } finally {
                                photoTempFiles.values.forEach { it.delete() }
                            }
                        },
                        onDismiss = {
                            withContext(Dispatchers.IO) {
                                photoTempFiles.values.forEach { it.delete() }
                            }
                        },
                    )
                }

                performImport(backup, photoTempFiles)
            }.getOrElse { e ->
                BackupResult.Error(e.message ?: "Import failed")
            }
        } finally {
            if (!deferCleanup) photoTempFiles.values.forEach { it.delete() }
        }
    }

    private suspend fun performImport(
        backup: BackupRoot,
        photoTempFiles: Map<String, File>
    ): BackupResult = withContext(Dispatchers.IO) {
        val restoredPhotosDir = context.filesDir.resolve("restored_photos").also { it.mkdirs() }
        val writtenFiles = mutableListOf<File>()
        var dbCommitted = false
        try {
            val zipPathToLocalPath = mutableMapOf<String, String>()
            for ((zipPath, tmpFile) in photoTempFiles) {
                val filename = File(zipPath.removePrefix(PHOTOS_DIR)).name
                val destFile = File(restoredPhotosDir, filename)
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
                writtenFiles.add(destFile)
                zipPathToLocalPath[zipPath] = destFile.absolutePath
            }

            val plantEntities = backup.plants.map { bp ->
                PlantEntity(
                    id = bp.id,
                    name = bp.name,
                    species = bp.species,
                    room = bp.room,
                    coverPhotoUri = bp.coverPhotoUri?.let { zipPathToLocalPath[it] },
                    notes = bp.notes,
                    wateringIntervalDays = bp.wateringIntervalDays,
                    fertilizingIntervalDays = bp.fertilizingIntervalDays,
                    repottingIntervalDays = bp.repottingIntervalDays,
                    createdAt = bp.createdAt,
                    updatedAt = bp.updatedAt,
                    wateringDueDateOverride = bp.wateringDueDateOverride,
                    wateringDueDateOverrideMadeAt = bp.wateringDueDateOverrideMadeAt,
                    useLiquidFertilizer = bp.useLiquidFertilizer,
                    wateringConfidence = bp.wateringConfidence,
                    wateringBaseIntervalDays = bp.wateringBaseIntervalDays,
                    pinIntervalToBase = bp.pinIntervalToBase,
                    wateringAmplitudeOverride = bp.wateringAmplitudeOverride,
                    wateringResetAt = bp.wateringResetAt,
                    wateringFreezeUntil = bp.wateringFreezeUntil,
                    dormancyStartMonth = bp.dormancyStartMonth,
                    dormancyEndMonth = bp.dormancyEndMonth,
                    fertilizingSeasons = SeasonalFertilizing.encode(
                        SeasonalFertilizing.decode(bp.fertilizingSeasons)
                    ),
                    dormantWateringIntervalDays = bp.dormantWateringIntervalDays,
                    archivedAt = bp.archivedAt,
                    repotPlanSeasonStartAt = bp.repotPlanSeasonStartAt,
                    repotPlanMadeAt = bp.repotPlanMadeAt,
                    repottingSeasons = SeasonalFertilizing.encode(
                        SeasonalFertilizing.decode(bp.repottingSeasons)
                    ),
                    hiddenAt = bp.hiddenAt,
                    lightLevel = LightLevel.fromStorage(bp.lightLevel)?.name,
                    potMaterial = PotMaterial.fromStorage(bp.potMaterial)?.name,
                    potDiameterCm = bp.potDiameterCm?.takeIf { it in PotDiameter.MIN_CM..PotDiameter.MAX_CM }
                )
            }

            val careLogEntities = backup.careLogs.map { bl ->
                CareLogEntity(
                    id = bl.id,
                    plantId = bl.plantId,
                    careType = bl.careType,
                    loggedAt = bl.loggedAt,
                    notes = bl.notes,
                    photoUri = bl.photoUri?.let { zipPathToLocalPath[it] },
                    wateringFeedback = bl.wateringFeedback,
                    fertilizerType = runCatching {
                        FertilizerType.valueOf(
                            bl.fertilizerType
                        )
                    }.getOrDefault(FertilizerType.UNSPECIFIED).name,
                    customReminderId = bl.customReminderId
                )
            }

            val customReminderEntities = backup.customReminders.map { br ->
                CustomReminderEntity(
                    id = br.id,
                    plantId = br.plantId,
                    name = br.name,
                    intervalDays = br.intervalDays,
                    lastDoneAt = br.lastDoneAt,
                    createdAt = br.createdAt
                )
            }

            val plantIssueEntities = backup.plantIssues.map { bi ->
                PlantIssueEntity(
                    id = bi.id,
                    plantId = bi.plantId,
                    name = bi.name,
                    startedAt = bi.startedAt,
                    resolvedAt = bi.resolvedAt,
                    resolutionNote = bi.resolutionNote,
                    linkedReminderId = bi.linkedReminderId
                )
            }

            val plantPhotoEntities = backup.plantPhotos.mapNotNull { bp ->
                val resolvedUri = bp.uri?.let { zipPathToLocalPath[it] ?: it } ?: return@mapNotNull null
                PlantPhotoEntity(
                    id = bp.id,
                    plantId = bp.plantId,
                    uri = resolvedUri,
                    capturedAt = bp.capturedAt
                )
            }

            val wateringAdjustmentEntities = backup.wateringAdjustments.map { ba ->
                WateringAdjustmentEntity(
                    id = ba.id,
                    plantId = ba.plantId,
                    triggeredAt = ba.triggeredAt,
                    trigger = ba.trigger,
                    beforeIntervalDays = ba.beforeIntervalDays,
                    afterIntervalDays = ba.afterIntervalDays
                )
            }

            val propagatedLinks = sanitizePropagatedLinks(
                plantIds = backup.plants.mapTo(mutableSetOf()) { it.id },
                rawLinks = backup.plants.associate { it.id to it.propagatedFromId }
            )

            val awayData = backup.awayPeriods.toRestoredAwayData(plantEntities.mapTo(mutableSetOf()) { it.id })

            database.withTransaction {
                database.awayPeriodDao().deleteAll()
                database.plantPhotoDao().deleteAll()
                database.customReminderDao().deleteAll()
                database.plantIssueDao().deleteAll()
                database.wateringAdjustmentDao().deleteAll()
                database.careLogDao().deleteAll()
                database.plantDao().deleteAll()
                database.plantDao().insertAll(plantEntities)
                for ((childId, parentId) in propagatedLinks) {
                    database.plantDao().setPropagatedFrom(childId, parentId)
                }
                database.customReminderDao().insertAll(customReminderEntities)
                database.plantIssueDao().insertAll(plantIssueEntities)
                database.careLogDao().insertAll(careLogEntities)
                database.plantPhotoDao().insertAll(plantPhotoEntities)
                database.wateringAdjustmentDao().insertAll(wateringAdjustmentEntities)
                database.awayPeriodDao().insertPeriods(awayData.periods)
                database.awayPeriodDao().insertVisits(awayData.visits)
                database.awayPeriodDao().insertVisitPlants(awayData.visitPlants)
            }
            dbCommitted = true
            onImportCompleted()

            dataStore.edit { prefs ->
                prefs[SettingsKeys.NOTIFICATIONS_ENABLED] = backup.settings.notificationsEnabled
                prefs[SettingsKeys.REMINDER_HOUR] = backup.settings.reminderHour
                prefs[SettingsKeys.REMINDER_MINUTE] = backup.settings.reminderMinute
                prefs[SettingsKeys.KEEP_SCREEN_ON] = backup.settings.keepScreenOn
                prefs[SettingsKeys.COMBINE_NOTIFICATIONS] = backup.settings.combineNotifications
                prefs[SettingsKeys.PHOTO_REMINDER_ENABLED] = backup.settings.photoReminderEnabled
                prefs[SettingsKeys.THEME_MODE] = backup.settings.themeMode
                prefs[SettingsKeys.FERTILIZING_NOTIFICATIONS_ENABLED] =
                    backup.settings.fertilizingNotificationsEnabled
                prefs[SettingsKeys.ASK_BEFORE_CHANGING_INTERVALS] = backup.settings.askBeforeChangingIntervals
                prefs[SettingsKeys.SEASONAL_AMPLITUDE] = backup.settings.seasonalAmplitude
                prefs[SettingsKeys.POST_WATERING_REMINDER_ENABLED] =
                    backup.settings.postWateringReminderEnabled
            }

            if (backup.settings.notificationsEnabled) {
                ReminderScheduler.schedule(context, backup.settings.reminderHour, backup.settings.reminderMinute)
            } else {
                ReminderScheduler.cancel(context)
            }
            // A pending reminder belongs to the pre-import care history, which was just replaced.
            // Restoring historical WATER rows must never manufacture or retain an event-relative alert.
            PostWateringReminderScheduler.cancel(context)
            PostWateringReminderPresentation.clear(context, dataStore)

            BackupResult.ImportSuccess(backup.plants.size, backup.careLogs.size)
        } catch (e: Exception) {
            if (!dbCommitted) writtenFiles.forEach { it.delete() }
            throw e
        }
    }

    private fun openPhoto(originalUri: String): InputStream? = runCatching {
        val parsedUri = Uri.parse(originalUri)
        when (parsedUri.scheme) {
            null -> File(originalUri).inputStream()
            "file" -> File(parsedUri.path!!).inputStream()
            else -> context.contentResolver.openInputStream(parsedUri)
        }
    }.getOrNull()

    private fun copyOptimizedPhotoToZip(input: InputStream, zip: ZipOutputStream, zipPath: String) {
        val extension = File(zipPath).extension.ifBlank { "jpg" }
        val temporary = File(context.cacheDir, "${UUID.randomUUID()}.$extension")
        try {
            temporary.outputStream().use { output -> input.copyTo(output) }
            ImageUtils.compressCameraImage(temporary)
            temporary.inputStream().use { it.copyTo(zip) }
        } finally {
            temporary.delete()
        }
    }

    private fun buildZipPhotoName(uriString: String): String {
        val uri = Uri.parse(uriString)
        val lastSegment = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast('%')
            ?.let { if (it.contains('.')) it else "$it.jpg" }
            ?: "photo.jpg"
        return "$PHOTOS_DIR${UUID.randomUUID()}_$lastSegment"
    }
}
