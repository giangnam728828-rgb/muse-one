package com.giangnam728828.museone.coredata.local

import android.database.sqlite.SQLiteConstraintException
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

    @Test
    fun migrationV1ToV2_preservesOldFavoritesAndAddsLocalAudioSchema() {
        val v1 = migrationHelper.createDatabase(TEST_MIGRATION_DATABASE_NAME, 1)
        v1.execSQL(
            """
            INSERT INTO favorite_tracks
                (sourceType, sourceNamespace, sourceItemId, title, artist, album, durationMs, artworkUri, favoritedAtEpochMs)
            VALUES
                ('LOCAL', 'local', 'legacy-local-1', 'Legacy Local', 'MUSE', 'Emerald', 180000, NULL, 1000)
            """.trimIndent(),
        )
        v1.execSQL(
            """
            INSERT INTO favorite_tracks
                (sourceType, sourceNamespace, sourceItemId, title, artist, album, durationMs, artworkUri, favoritedAtEpochMs)
            VALUES
                ('PROVIDER', 'provider-a', 'track-001', 'Legacy Provider', 'MUSE', NULL, NULL, 'content://muse/art/1', 2000)
            """.trimIndent(),
        )
        v1.close()

        val migrated = migrationHelper.runMigrationsAndValidate(TEST_MIGRATION_DATABASE_NAME, 2, true)
        try {
            assertEquals(2, migrated.version)

            migrated.query(
                """
                SELECT id, sourceType, sourceNamespace, sourceItemId, title, artist, album,
                       durationMs, artworkUri, favoritedAtEpochMs, audioId
                FROM favorite_tracks
                ORDER BY id ASC
                """.trimIndent(),
            ).use { cursor ->
                assertEquals(2, cursor.count)

                assertTrue(cursor.moveToFirst())
                assertEquals("LOCAL", cursor.getString(cursor.getColumnIndexOrThrow("sourceType")))
                assertEquals("local", cursor.getString(cursor.getColumnIndexOrThrow("sourceNamespace")))
                assertEquals("legacy-local-1", cursor.getString(cursor.getColumnIndexOrThrow("sourceItemId")))
                assertEquals("Legacy Local", cursor.getString(cursor.getColumnIndexOrThrow("title")))
                assertEquals("MUSE", cursor.getString(cursor.getColumnIndexOrThrow("artist")))
                assertEquals("Emerald", cursor.getString(cursor.getColumnIndexOrThrow("album")))
                assertEquals(180_000L, cursor.getLong(cursor.getColumnIndexOrThrow("durationMs")))
                assertEquals(1000L, cursor.getLong(cursor.getColumnIndexOrThrow("favoritedAtEpochMs")))
                assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("audioId")))

                assertTrue(cursor.moveToNext())
                assertEquals("PROVIDER", cursor.getString(cursor.getColumnIndexOrThrow("sourceType")))
                assertEquals("provider-a", cursor.getString(cursor.getColumnIndexOrThrow("sourceNamespace")))
                assertEquals("track-001", cursor.getString(cursor.getColumnIndexOrThrow("sourceItemId")))
                assertEquals("content://muse/art/1", cursor.getString(cursor.getColumnIndexOrThrow("artworkUri")))
                assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("audioId")))
            }

            migrated.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'local_audio_files'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
            migrated.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_local_audio_files_sort'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
            migrated.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_favorite_tracks_audio_id'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
            migrated.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_favorite_tracks_source_identity'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }

            val audioColumns = mutableSetOf<String>()
            migrated.query("PRAGMA table_info('local_audio_files')").use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) {
                    audioColumns += cursor.getString(nameIndex)
                }
            }
            assertEquals(
                setOf(
                    "audioId",
                    "contentUri",
                    "displayName",
                    "mimeType",
                    "durationMs",
                    "titleFallback",
                    "importedAtEpochMs",
                ),
                audioColumns,
            )

            migrated.query("PRAGMA foreign_key_list('favorite_tracks')").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(
                    "local_audio_files",
                    cursor.getString(cursor.getColumnIndexOrThrow("table")),
                )
                assertEquals("audioId", cursor.getString(cursor.getColumnIndexOrThrow("from")))
                assertEquals("audioId", cursor.getString(cursor.getColumnIndexOrThrow("to")))
                assertEquals("SET NULL", cursor.getString(cursor.getColumnIndexOrThrow("on_delete")))
            }

            migrated.execSQL(
                """
                INSERT INTO local_audio_files
                    (audioId, contentUri, displayName, mimeType, durationMs, titleFallback, importedAtEpochMs)
                VALUES
                    ('audio-1', 'content://muse/audio/1', 'a.flac', 'audio/flac', 1000, 'A', 10)
                """.trimIndent(),
            )
            migrated.query("SELECT COUNT(*) FROM local_audio_files WHERE audioId = 'audio-1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            migrated.execSQL("DELETE FROM local_audio_files WHERE audioId = 'audio-1'")
        } finally {
            migrated.close()
        }
    }

    @Test
    fun v2Schema_createDatabaseMatchesExportedSchema() {
        val db = migrationHelper.createDatabase(TEST_V2_DATABASE_NAME, 2)
        try {
            assertEquals(2, db.version)
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'local_audio_files'",
            ).use { cursor -> assertTrue(cursor.moveToFirst()) }
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'favorite_tracks'",
            ).use { cursor -> assertTrue(cursor.moveToFirst()) }

            var foreignKeyFound = false
            db.query("PRAGMA foreign_key_list('favorite_tracks')").use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(cursor.getColumnIndexOrThrow("table")) == "local_audio_files" &&
                        cursor.getString(cursor.getColumnIndexOrThrow("from")) == "audioId" &&
                        cursor.getString(cursor.getColumnIndexOrThrow("on_delete")) == "SET NULL"
                    ) {
                        foreignKeyFound = true
                    }
                }
            }
            assertTrue(foreignKeyFound)
        } finally {
            db.close()
        }
    }

    @Test
    fun v2Schema_rejectsFavoriteLinkedToMissingAudioFile() {
        val db = migrationHelper.createDatabase(TEST_FK_DATABASE_NAME, 2)
        try {
            var constraintFailed = false
            try {
                db.execSQL(
                    """
                    INSERT INTO favorite_tracks
                        (sourceType, sourceNamespace, sourceItemId, title, artist, favoritedAtEpochMs, audioId)
                    VALUES
                        ('LOCAL', 'local', 'fk-missing', 'Broken', 'MUSE', 1, 'missing-audio')
                    """.trimIndent(),
                )
            } catch (_: SQLiteConstraintException) {
                constraintFailed = true
            }
            assertTrue(constraintFailed)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DATABASE_NAME = "muse-schema-v1-test.db"
        const val TEST_MIGRATION_DATABASE_NAME = "muse-schema-migration-1-2-test.db"
        const val TEST_V2_DATABASE_NAME = "muse-schema-v2-test.db"
        const val TEST_FK_DATABASE_NAME = "muse-schema-v2-fk-test.db"
    }
}
