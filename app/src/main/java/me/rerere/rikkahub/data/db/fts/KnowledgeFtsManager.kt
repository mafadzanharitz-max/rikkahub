package me.rerere.rikkahub.data.db.fts

import androidx.sqlite.db.SupportSQLiteDatabase

internal fun createKnowledgeFtsTables(db: SupportSQLiteDatabase) {
    db.execSQL(
        """
        CREATE VIRTUAL TABLE IF NOT EXISTS knowledge_chunks_fts USING fts5(
            content,
            chunk_id UNINDEXED,
            source_id UNINDEXED,
            tokenize = 'simple'
        )
        """.trimIndent()
    )
}
