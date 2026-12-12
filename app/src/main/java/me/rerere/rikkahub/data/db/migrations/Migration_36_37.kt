package me.rerere.rikkahub.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Scopes source URI uniqueness to a workspace while preserving a distinct global scope.
 * Existing sources are migrated using their nullable workspace_id.
 */
val Migration_36_37 = object : Migration(36, 37) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.beginTransaction()
        try {
            db.execSQL("ALTER TABLE knowledge_sources ADD COLUMN scope_key TEXT NOT NULL DEFAULT ''")
            db.execSQL("UPDATE knowledge_sources SET scope_key = COALESCE(workspace_id, '')")
            db.execSQL("DROP INDEX IF EXISTS index_knowledge_sources_source_uri")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_knowledge_sources_scope_key_source_uri " +
                    "ON knowledge_sources (scope_key, source_uri)"
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
