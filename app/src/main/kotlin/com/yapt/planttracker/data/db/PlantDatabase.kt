package com.yapt.planttracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yapt.planttracker.data.entity.AwayPeriodEntity
import com.yapt.planttracker.data.entity.CareLogEntity
import com.yapt.planttracker.data.entity.CustomReminderEntity
import com.yapt.planttracker.data.entity.PlantEntity
import com.yapt.planttracker.data.entity.PlantIssueEntity
import com.yapt.planttracker.data.entity.PlantPhotoEntity
import com.yapt.planttracker.data.entity.SitterVisitEntity
import com.yapt.planttracker.data.entity.SitterVisitPlantEntity
import com.yapt.planttracker.data.entity.WateringAdjustmentEntity
import com.yapt.planttracker.domain.schedule.SeasonalAmplitude
import com.yapt.planttracker.domain.schedule.SeasonalWatering
import java.time.LocalDate

@Database(
    entities = [
        PlantEntity::class,
        CareLogEntity::class,
        PlantPhotoEntity::class,
        CustomReminderEntity::class,
        PlantIssueEntity::class,
        WateringAdjustmentEntity::class,
        AwayPeriodEntity::class,
        SitterVisitEntity::class,
        SitterVisitPlantEntity::class
    ],
    version = PlantDatabase.DB_VERSION,
    exportSchema = true
)
abstract class PlantDatabase : RoomDatabase() {

    abstract fun plantDao(): PlantDao
    abstract fun careLogDao(): CareLogDao
    abstract fun plantPhotoDao(): PlantPhotoDao
    abstract fun customReminderDao(): CustomReminderDao
    abstract fun plantIssueDao(): PlantIssueDao
    abstract fun wateringAdjustmentDao(): WateringAdjustmentDao
    abstract fun awayPeriodDao(): AwayPeriodDao

    companion object {
        // Single source of truth for the schema version, shared with the @Database
        // annotation above so the developer-mode build-info row can never drift from it (#520).
        const val DB_VERSION = 25

        @Volatile
        private var INSTANCE: PlantDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN wateringDueDateOverride INTEGER")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN useLiquidFertilizer INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE care_logs ADD COLUMN fertilizerType TEXT NOT NULL DEFAULT 'UNSPECIFIED'")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plant_photos` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`plantId` INTEGER NOT NULL, " +
                        "`uri` TEXT NOT NULL, " +
                        "`capturedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_plant_photos_plantId` ON `plant_photos` (`plantId`)"
                )
                db.execSQL(
                    "INSERT INTO plant_photos (plantId, uri, capturedAt) " +
                        "SELECT id, coverPhotoUri, createdAt FROM plants WHERE coverPhotoUri IS NOT NULL"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plant_photos_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`plantId` INTEGER NOT NULL, " +
                        "`uri` TEXT NOT NULL, " +
                        "`capturedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "INSERT INTO plant_photos_new (id, plantId, uri, capturedAt) " +
                        "SELECT MIN(id), plantId, uri, MIN(capturedAt) FROM plant_photos GROUP BY plantId, uri"
                )
                db.execSQL("DROP TABLE plant_photos")
                db.execSQL("ALTER TABLE plant_photos_new RENAME TO plant_photos")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_plant_photos_plantId` ON `plant_photos` (`plantId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_plant_photos_plantId_uri` ON `plant_photos` (`plantId`, `uri`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN archivedAt INTEGER")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN repottingIntervalDays INTEGER")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_reminders` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`plantId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`intervalDays` INTEGER NOT NULL, " +
                        "`lastDoneAt` INTEGER, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_custom_reminders_plantId` ON `custom_reminders` (`plantId`)"
                )
                // No FK constraint: a CUSTOM log's customReminderId may outlive its reminder (#232),
                // so a plain ALTER TABLE ADD COLUMN is sufficient — no table rebuild needed.
                db.execSQL("ALTER TABLE care_logs ADD COLUMN customReminderId INTEGER")
            }
        }

        @Suppress("MagicNumber")
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plant_issues` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`plantId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`resolvedAt` INTEGER, " +
                        "`resolutionNote` TEXT, " +
                        "`linkedReminderId` INTEGER, " +
                        "FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_plant_issues_plantId` ON `plant_issues` (`plantId`)"
                )
            }
        }

        // #568: wateringConfidence backs the multiplicative + confidence-weighted adaptive watering
        // model (technical ADR-0021), tracked and read unconditionally.
        @Suppress("MagicNumber")
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN wateringConfidence INTEGER")
            }
        }

        // #569 (product ADR-0026): wateringBaseIntervalDays is a season-neutral reference used only
        // when amplitude isn't Off and the plant isn't pinned. Not a pure ALTER — every existing
        // plant's base is de-seasonalized to *migration day* (`wateringIntervalDays / season(today)`)
        // so its effective interval on migration day is unchanged, regardless of what month the
        // migration happens to run in. Always uses SeasonalAmplitude.STANDARD (a Room migration can't
        // read the not-yet-chosen DataStore amplitude setting synchronously, and STANDARD is the
        // registry default once the flag is turned on). pinIntervalToBase defaults false for every
        // existing row. Both columns ship unconditionally regardless of the flag's state.
        @Suppress("MagicNumber")
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN wateringBaseIntervalDays REAL")
                db.execSQL("ALTER TABLE plants ADD COLUMN pinIntervalToBase INTEGER NOT NULL DEFAULT 0")

                val migrationDate = LocalDate.now()
                val seasonFactor = SeasonalWatering.season(
                    migrationDate,
                    SeasonalAmplitude.STANDARD.value,
                    SeasonalWatering.currentHemisphere()
                )
                db.query("SELECT id, wateringIntervalDays FROM plants WHERE wateringIntervalDays IS NOT NULL")
                    .use { cursor ->
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(0)
                            val intervalDays = cursor.getInt(1)
                            val base = intervalDays / seasonFactor
                            db.execSQL(
                                "UPDATE plants SET wateringBaseIntervalDays = ? WHERE id = ?",
                                arrayOf<Any>(base, id)
                            )
                        }
                    }
            }
        }

        // #572: watering_adjustments backs the "Why this date?" sheet's "Recent adjustments" list — a
        // dedicated table (not a CareLog replay, product ADR-0028) since a dialog dismissal or manual
        // interval edit changes wateringConfidence/base without ever writing a CareLog row.
        @Suppress("MagicNumber")
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watering_adjustments` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`plantId` INTEGER NOT NULL, " +
                        "`triggeredAt` INTEGER NOT NULL, " +
                        "`trigger` TEXT NOT NULL, " +
                        "`beforeIntervalDays` INTEGER NOT NULL, " +
                        "`afterIntervalDays` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_watering_adjustments_plantId` ON `watering_adjustments` (`plantId`)"
                )
            }
        }

        // #571: wateringResetAt/wateringFreezeUntil back the REPOT/room-change confidence-reset
        // lifecycle events — plain columns written once as a side effect at reset time (never derived
        // live from querying REPOT log history), so editing/deleting a past REPOT log can't spuriously
        // re-trigger a reset.
        @Suppress("MagicNumber")
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN wateringResetAt INTEGER")
                db.execSQL("ALTER TABLE plants ADD COLUMN wateringFreezeUntil INTEGER")
            }
        }

        // #759 (product ADR-0044): dormancyStartMonth/dormancyEndMonth back the per-plant dormancy
        // window (1-12, both null = no dormancy). Pure ALTER TABLE, no row iteration — every existing
        // row is untouched and reads back null for both columns.
        @Suppress("MagicNumber")
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN dormancyStartMonth INTEGER")
                db.execSQL("ALTER TABLE plants ADD COLUMN dormancyEndMonth INTEGER")
            }
        }

        // #795 (product ADR-0049), redefined in place — v15 never shipped in a release (#791 merged
        // after 0.31.0 cut), so this rewrites the migration rather than adding a new one. A single
        // nullable comma-separated FertilizingSeason-name column; null means every season is active,
        // preserving every existing plant unchanged.
        @Suppress("MagicNumber")
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN fertilizingSeasons TEXT")
            }
        }

        // #785 (product ADR-0046): an optional fixed cadence for watering during dormancy.
        @Suppress("MagicNumber")
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN dormantWateringIntervalDays INTEGER")
            }
        }

        // #809 (product ADR-0057): the one-off planned-repot target season start, the instant the plan
        // was made, and the recurring repotting interval's preferred seasons. Pure ALTER TABLE — every
        // existing row reads back null for all three (no plan, every season), so nothing changes.
        @Suppress("MagicNumber")
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN repotPlanSeasonStartAt INTEGER")
                db.execSQL("ALTER TABLE plants ADD COLUMN repotPlanMadeAt INTEGER")
                db.execSQL("ALTER TABLE plants ADD COLUMN repottingSeasons TEXT")
            }
        }

        // #896 (product ADR-0065, technical ADR-0038): Away mode storage. Plain CREATE TABLEs, nothing to
        // backfill, so every existing row is untouched. No foreign keys on away_periods (a trip is global).
        @Suppress("MagicNumber")
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `away_periods` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`firstDay` INTEGER NOT NULL, " +
                        "`lastDay` INTEGER NOT NULL, " +
                        "`visitEveryDays` INTEGER, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sitter_visits` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`awayPeriodId` INTEGER NOT NULL, " +
                        "`day` INTEGER NOT NULL, " +
                        "`state` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`awayPeriodId`) REFERENCES `away_periods`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sitter_visits_awayPeriodId` ON `sitter_visits` (`awayPeriodId`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sitter_visit_plants` (" +
                        "`visitId` INTEGER NOT NULL, " +
                        "`plantId` INTEGER NOT NULL, " +
                        "`watered` INTEGER, " +
                        "PRIMARY KEY(`visitId`, `plantId`), " +
                        "FOREIGN KEY(`visitId`) REFERENCES `sitter_visits`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sitter_visit_plants_plantId` " +
                        "ON `sitter_visit_plants` (`plantId`)"
                )
            }
        }

        // #915 (product ADR-0066): when the owner hid a living plant from operational surfaces. Pure ALTER
        // TABLE — every existing row reads back null, so every plant stays visible.
        @Suppress("MagicNumber")
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN hiddenAt INTEGER")
            }
        }

        // #960 (product ADR-0073): self-referencing parent link for plant families. SQLite allows ADD COLUMN
        // with a REFERENCES clause when the default is NULL, so no table rebuild is needed; every existing
        // row reads back null (no recorded parent).
        @Suppress("MagicNumber")
        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE plants ADD COLUMN propagatedFromId INTEGER " +
                        "REFERENCES plants(id) ON UPDATE NO ACTION ON DELETE SET NULL"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_plants_propagatedFromId` ON `plants` (`propagatedFromId`)"
                )
            }
        }

        // #442: the free-text Amount field is gone (Notes covers it), so care_logs.amount is dropped and
        // existing values are discarded. Rebuilt rather than ALTER TABLE DROP COLUMN, which needs SQLite
        // 3.35 (Android 14+) while minSdk is 26. Nothing references care_logs, so the rebuild is FK-safe.
        @Suppress("MagicNumber")
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `care_logs_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`plantId` INTEGER NOT NULL, " +
                        "`careType` TEXT NOT NULL, " +
                        "`loggedAt` INTEGER NOT NULL, " +
                        "`notes` TEXT, " +
                        "`photoUri` TEXT, " +
                        "`wateringFeedback` TEXT, " +
                        "`fertilizerType` TEXT NOT NULL, " +
                        "`customReminderId` INTEGER, " +
                        "FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "INSERT INTO care_logs_new (id, plantId, careType, loggedAt, notes, photoUri, " +
                        "wateringFeedback, fertilizerType, customReminderId) " +
                        "SELECT id, plantId, careType, loggedAt, notes, photoUri, " +
                        "wateringFeedback, fertilizerType, customReminderId FROM care_logs"
                )
                db.execSQL("DROP TABLE care_logs")
                db.execSQL("ALTER TABLE care_logs_new RENAME TO care_logs")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_care_logs_plantId` ON `care_logs` (`plantId`)"
                )
            }
        }

        // #1019 (product ADR-0083): when the active reschedule was made, for Before you leave. Nullable with
        // no backfill: existing overrides read as "made on an earlier day".
        @Suppress("MagicNumber")
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN wateringDueDateOverrideMadeAt INTEGER")
            }
        }

        // #700 (product ADR-0084): per-plant seasonal strength (SeasonalAmplitude name). Nullable with
        // no backfill: null follows the global setting.
        @Suppress("MagicNumber")
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN wateringAmplitudeOverride TEXT")
            }
        }

        // #1079 (product ADR-0091): who waters during a trip. Existing trips were all planned around a sitter.
        @Suppress("MagicNumber")
        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE away_periods ADD COLUMN wateredBy TEXT NOT NULL DEFAULT 'SITTER'")
            }
        }

        // #1003: growing conditions (LightLevel/PotMaterial names, pot diameter in cm). Nullable with no
        // backfill: every existing plant reads as unset.
        @Suppress("MagicNumber")
        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN lightLevel TEXT")
                db.execSQL("ALTER TABLE plants ADD COLUMN potMaterial TEXT")
                db.execSQL("ALTER TABLE plants ADD COLUMN potDiameterCm INTEGER")
            }
        }

        fun getInstance(context: Context): PlantDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    PlantDatabase::class.java,
                    "yapt_database"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20,
                        MIGRATION_20_21,
                        MIGRATION_21_22,
                        MIGRATION_22_23,
                        MIGRATION_23_24,
                        MIGRATION_24_25
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
