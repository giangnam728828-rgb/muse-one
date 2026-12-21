package com.giangnam728828.museone.coredata.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MuseDatabaseSchemaTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MuseDatabase::class.java,
    )

    @Test
    fun v1Schema_createsDatabaseMatchingExportedSchema() {
        val db = migrationHelper.createDatabase(TEST_DATABASE_NAME, 1)
        try {
            assertEquals(1, db.version)

            db.query("PRAGMA user_version").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }

            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'favorite_tracks'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }

            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_favorite_tracks_source_identity'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }

            db.query(
                "PRAGMA index_list('favorite_tracks')",
            ).use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                val uniqueIndex = cursor.getColumnIndex("unique")
                var foundUnique = false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex) == "index_favorite_tracks_source_identity" &&
                        cursor.getInt(uniqueIndex) == 1
                    ) {
                        foundUnique = true
                    }
                }
                assertTrue(foundUnique)
            }
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DATABASE_NAME = "muse-schema-v1-test.db"
    }
}
