package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_35_36"

val Migration_35_36 = object : Migration(35, 36) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 35 to 36 (knowledge index)")
        DatabaseMigrationTracker.onMigrationStart(35, 36)
        db.beginTransaction()
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS knowledge_sources (
                    id TEXT NOT NULL PRIMARY KEY,
                    source_uri TEXT NOT NULL,
                    workspace_id TEXT,
                    display_name TEXT NOT NULL,
                    mime_type TEXT NOT NULL,
                    size_bytes INTEGER NOT NULL,
                    content_sha256 TEXT NOT NULL,
                    status TEXT NOT NULL,
                    indexed_at INTEGER,
                    error_message TEXT,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_knowledge_sources_source_uri ON knowledge_sources (source_uri)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_sources_workspace_id ON knowledge_sources (workspace_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_sources_status ON knowledge_sources (status)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS knowledge_chunks (
                    id TEXT NOT NULL PRIMARY KEY,
                    source_id TEXT NOT NULL,
                    ordinal INTEGER NOT NULL,
                    content TEXT NOT NULL,
                    char_start INTEGER NOT NULL,
                    char_end INTEGER NOT NULL,
                    page_number INTEGER,
                    token_estimate INTEGER NOT NULL,
                    FOREIGN KEY(source_id) REFERENCES knowledge_sources(id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_chunks_source_id ON knowledge_chunks (source_id)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_knowledge_chunks_source_id_ordinal ON knowledge_chunks (source_id, ordinal)")
            db.setTransactionSuccessful()
            Log.i(TAG, "migrate: migrate from 35 to 36 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
