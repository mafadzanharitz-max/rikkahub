package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import me.rerere.rikkahub.data.db.entity.KnowledgeChunkEntity

@Dao
interface KnowledgeChunkDAO {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(chunks: List<KnowledgeChunkEntity>)

    @Query("SELECT * FROM knowledge_chunks WHERE source_id = :sourceId ORDER BY ordinal")
    suspend fun getBySource(sourceId: String): List<KnowledgeChunkEntity>

    @Query("DELETE FROM knowledge_chunks WHERE source_id = :sourceId")
    suspend fun deleteBySource(sourceId: String): Int

    @Query("SELECT COUNT(*) FROM knowledge_chunks WHERE source_id = :sourceId")
    suspend fun countBySource(sourceId: String): Int
}
