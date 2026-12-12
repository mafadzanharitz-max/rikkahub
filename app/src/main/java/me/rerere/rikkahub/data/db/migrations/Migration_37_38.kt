package me.rerere.rikkahub.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds optional remote embeddings while preserving existing text chunks and FTS rows. */
val Migration_37_38 = object : Migration(37, 38) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.beginTransaction()
        try {
            db.execSQL("ALTER TABLE knowledge_chunks ADD COLUMN embedding BLOB")
            db.execSQL("ALTER TABLE knowledge_chunks ADD COLUMN embedding_model_key TEXT")
            db.execSQL("ALTER TABLE knowledge_chunks ADD COLUMN embedding_dimension INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_chunks_embedding_model_key ON knowledge_chunks (embedding_model_key)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
