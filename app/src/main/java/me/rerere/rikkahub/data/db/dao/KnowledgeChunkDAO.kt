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

    @Query(
        """
        SELECT CASE
            WHEN COUNT(*) > 0 AND SUM(
                CASE
                    WHEN embedding_model_key = :modelKey
                        AND embedding IS NOT NULL
                        AND embedding_dimension BETWEEN 1 AND 2048
                        AND length(embedding) = embedding_dimension * 4
                    THEN 0
                    ELSE 1
                END
            ) = 0
            THEN 1
            ELSE 0
        END
        FROM knowledge_chunks
        WHERE source_id = :sourceId
        """
    )
    suspend fun hasCurrentEmbeddings(sourceId: String, modelKey: String): Boolean
}
