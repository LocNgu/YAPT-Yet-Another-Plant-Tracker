package com.yapt.planttracker.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest23To24 {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PlantDatabase::class.java)

    @Test
    fun `database version is 24`() {
        assertEquals(24, PlantDatabase.DB_VERSION)
    }

    @Test
    fun `existing trips are sitter trips and keep their values`() {
        helper.createDatabase(TEST_DB, 23).use { db ->
            db.execSQL(
                "INSERT INTO away_periods (id, firstDay, lastDay, visitEveryDays, createdAt) " +
                    "VALUES (1, 20000, 20010, 7, 5), (2, 20100, 20110, NULL, 6)"
            )
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 24, true, PlantDatabase.MIGRATION_23_24)

        db.query("SELECT firstDay, lastDay, visitEveryDays, createdAt, wateredBy FROM away_periods ORDER BY id").use {
            assertTrue(it.moveToFirst())
            assertEquals(20000L, it.getLong(0))
            assertEquals(20010L, it.getLong(1))
            assertEquals(7, it.getInt(2))
            assertEquals(5L, it.getLong(3))
            assertEquals("SITTER", it.getString(4))
            assertTrue(it.moveToNext())
            assertTrue(it.isNull(2))
            assertEquals("SITTER", it.getString(4))
        }
        db.close()
    }

    companion object {
        private const val TEST_DB = "migration-23-24"
    }
}
