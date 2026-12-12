package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity

@Dao
interface KnowledgeSourceDAO {
    @Upsert
    suspend fun upsert(source: KnowledgeSourceEntity)

    @Query("SELECT * FROM knowledge_sources WHERE id = :id")
    suspend fun getById(id: String): KnowledgeSourceEntity?

    @Query("SELECT * FROM knowledge_sources WHERE source_uri = :sourceUri AND scope_key = :scopeKey")
    suspend fun getByUri(sourceUri: String, scopeKey: String): KnowledgeSourceEntity?

    @Query("SELECT * FROM knowledge_sources WHERE source_uri = :sourceUri")
    suspend fun getBySourceUri(sourceUri: String): List<KnowledgeSourceEntity>

    @Query("SELECT source_uri FROM knowledge_sources WHERE source_uri LIKE 'manual://%'")
    suspend fun getManualSourceUris(): List<String>

    @Query("SELECT * FROM knowledge_sources ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<KnowledgeSourceEntity>>

    @Query("SELECT * FROM knowledge_sources WHERE status = 'INDEXED' ORDER BY updated_at ASC")
    suspend fun getIndexedSources(): List<KnowledgeSourceEntity>

    @Query("SELECT * FROM knowledge_sources WHERE workspace_id = :workspaceId")
    suspend fun getByWorkspace(workspaceId: String): List<KnowledgeSourceEntity>

    @Query("DELETE FROM knowledge_sources WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String): Int

    @Query("DELETE FROM knowledge_sources WHERE id = :id")
    suspend fun deleteById(id: String): Int

    /**
     * Returns INDEXED chat sources (source_uri like 'chatfile://%') where the
     * corresponding managed_files row no longer exists.
     */
    @Query("""
        SELECT * FROM knowledge_sources
        WHERE status = 'INDEXED'
          AND source_uri LIKE 'chatfile://%'
          AND NOT EXISTS (
              SELECT 1 FROM managed_files mf
              WHERE mf.id = CAST(REPLACE(source_uri, 'chatfile://', '') AS INTEGER)
          )
    """)
    suspend fun getOrphanedChatSources(): List<KnowledgeSourceEntity>

    /**
     * Returns INDEXED workspace sources where the workspace no longer exists.
     */
    @Query("""
        SELECT * FROM knowledge_sources
        WHERE status = 'INDEXED'
          AND workspace_id IS NOT NULL
          AND NOT EXISTS (
              SELECT 1 FROM workspaces w WHERE w.id = workspace_id
          )
    """)
    suspend fun getOrphanedWorkspaceSources(): List<KnowledgeSourceEntity>
}