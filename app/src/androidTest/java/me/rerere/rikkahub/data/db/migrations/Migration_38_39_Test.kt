package me.rerere.rikkahub.data.db.migrations

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import me.rerere.rikkahub.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration_38_39_Test {
    private val testDb = "migration-38-39-full-chain-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        RequerySQLiteOpenHelperFactory(),
    )

    @Test
    fun migratesCheckedInSchema34Through39AndPreservesExistingData() {
        // Keep the same database handle through fixture setup and migration.
        // Calling createDatabase again for the same name recreates the fixture
        // and discards the legacy row inserted below.
        val db = helper.createDatabase(testDb, 34)
        db.execSQL(
            "INSERT INTO ConversationEntity " +
                "(id, assistant_id, title, nodes, create_at, update_at) " +
                "VALUES ('legacy-conversation', 'legacy-assistant', 'Legacy', '[]', 100, 100)"
        )

        // The repository intentionally keeps the schema-34 fixture but does not
        // check in generated schemas 35-39. Apply the production migration chain
        // directly so this test validates the resulting data and workflow schema
        // without requiring a missing Room 39 JSON asset.
        Migration_34_35.migrate(db)
        Migration_35_36.migrate(db)
        Migration_36_37.migrate(db)
        Migration_37_38.migrate(db)
        Migration_38_39.migrate(db)

        db.query("SELECT title FROM ConversationEntity WHERE id = 'legacy-conversation'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Legacy", cursor.getString(0))
        }

        val expectedTables = listOf(
            "workflow_definition",
            "workflow_run",
            "workflow_step_execution",
            "workflow_step_attempt",
            "workflow_approval",
            "workflow_event",
        )
        val actualTables = db.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name LIKE 'workflow_%' ORDER BY name"
        ).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        assertEquals(expectedTables.sorted(), actualTables)

        db.execSQL(
            "INSERT INTO workflow_definition " +
                "(workflow_id, version, name, description, definition_json, created_at) " +
                "VALUES ('wf', 1, 'Test', '', '{}', 100)"
        )
        db.execSQL(
            "INSERT INTO workflow_run " +
                "(id, workflow_id, definition_version, goal, status, created_at, updated_at) " +
                "VALUES ('run', 'wf', 1, 'goal', 'PLANNED', 100, 100)"
        )
        db.execSQL(
            "INSERT INTO workflow_step_execution " +
                "(id, run_id, step_key, step_index, status, input_json, output_json, error, created_at, updated_at) " +
                "VALUES ('step', 'run', 'first', 0, 'PENDING', NULL, NULL, NULL, 100, 100)"
        )
        db.execSQL(
            "INSERT INTO workflow_step_attempt " +
                "(id, step_execution_id, attempt_number, status, input_json, output_json, error, outcome_unknown, started_at, finished_at) " +
                "VALUES ('attempt', 'step', 1, 'PENDING', NULL, NULL, NULL, 0, 100, NULL)"
        )
        db.execSQL(
            "INSERT INTO workflow_approval " +
                "(id, run_id, step_execution_id, attempt_id, parameter_digest, status, requested_at, decided_at, decided_by, decision_payload) " +
                "VALUES ('approval', 'run', 'step', 'attempt', 'sha256:digest', 'PENDING', 100, NULL, NULL, NULL)"
        )
        db.execSQL(
            "INSERT INTO workflow_event " +
                "(run_id, step_execution_id, attempt_id, event_type, from_status, to_status, payload_json, created_at) " +
                "VALUES ('run', 'step', 'attempt', 'CREATED', NULL, 'PENDING', '{}', 100)"
        )

        val counts = expectedTables.associateWith { table ->
            db.query("SELECT COUNT(*) FROM $table").use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }
        }
        assertEquals(mapOf(
            "workflow_definition" to 1,
            "workflow_run" to 1,
            "workflow_step_execution" to 1,
            "workflow_step_attempt" to 1,
            "workflow_approval" to 1,
            "workflow_event" to 1,
        ), counts)

        val integrity = db.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getString(0)
        }
        assertEquals("ok", integrity)
        val foreignKeyViolations = db.query("PRAGMA foreign_key_check").use { cursor ->
            var count = 0
            while (cursor.moveToNext()) count++
            count
        }
        assertEquals(0, foreignKeyViolations)
        db.close()
    }
}
