package com.yapt.planttracker.data.backup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yapt.planttracker.data.db.PlantDatabase
import com.yapt.planttracker.data.entity.AwayPeriodEntity
import com.yapt.planttracker.data.entity.CareLogEntity
import com.yapt.planttracker.data.entity.CustomReminderEntity
import com.yapt.planttracker.data.entity.PlantEntity
import com.yapt.planttracker.data.entity.PlantIssueEntity
import com.yapt.planttracker.data.entity.PlantPhotoEntity
import com.yapt.planttracker.data.entity.SitterVisitEntity
import com.yapt.planttracker.data.entity.SitterVisitPlantEntity
import com.yapt.planttracker.data.preferences.SettingsKeys
import com.yapt.planttracker.util.ExistingCameraPhotoCompression
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupManagerTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: PlantDatabase
    private lateinit var dataStore: DataStore<Preferences>
    private val testScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, PlantDatabase::class.java)
            .allowMainThreadQueries().build()
        dataStore = PreferenceDataStoreFactory.create(
            scope = testScope,
            produceFile = { tmpFolder.newFile("test_settings.preferences_pb") }
        )
        backupManager = BackupManager(context, db, dataStore)
    }

    @After
    fun tearDown() {
        db.close()
        testScope.cancel()
        context.filesDir.resolve("restored_photos").deleteRecursively()
    }

    @Test
    fun roundTrip_withoutPhotos() = runBlocking {
        val plant = PlantEntity(
            id = 1L,
            name = "Monstera",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = 30,
            createdAt = 1000L,
            updatedAt = 1000L,
            dormancyStartMonth = 11,
            dormancyEndMonth = 2,
            dormantWateringIntervalDays = 35,
            fertilizingSeasons = "SPRING,SUMMER",
            repotPlanSeasonStartAt = 1_804_032_000_000L,
            repotPlanMadeAt = 1_790_000_000_000L,
            repottingSeasons = "SPRING,AUTUMN"
        )
        db.plantDao().insertPlant(plant)
        val log = CareLogEntity(
            id = 1L,
            plantId = 1L,
            careType = "WATER",
            loggedAt = 2000L,
            notes = null,
            photoUri = null,
            wateringFeedback = null
        )
        db.careLogDao().insertLog(log)

        val exportFile = tmpFolder.newFile("backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = false)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)
        assertEquals(1, (exportResult as BackupResult.ExportSuccess).plantCount)
        assertEquals(1, (exportResult as BackupResult.ExportSuccess).logCount)

        db.careLogDao().deleteAll()
        db.plantDao().deleteAll()
        assertEquals(0, db.plantDao().getAllPlants().first().size)

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)
        assertEquals(1, (importResult as BackupResult.ImportSuccess).plantCount)
        assertEquals(1, (importResult as BackupResult.ImportSuccess).logCount)

        val restoredPlants = db.plantDao().getAllPlants().first()
        assertEquals(1, restoredPlants.size)
        assertEquals("Monstera", restoredPlants[0].name)
        assertNull(restoredPlants[0].coverPhotoUri)
        assertEquals(11, restoredPlants[0].dormancyStartMonth)
        assertEquals(2, restoredPlants[0].dormancyEndMonth)
        assertEquals(35, restoredPlants[0].dormantWateringIntervalDays)
        assertEquals("SPRING,SUMMER", restoredPlants[0].fertilizingSeasons)
        assertEquals(1_804_032_000_000L, restoredPlants[0].repotPlanSeasonStartAt)
        assertEquals(1_790_000_000_000L, restoredPlants[0].repotPlanMadeAt)
        assertEquals("SPRING,AUTUMN", restoredPlants[0].repottingSeasons)
    }

    @Test
    fun olderBackupWithoutRepotFields_restoresPlanAndSeasonsAsUnset() = runBlocking {
        // A schema-20 backup predates the repot plan and preferred seasons (#809): they must restore as
        // "no plan, every season" — exactly a plant that never used the feature.
        val olderJson = """
            {
              "schemaVersion": 20,
              "exportedAt": 1000,
              "appVersion": "1.0",
              "plants": [{"id": 1, "name": "OlderPlant", "createdAt": 1000, "updatedAt": 1000,
                          "repottingIntervalDays": 360}],
              "careLogs": [],
              "settings": {"notificationsEnabled": true, "reminderHour": 9, "reminderMinute": 0}
            }
        """.trimIndent()
        val zipFile = tmpFolder.newFile("older_schema.yapt")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(olderJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val result = backupManager.importBackup(Uri.fromFile(zipFile))
        assertTrue("Expected ImportSuccess", result is BackupResult.ImportSuccess)

        val restored = db.plantDao().getAllPlants().first().single()
        assertEquals(360, restored.repottingIntervalDays)
        assertNull(restored.repotPlanSeasonStartAt)
        assertNull(restored.repotPlanMadeAt)
        assertNull(restored.repottingSeasons)
    }

    private suspend fun insertBasicPlant(id: Long) = db.plantDao().insertPlant(
        PlantEntity(
            id = id,
            name = "Plant $id",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
    )

    private suspend fun insertTripWithConfirmedVisit() {
        insertBasicPlant(1L)
        insertBasicPlant(2L)
        val awayDao = db.awayPeriodDao()
        awayDao.insertPeriod(AwayPeriodEntity(1L, 20_000L, 20_010L, 7, 5000L))
        awayDao.insertVisit(SitterVisitEntity(10L, 1L, 20_004L, "CONFIRMED", 6000L))
        awayDao.insertVisitPlants(
            listOf(SitterVisitPlantEntity(10L, 1L, true), SitterVisitPlantEntity(10L, 2L, false))
        )
    }

    private fun writeBackupZip(name: String, json: String): Uri {
        val zipFile = tmpFolder.newFile(name)
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return Uri.fromFile(zipFile)
    }

    @Test
    fun roundTrip_restoresTripsVisitsAndVisitPlants() = runBlocking {
        insertTripWithConfirmedVisit()
        val exportUri = Uri.fromFile(tmpFolder.newFile("away.yapt"))
        assertTrue(backupManager.exportBackup(exportUri, includePhotos = false) is BackupResult.ExportSuccess)

        db.awayPeriodDao().deleteAll()
        db.plantDao().deleteAll()
        assertTrue(backupManager.importBackup(exportUri) is BackupResult.ImportSuccess)

        val awayDao = db.awayPeriodDao()
        assertEquals(listOf(AwayPeriodEntity(1L, 20_000L, 20_010L, 7, 5000L)), awayDao.getAllPeriods())
        assertEquals(listOf(SitterVisitEntity(10L, 1L, 20_004L, "CONFIRMED", 6000L)), awayDao.getAllVisits())
        assertEquals(
            listOf(SitterVisitPlantEntity(10L, 1L, true), SitterVisitPlantEntity(10L, 2L, false)),
            awayDao.getAllVisitPlants()
        )
    }

    @Test
    fun roundTrip_restoresWhoWaters() = runBlocking {
        val trip = AwayPeriodEntity(1L, 20_000L, 20_010L, null, 5000L, wateredBy = "NOBODY")
        db.awayPeriodDao().insertPeriod(trip)
        val exportUri = Uri.fromFile(tmpFolder.newFile("nobody.yapt"))
        assertTrue(backupManager.exportBackup(exportUri, includePhotos = false) is BackupResult.ExportSuccess)

        db.awayPeriodDao().deleteAll()
        assertTrue(backupManager.importBackup(exportUri) is BackupResult.ImportSuccess)

        assertEquals(listOf(trip), db.awayPeriodDao().getAllPeriods())
    }

    @Test
    fun import_replacesExistingTripsAndVisits() = runBlocking {
        insertTripWithConfirmedVisit()
        val backupJson = """
            {"schemaVersion": 22, "exportedAt": 1000, "appVersion": "1.0",
             "plants": [{"id": 1, "name": "A", "createdAt": 1000, "updatedAt": 1000}],
             "careLogs": [],
             "settings": {"notificationsEnabled": true, "reminderHour": 9, "reminderMinute": 0},
             "awayPeriods": [{"id": 7, "firstDay": "2026-12-20", "lastDay": "2026-12-27", "createdAt": 1,
                              "visits": []}]}
        """.trimIndent()

        assertTrue(backupManager.importBackup(writeBackupZip("replace.yapt", backupJson)) is BackupResult.ImportSuccess)

        val awayDao = db.awayPeriodDao()
        assertEquals(listOf(7L), awayDao.getAllPeriods().map { it.id })
        assertTrue(awayDao.getAllVisits().isEmpty())
        assertTrue(awayDao.getAllVisitPlants().isEmpty())
    }

    @Test
    fun olderBackupWithoutAwayPeriods_restoresWithNoTrips() = runBlocking {
        insertTripWithConfirmedVisit()
        val olderJson = """
            {"schemaVersion": 21, "exportedAt": 1000, "appVersion": "1.0",
             "plants": [{"id": 1, "name": "Older", "createdAt": 1000, "updatedAt": 1000}],
             "careLogs": [],
             "settings": {"notificationsEnabled": true, "reminderHour": 9, "reminderMinute": 0}}
        """.trimIndent()

        assertTrue(backupManager.importBackup(writeBackupZip("older.yapt", olderJson)) is BackupResult.ImportSuccess)

        assertTrue(db.awayPeriodDao().getAllPeriods().isEmpty())
        assertEquals(1, db.plantDao().getAllPlants().first().size)
    }

    @Test
    fun import_skipsTripsAndVisitsWithBadDatesAndDropsVisitPlantsOfMissingPlants() = runBlocking {
        val backupJson = """
            {"schemaVersion": 22, "exportedAt": 1000, "appVersion": "1.0",
             "plants": [{"id": 1, "name": "A", "createdAt": 1000, "updatedAt": 1000}],
             "careLogs": [],
             "settings": {"notificationsEnabled": true, "reminderHour": 9, "reminderMinute": 0},
             "awayPeriods": [
               {"id": 1, "firstDay": "nonsense", "lastDay": "2026-10-20", "createdAt": 1, "visits": []},
               {"id": 2, "firstDay": "2026-10-10", "lastDay": "2026-10-20", "createdAt": 1, "visits": [
                 {"id": 20, "day": "also nonsense", "createdAt": 1, "plants": []},
                 {"id": 21, "day": "2026-10-14", "state": "PLANNED", "createdAt": 1, "plants": [
                   {"plantId": 1}, {"plantId": 99}]}
               ]}
             ]}
        """.trimIndent()

        assertTrue(backupManager.importBackup(writeBackupZip("bad_dates.yapt", backupJson)) is BackupResult.ImportSuccess)

        val awayDao = db.awayPeriodDao()
        assertEquals(listOf(2L), awayDao.getAllPeriods().map { it.id })
        assertEquals(listOf(21L), awayDao.getAllVisits().map { it.id })
        assertEquals(listOf(1L), awayDao.getAllVisitPlants().map { it.plantId })
    }

    @Test
    fun roundTrip_withPhotos() = runBlocking {
        val photoBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val photoFile = tmpFolder.newFile("cover.jpg")
        photoFile.writeBytes(photoBytes)
        val photoUri = Uri.fromFile(photoFile).toString()

        val plant = PlantEntity(
            id = 1L,
            name = "Ficus",
            species = null,
            room = null,
            coverPhotoUri = photoUri,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant)

        val exportFile = tmpFolder.newFile("backup_photos.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = true)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)

        db.plantDao().deleteAll()
        assertEquals(0, db.plantDao().getAllPlants().first().size)

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val restoredPlants = db.plantDao().getAllPlants().first()
        assertEquals(1, restoredPlants.size)
        assertNotNull("coverPhotoUri should not be null after photo round-trip", restoredPlants[0].coverPhotoUri)

        val restoredPath = restoredPlants[0].coverPhotoUri!!
        val restoredBytes = File(restoredPath).readBytes()
        assertArrayEquals("Restored photo bytes must match originals", photoBytes, restoredBytes)
    }

    /**
     * #736: a successful import schedules an orphan-photo sweep so a second restore's leftover
     * `restored_photos` files from the first restore get reclaimed.
     */
    @Test
    fun successfulImport_firesOnImportCompleted() = runBlocking {
        var callCount = 0
        val callbackBackupManager = BackupManager(context, db, dataStore, onImportCompleted = { callCount++ })
        db.plantDao().insertPlant(
            PlantEntity(
                id = 1L,
                name = "Pothos",
                species = null,
                room = null,
                coverPhotoUri = null,
                notes = null,
                wateringIntervalDays = null,
                fertilizingIntervalDays = null,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )
        val exportFile = tmpFolder.newFile("import_callback.yapt")
        val exportUri = Uri.fromFile(exportFile)
        callbackBackupManager.exportBackup(exportUri, includePhotos = false)
        assertEquals(0, callCount)

        val importResult = callbackBackupManager.importBackup(exportUri)

        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)
        assertEquals(1, callCount)
    }

    @Test
    fun failedImport_neverFiresOnImportCompleted() = runBlocking {
        var callCount = 0
        val callbackBackupManager = BackupManager(context, db, dataStore, onImportCompleted = { callCount++ })
        val corruptFile = tmpFolder.newFile("corrupt.yapt")
        corruptFile.writeBytes(byteArrayOf(0, 1, 2, 3))

        val importResult = callbackBackupManager.importBackup(Uri.fromFile(corruptFile))

        assertTrue("Expected Error", importResult is BackupResult.Error)
        assertEquals(0, callCount)
    }

    @Test
    fun roundTrip_withOptimizedPhotos_reducesDimensionsWithoutChangingSource() = runBlocking {
        val photoFile = tmpFolder.newFile("large-cover.jpg")
        Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888).also { bitmap ->
            photoFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
            bitmap.recycle()
        }
        val originalBytes = photoFile.readBytes()
        db.plantDao().insertPlant(
            PlantEntity(
                id = 1L,
                name = "Large photo",
                species = null,
                room = null,
                coverPhotoUri = Uri.fromFile(photoFile).toString(),
                notes = null,
                wateringIntervalDays = null,
                fertilizingIntervalDays = null,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        val exportFile = tmpFolder.newFile("optimized.yapt")
        assertTrue(
            backupManager.exportBackup(Uri.fromFile(exportFile), includePhotos = true, optimizePhotos = true) is
                BackupResult.ExportSuccess
        )
        assertArrayEquals("Export must not alter the gallery source", originalBytes, photoFile.readBytes())

        db.plantDao().deleteAll()
        assertTrue(backupManager.importBackup(Uri.fromFile(exportFile)) is BackupResult.ImportSuccess)
        val restored = File(db.plantDao().getAllPlants().first().single().coverPhotoUri!!)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(restored.path, bounds)
        assertEquals(1920, maxOf(bounds.outWidth, bounds.outHeight))
        assertTrue(restored.length() < originalBytes.size)
    }

    @Test
    fun existingCameraPhotos_areCompressedOnlyOnce() = runBlocking {
        val imagesDir = tmpFolder.newFolder("existing-images")
        val photoFile = imagesDir.resolve("pre-309-${System.nanoTime()}.jpg")
        try {
            Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888).also { bitmap ->
                photoFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
                bitmap.recycle()
            }

            assertEquals(1, ExistingCameraPhotoCompression.runIfNeeded(context, dataStore, imagesDir))
            val firstRunBytes = photoFile.readBytes()
            // Simulate process death after the file move but before the final global marker was durable.
            dataStore.edit { it.remove(SettingsKeys.CAMERA_PHOTO_COMPRESSION_FIXUP_DONE) }
            assertEquals(1, ExistingCameraPhotoCompression.runIfNeeded(context, dataStore, imagesDir))
            assertArrayEquals(firstRunBytes, photoFile.readBytes())
            assertEquals(0, ExistingCameraPhotoCompression.runIfNeeded(context, dataStore, imagesDir))
            assertArrayEquals(firstRunBytes, photoFile.readBytes())
        } finally {
            photoFile.delete()
        }
    }

    @Test
    fun emptyDb_exportAndImport() = runBlocking {
        val exportFile = tmpFolder.newFile("empty_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = false)

        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)
        assertEquals(0, (exportResult as BackupResult.ExportSuccess).plantCount)
        assertEquals(0, exportResult.logCount)

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)
        assertEquals(0, (importResult as BackupResult.ImportSuccess).plantCount)
        assertEquals(0, db.plantDao().getAllPlants().first().size)
    }

    @Test
    fun futureSchema_returnsWarningThenImportsOnProceed() = runBlocking {
        val futureJson = """
            {"schemaVersion":999,"exportedAt":1000,"appVersion":"99.0","plants":[{"id":1,"name":"FuturePlant","createdAt":1000,"updatedAt":1000}],"careLogs":[],"settings":{"notificationsEnabled":true,"reminderHour":9,"reminderMinute":0}}
        """.trimIndent()

        val zipFile = tmpFolder.newFile("future.yapt")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(futureJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val uri = Uri.fromFile(zipFile)

        val result = backupManager.importBackup(uri)
        assertTrue("Expected FutureSchemaWarning", result is BackupResult.FutureSchemaWarning)
        assertEquals(999, (result as BackupResult.FutureSchemaWarning).schemaVersion)
        assertEquals(0, db.plantDao().getAllPlants().first().size)

        val proceedResult = result.onProceed()
        assertTrue("Expected ImportSuccess after proceed", proceedResult is BackupResult.ImportSuccess)
        assertEquals(1, (proceedResult as BackupResult.ImportSuccess).plantCount)

        val plants = db.plantDao().getAllPlants().first()
        assertEquals(1, plants.size)
        assertEquals("FuturePlant", plants[0].name)
    }

    @Test
    fun corruptZip_returnsError() = runBlocking {
        val corruptFile = tmpFolder.newFile("corrupt.yapt")
        corruptFile.writeBytes(ByteArray(256) { it.toByte() })
        val uri = Uri.fromFile(corruptFile)

        val result = backupManager.importBackup(uri)
        assertTrue("Expected BackupResult.Error for corrupt ZIP", result is BackupResult.Error)
        assertEquals(0, db.plantDao().getAllPlants().first().size)
    }

    @Test
    fun missingBackupJson_returnsError() = runBlocking {
        val zipFile = tmpFolder.newFile("nojson.yapt")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("photos/some.jpg"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
        }
        val uri = Uri.fromFile(zipFile)

        val result = backupManager.importBackup(uri)
        assertTrue("Expected BackupResult.Error when backup.json is missing", result is BackupResult.Error)
        assertEquals(0, db.plantDao().getAllPlants().first().size)
    }

    @Test
    fun zipSlip_photoDoesNotEscapeFilesDir() = runBlocking {
        val validJson = """
            {"schemaVersion":1,"exportedAt":1000,"appVersion":"1.0","plants":[],"careLogs":[],"settings":{"notificationsEnabled":true,"reminderHour":9,"reminderMinute":0}}
        """.trimIndent()

        val zipFile = tmpFolder.newFile("zipslip.yapt")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(validJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("photos/../../prefs.xml"))
            zip.write("sensitive".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val result = backupManager.importBackup(Uri.fromFile(zipFile))
        // BackupManager strictly rejects backups containing zip-slip paths.
        assertTrue("Expected Error on zip-slip attempt", result is BackupResult.Error)

        // Security property: the malicious entry must not land outside filesDir.
        assertFalse(
            "Zip-slip file must NOT land in filesDir root",
            File(context.filesDir, "prefs.xml").exists()
        )
        assertFalse(
            "Zip-slip file must NOT escape to parent of filesDir",
            File(context.filesDir.parentFile ?: context.filesDir, "prefs.xml").exists()
        )
    }

    @Test
    fun settingsRoundTrip() = runBlocking {
        dataStore.edit { prefs ->
            prefs[SettingsKeys.NOTIFICATIONS_ENABLED] = false
            prefs[SettingsKeys.REMINDER_HOUR] = 21
            prefs[SettingsKeys.REMINDER_MINUTE] = 30
            prefs[SettingsKeys.PHOTO_REMINDER_ENABLED] = true
            prefs[SettingsKeys.THEME_MODE] = "DARK"
            prefs[SettingsKeys.ASK_BEFORE_CHANGING_INTERVALS] = false
            prefs[SettingsKeys.SEASONAL_AMPLITUDE] = "STRONG"
            prefs[SettingsKeys.POST_WATERING_REMINDER_ENABLED] = false
        }

        val exportFile = tmpFolder.newFile("settings_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        backupManager.exportBackup(exportUri, includePhotos = false)

        dataStore.edit { prefs ->
            prefs[SettingsKeys.NOTIFICATIONS_ENABLED] = true
            prefs[SettingsKeys.REMINDER_HOUR] = 9
            prefs[SettingsKeys.REMINDER_MINUTE] = 0
            prefs[SettingsKeys.PHOTO_REMINDER_ENABLED] = false
            prefs[SettingsKeys.THEME_MODE] = "SYSTEM"
            prefs[SettingsKeys.ASK_BEFORE_CHANGING_INTERVALS] = true
            prefs[SettingsKeys.SEASONAL_AMPLITUDE] = "STANDARD"
            prefs[SettingsKeys.POST_WATERING_REMINDER_ENABLED] = true
            prefs[SettingsKeys.POST_WATERING_REMINDER_PENDING_AT] = 123L
        }

        val result = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", result is BackupResult.ImportSuccess)

        val prefs = dataStore.data.first()
        assertFalse(
            "notificationsEnabled should be restored to false",
            prefs[SettingsKeys.NOTIFICATIONS_ENABLED] ?: true
        )
        assertEquals(21, prefs[SettingsKeys.REMINDER_HOUR])
        assertEquals(30, prefs[SettingsKeys.REMINDER_MINUTE])
        assertTrue(
            "photoReminderEnabled should be restored to true",
            prefs[SettingsKeys.PHOTO_REMINDER_ENABLED] ?: false
        )
        assertEquals("DARK", prefs[SettingsKeys.THEME_MODE])
        assertFalse(
            "askBeforeChangingIntervals should be restored to false",
            prefs[SettingsKeys.ASK_BEFORE_CHANGING_INTERVALS] ?: true
        )
        assertEquals(
            "seasonalAmplitude should be restored to STRONG",
            "STRONG",
            prefs[SettingsKeys.SEASONAL_AMPLITUDE]
        )
        assertFalse(
            "postWateringReminderEnabled should be restored to false",
            prefs[SettingsKeys.POST_WATERING_REMINDER_ENABLED] ?: true
        )
        assertNull(
            "postWateringReminderPendingAt should be cleared rather than restored",
            prefs[SettingsKeys.POST_WATERING_REMINDER_PENDING_AT]
        )
    }

    @Test
    fun wateringAdjustments_roundTrip() = runBlocking {
        val plant = PlantEntity(
            id = 1L,
            name = "Monstera",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = 9,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant)
        db.wateringAdjustmentDao().insertAdjustment(
            com.yapt.planttracker.data.entity.WateringAdjustmentEntity(
                id = 1L,
                plantId = 1L,
                triggeredAt = 5000L,
                trigger = "WATER_TOO_SOON",
                beforeIntervalDays = 8,
                afterIntervalDays = 9
            )
        )

        val exportFile = tmpFolder.newFile("adjustments_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        backupManager.exportBackup(exportUri, includePhotos = false)

        db.plantDao().deleteAll()

        val result = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", result is BackupResult.ImportSuccess)

        val restored = db.wateringAdjustmentDao().getAllAdjustments().first()
        assertEquals(1, restored.size)
        assertEquals("WATER_TOO_SOON", restored[0].trigger)
        assertEquals(8, restored[0].beforeIntervalDays)
        assertEquals(9, restored[0].afterIntervalDays)
    }

    @Test
    fun themeMode_oldBackupWithoutField_defaultsToSystem() = runBlocking {
        dataStore.edit { prefs -> prefs[SettingsKeys.THEME_MODE] = "DARK" }

        val oldJson = """
            {"schemaVersion":5,"exportedAt":1000,"appVersion":"1.0","plants":[],"careLogs":[],"settings":{"notificationsEnabled":true,"reminderHour":9,"reminderMinute":0}}
        """.trimIndent()

        val zipFile = tmpFolder.newFile("old_no_theme.yapt")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(oldJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val importResult = backupManager.importBackup(Uri.fromFile(zipFile))
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val prefs = dataStore.data.first()
        assertEquals("SYSTEM", prefs[SettingsKeys.THEME_MODE])
    }

    @Test
    fun photoContentIntegrity_sha256Match() = runBlocking {
        val knownBytes = "Hello YAPT photo integrity test".toByteArray(Charsets.UTF_8)
        val photoFile = tmpFolder.newFile("integrity.jpg")
        photoFile.writeBytes(knownBytes)
        val photoUri = Uri.fromFile(photoFile).toString()

        val plant = PlantEntity(
            id = 1L,
            name = "IntegrityPlant",
            species = null,
            room = null,
            coverPhotoUri = photoUri,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant)

        val exportFile = tmpFolder.newFile("integrity_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        backupManager.exportBackup(exportUri, includePhotos = true)

        db.plantDao().deleteAll()

        backupManager.importBackup(exportUri)

        val restoredPlants = db.plantDao().getAllPlants().first()
        assertEquals(1, restoredPlants.size)
        val restoredPath = restoredPlants[0].coverPhotoUri
        assertNotNull("Restored coverPhotoUri must not be null", restoredPath)

        val restoredBytes = File(restoredPath!!).readBytes()
        val digest = MessageDigest.getInstance("SHA-256")
        val originalHash = digest.digest(knownBytes)
        digest.reset()
        val restoredHash = digest.digest(restoredBytes)
        assertArrayEquals("SHA-256 hash of restored photo must match original", originalHash, restoredHash)
    }

    @Test
    fun plantPhotos_roundTrip_withPhotos() = runBlocking {
        val photoBytes = byteArrayOf(10, 20, 30)
        val photoFile = tmpFolder.newFile("gallery.jpg")
        photoFile.writeBytes(photoBytes)
        val photoUri = Uri.fromFile(photoFile).toString()

        val plant = PlantEntity(
            id = 1L,
            name = "GalleryPlant",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant)
        db.plantPhotoDao().insertPhoto(PlantPhotoEntity(id = 1L, plantId = 1L, uri = photoUri, capturedAt = 1000L))

        val exportFile = tmpFolder.newFile("gallery_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = true)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)

        db.plantPhotoDao().deleteAll()
        db.plantDao().deleteAll()

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val restoredPhotos = db.plantPhotoDao().getAllPhotos().first()
        assertEquals(1, restoredPhotos.size)
        assertNotNull("Restored photo URI should not be null", restoredPhotos[0].uri)
        val restoredBytes = File(restoredPhotos[0].uri).readBytes()
        assertArrayEquals("Restored photo bytes must match originals", photoBytes, restoredBytes)
    }

    @Test
    fun plantPhotos_oldBackupWithoutField_importsSuccessfully() = runBlocking {
        val oldJson = """
            {"schemaVersion":2,"exportedAt":1000,"appVersion":"1.0","plants":[{"id":1,"name":"OldPlant","createdAt":1000,"updatedAt":1000}],"careLogs":[],"settings":{"notificationsEnabled":true,"reminderHour":9,"reminderMinute":0}}
        """.trimIndent()

        val zipFile = tmpFolder.newFile("old_schema.yapt")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(oldJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val importResult = backupManager.importBackup(Uri.fromFile(zipFile))
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val plants = db.plantDao().getAllPlants().first()
        assertEquals(1, plants.size)
        assertEquals("OldPlant", plants[0].name)

        val photos = db.plantPhotoDao().getAllPhotos().first()
        assertEquals(0, photos.size)
    }

    @Test
    fun customReminders_multiPlantRoundTrip_attributesReminderToCorrectPlant() = runBlocking {
        val plant1 = PlantEntity(
            id = 1L,
            name = "Monstera",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        val plant2 = PlantEntity(
            id = 2L,
            name = "Ficus",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant1)
        db.plantDao().insertPlant(plant2)

        db.customReminderDao().insertReminder(
            CustomReminderEntity(
                id = 1L,
                plantId = 1L,
                name = "Neem oil treatment",
                intervalDays = 7,
                lastDoneAt = null,
                createdAt = 1000L
            )
        )
        db.customReminderDao().insertReminder(
            CustomReminderEntity(
                id = 2L,
                plantId = 1L,
                name = "Rotate pot",
                intervalDays = 30,
                lastDoneAt = 2000L,
                createdAt = 1500L
            )
        )
        db.customReminderDao().insertReminder(
            CustomReminderEntity(
                id = 3L,
                plantId = 2L,
                name = "Fungicide spray",
                intervalDays = 14,
                lastDoneAt = null,
                createdAt = 1200L
            )
        )

        val exportFile = tmpFolder.newFile("custom_reminders_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = false)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)

        db.customReminderDao().deleteAll()
        db.plantDao().deleteAll()

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val plant1Reminders = db.customReminderDao().getRemindersForPlant(1L).first()
        assertEquals(2, plant1Reminders.size)
        assertEquals(
            setOf("Neem oil treatment", "Rotate pot"),
            plant1Reminders.map { it.name }.toSet()
        )
        assertTrue(plant1Reminders.all { it.plantId == 1L })

        val plant2Reminders = db.customReminderDao().getRemindersForPlant(2L).first()
        assertEquals(1, plant2Reminders.size)
        assertEquals("Fungicide spray", plant2Reminders[0].name)
        assertEquals(2L, plant2Reminders[0].plantId)
    }

    @Test
    fun plantIssues_multiPlantRoundTrip_attributesIssueToCorrectPlantAndPreservesResolution() = runBlocking {
        val plant1 = PlantEntity(
            id = 1L,
            name = "Monstera",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        val plant2 = PlantEntity(
            id = 2L,
            name = "Ficus",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant1)
        db.plantDao().insertPlant(plant2)

        val reminderId = db.customReminderDao().insertReminder(
            CustomReminderEntity(
                plantId = 1L,
                name = "Neem oil treatment",
                intervalDays = 7,
                lastDoneAt = null,
                createdAt = 1000L
            )
        )
        db.plantIssueDao().insertIssue(
            PlantIssueEntity(
                id = 1L,
                plantId = 1L,
                name = "Spider mites",
                startedAt = 1000L,
                resolvedAt = null,
                resolutionNote = null,
                linkedReminderId = reminderId
            )
        )
        db.plantIssueDao().insertIssue(
            PlantIssueEntity(
                id = 2L,
                plantId = 2L,
                name = "Root rot",
                startedAt = 1500L,
                resolvedAt = 5000L,
                resolutionNote = "Repotted with fresh soil",
                linkedReminderId = null
            )
        )

        val exportFile = tmpFolder.newFile("plant_issues_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = false)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)

        db.plantIssueDao().deleteAll()
        db.customReminderDao().deleteAll()
        db.plantDao().deleteAll()

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val plant1Issues = db.plantIssueDao().getIssuesForPlant(1L).first()
        assertEquals(1, plant1Issues.size)
        assertEquals("Spider mites", plant1Issues[0].name)
        assertNull(plant1Issues[0].resolvedAt)
        assertEquals(reminderId, plant1Issues[0].linkedReminderId)

        val plant2Issues = db.plantIssueDao().getIssuesForPlant(2L).first()
        assertEquals(1, plant2Issues.size)
        assertEquals("Root rot", plant2Issues[0].name)
        assertEquals(5000L, plant2Issues[0].resolvedAt)
        assertEquals("Repotted with fresh soil", plant2Issues[0].resolutionNote)
        assertNull(plant2Issues[0].linkedReminderId)
    }

    @Test
    fun archivedPlant_roundTrip_remainsArchivedWithFullHistory() = runBlocking {
        val activePlant = PlantEntity(
            id = 1L,
            name = "Monstera",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        val archivedPlant = PlantEntity(
            id = 2L,
            name = "Ficus",
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(activePlant)
        db.plantDao().insertPlant(archivedPlant)
        db.plantDao().archivePlant(2L, 5000L)
        db.careLogDao().insertLog(
            CareLogEntity(
                id = 1L,
                plantId = 2L,
                careType = "WATER",
                loggedAt = 2000L,
                notes = null,
                photoUri = null,
                wateringFeedback = null
            )
        )

        // Confirm the archived plant is excluded from the active-only query before export, so the
        // subsequent assertions exercise the archived-inclusive backup path, not a no-op.
        assertEquals(1, db.plantDao().getAllPlants().first().size)

        val exportFile = tmpFolder.newFile("archived_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = false)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)
        assertEquals(2, (exportResult as BackupResult.ExportSuccess).plantCount)
        assertEquals(1, exportResult.logCount)

        db.careLogDao().deleteAll()
        db.plantDao().deleteAll()

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)
        assertEquals(2, (importResult as BackupResult.ImportSuccess).plantCount)
        assertEquals(1, importResult.logCount)

        val activeOnly = db.plantDao().getAllPlants().first()
        assertEquals(1, activeOnly.size)
        assertEquals("Monstera", activeOnly[0].name)

        val archived = db.plantDao().getArchivedPlants().first()
        assertEquals(1, archived.size)
        assertEquals("Ficus", archived[0].name)
        assertEquals(5000L, archived[0].archivedAt)

        val archivedLogs = db.careLogDao().getAllLogs().first().filter { it.plantId == 2L }
        assertEquals(1, archivedLogs.size)
    }

    @Test
    fun hiddenPlant_roundTrip_remainsHiddenAndOlderBackupsImportVisible() = runBlocking {
        fun plant(id: Long, name: String) = PlantEntity(
            id = id,
            name = name,
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant(1L, "Monstera"))
        db.plantDao().insertPlant(plant(2L, "Ficus"))
        db.plantDao().updateHiddenAt(2L, 6000L)

        val exportFile = tmpFolder.newFile("hidden_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = false)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)
        assertEquals(2, (exportResult as BackupResult.ExportSuccess).plantCount)

        db.plantDao().deleteAll()
        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        assertEquals(listOf("Monstera"), db.plantDao().getAllPlants().first().map { it.name })
        val hidden = db.plantDao().getHiddenPlants().first()
        assertEquals(listOf("Ficus"), hidden.map { it.name })
        assertEquals(6000L, hidden[0].hiddenAt)
    }

    @Test
    fun overrideMadeAt_roundTrip_restoresTheStamp() = runBlocking {
        db.plantDao().insertPlant(
            PlantEntity(
                id = 1L,
                name = "Rescheduled",
                species = null,
                room = null,
                coverPhotoUri = null,
                notes = null,
                wateringIntervalDays = 7,
                fertilizingIntervalDays = null,
                createdAt = 1000L,
                updatedAt = 1000L,
                wateringDueDateOverride = 9000L,
                wateringDueDateOverrideMadeAt = 8000L
            )
        )

        val exportFile = tmpFolder.newFile("override_made_at_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        assertTrue(backupManager.exportBackup(exportUri, includePhotos = false) is BackupResult.ExportSuccess)
        assertTrue(backupManager.importBackup(exportUri) is BackupResult.ImportSuccess)

        val restored = db.plantDao().getAllPlants().first().single()
        assertEquals(9000L, restored.wateringDueDateOverride)
        assertEquals(8000L, restored.wateringDueDateOverrideMadeAt)
    }

    @Test
    fun plantFamily_roundTrip_restoresLinksAndPropagateLogs() = runBlocking {
        fun plant(id: Long, name: String) = PlantEntity(
            id = id,
            name = name,
            species = null,
            room = null,
            coverPhotoUri = null,
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant(1L, "Mother"))
        db.plantDao().insertPlant(plant(2L, "Cutting"))
        db.plantDao().insertPlant(plant(3L, "Grandcutting"))
        db.plantDao().linkToParent(2L, 1L)
        db.plantDao().linkToParent(3L, 2L)
        db.careLogDao().insertLog(
            CareLogEntity(
                plantId = 1L,
                careType = "PROPAGATE",
                loggedAt = 5000L,
                notes = null,
                photoUri = null,
                wateringFeedback = null
            )
        )

        val exportFile = tmpFolder.newFile("family_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        assertTrue(backupManager.exportBackup(exportUri, includePhotos = false) is BackupResult.ExportSuccess)

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val byName = db.plantDao().getAllPlants().first().associateBy { it.name }
        assertNull(byName.getValue("Mother").propagatedFromId)
        assertEquals(1L, byName.getValue("Cutting").propagatedFromId)
        assertEquals(2L, byName.getValue("Grandcutting").propagatedFromId)
        assertEquals(
            listOf("PROPAGATE"),
            db.careLogDao().getAllLogs().first().map { it.careType }
        )
    }

    @Test
    fun unreadablePhoto_isSkippedWithoutDanglingUri() = runBlocking {
        val plant = PlantEntity(
            id = 1L,
            name = "Cactus",
            species = null,
            room = null,
            coverPhotoUri = "content://missing/authority/does-not-exist.jpg",
            notes = null,
            wateringIntervalDays = null,
            fertilizingIntervalDays = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.plantDao().insertPlant(plant)

        val exportFile = tmpFolder.newFile("unreadable_photo_backup.yapt")
        val exportUri = Uri.fromFile(exportFile)
        val exportResult = backupManager.exportBackup(exportUri, includePhotos = true)
        assertTrue("Expected ExportSuccess", exportResult is BackupResult.ExportSuccess)
        assertEquals(1, (exportResult as BackupResult.ExportSuccess).skippedPhotoCount)

        db.plantDao().deleteAll()

        val importResult = backupManager.importBackup(exportUri)
        assertTrue("Expected ImportSuccess", importResult is BackupResult.ImportSuccess)

        val restoredPlants = db.plantDao().getAllPlants().first()
        assertEquals(1, restoredPlants.size)
        assertNull(
            "An unreadable source photo must restore to null, never the raw zip path",
            restoredPlants[0].coverPhotoUri
        )
    }

    @Test
    fun manifestReferencesNeverWrittenPhoto_restoresAsNull() = runBlocking {
        // Simulates a backup exported by pre-#817 code (or a zip corrupted after export), where the
        // manifest references a photo path that was never actually written into the zip — the exact
        // dangling-URI shape #817's restore-side hardening guards against, independent of whether the
        // export-side race that used to produce it can still occur.
        val danglingJson = """
            {
              "schemaVersion": 20,
              "exportedAt": 1000,
              "appVersion": "1.0",
              "plants": [
                {
                  "id": 1,
                  "name": "DanglingPlant",
                  "createdAt": 1000,
                  "updatedAt": 1000,
                  "coverPhotoUri": "photos/never-written-cover.jpg"
                }
              ],
              "careLogs": [
                {
                  "id": 1,
                  "plantId": 1,
                  "careType": "WATER",
                  "loggedAt": 2000,
                  "photoUri": "photos/never-written-log.jpg"
                }
              ],
              "settings": {"notificationsEnabled": true, "reminderHour": 9, "reminderMinute": 0}
            }
        """.trimIndent()

        val zipFile = tmpFolder.newFile("dangling_manifest.yapt")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(danglingJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            // Deliberately no "photos/never-written-*.jpg" entry — the manifest claims photos that
            // were never actually copied into this zip.
        }

        val result = backupManager.importBackup(Uri.fromFile(zipFile))
        assertTrue("Expected ImportSuccess", result is BackupResult.ImportSuccess)

        val restoredPlants = db.plantDao().getAllPlants().first()
        assertEquals(1, restoredPlants.size)
        assertNull(
            "A manifest-only photo reference with no matching zip entry must restore to null",
            restoredPlants[0].coverPhotoUri
        )

        val restoredLogs = db.careLogDao().getAllLogs().first()
        assertEquals(1, restoredLogs.size)
        assertNull(
            "A manifest-only photo reference with no matching zip entry must restore to null",
            restoredLogs[0].photoUri
        )
    }

    @Test
    fun exportFailure_tempFileDeleted() = runBlocking {
        val cacheFilesBefore = context.cacheDir.listFiles()?.toSet() ?: emptySet()

        val result = backupManager.exportBackup(Uri.parse("content://invalid/does/not/exist"), includePhotos = false)

        assertTrue("Expected BackupResult.Error for unresolvable URI", result is BackupResult.Error)
        val cacheFilesAfter = context.cacheDir.listFiles()?.toSet() ?: emptySet()
        val newFiles = cacheFilesAfter - cacheFilesBefore
        assertTrue("No temp files should remain in cacheDir after a failed export", newFiles.isEmpty())
    }
}
