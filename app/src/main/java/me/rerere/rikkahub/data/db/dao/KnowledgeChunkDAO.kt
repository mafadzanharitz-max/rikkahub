package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import me.rerere.rikkahub.data.db.entity.KnowledgeChunkEntity

data class KnowledgeEmbeddingInput(
    val id: String,
    val sourceId: String,
    val ordinal: Int,
    val content: String,
)

data class KnowledgeEmbeddingUpdate(
    val chunkId: String,
    val sourceId: String,
    val embedding: ByteArray,
    val modelKey: String,
    val dimension: Int,
)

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

    @Query("""
        SELECT id, source_id AS sourceId, ordinal, content
        FROM knowledge_chunks
        WHERE source_id = :sourceId
          AND (
            embedding_model_key IS NOT :modelKey
            OR embedding IS NULL
            OR embedding_dimension NOT BETWEEN 1 AND 2048
            OR length(embedding) != embedding_dimension * 4
          )
        ORDER BY ordinal
        LIMIT :limit
    """)
    suspend fun getEmbeddingInputs(sourceId: String, modelKey: String, limit: Int): List<KnowledgeEmbeddingInput>

    @Query("""
        SELECT COUNT(*) FROM knowledge_chunks
        WHERE source_id = :sourceId
          AND (
            embedding_model_key IS NOT :modelKey
            OR embedding IS NULL
            OR embedding_dimension NOT BETWEEN 1 AND 2048
            OR length(embedding) != embedding_dimension * 4
          )
    """)
    suspend fun countStaleEmbeddings(sourceId: String, modelKey: String): Int

    @Query("""
        UPDATE knowledge_chunks
        SET embedding = :embedding,
            embedding_model_key = :modelKey,
            embedding_dimension = :dimension
        WHERE id = :chunkId AND source_id = :sourceId
    """)
    suspend fun updateEmbedding(
        chunkId: String,
        sourceId: String,
        embedding: ByteArray,
        modelKey: String,
        dimension: Int,
    ): Int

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
