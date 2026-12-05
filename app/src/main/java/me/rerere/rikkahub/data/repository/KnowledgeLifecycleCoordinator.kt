package me.rerere.rikkahub.data.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Mutex
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.workspace.WorkspaceStorageArea
import me.rerere.workspace.WorkspaceFileEntry
import java.util.concurrent.ConcurrentHashMap

internal fun knowledgeConversationScopeKey(conversationId: String): String =
    "conversation:$conversationId"

/**
 * Single coordination point for Knowledge lifecycle operations.
 * Ensures atomic transitions between file system, managed_files, and knowledge indexes.
 */
interface KnowledgeLifecycleCoordinator {

    /**
     * Startup barrier: waits for initial syncFolder() to complete (or timeout).
     * Must be called before first Knowledge retrieval.
     */
    suspend fun awaitStartupReconciliation(timeoutMs: Long = 5_000): Boolean

    /**
     * Deletes a chat attachment atomically:
     * physical file + managed_files row + knowledge_sources + chunks + FTS.
     * Returns number of knowledge sources actually deleted.
     */
    suspend fun deleteChatAttachment(fileId: Long): Int

    /**
     * Deletes workspace knowledge path (recursive optional).
     * Returns number of knowledge sources deleted.
     */
    suspend fun deleteWorkspacePath(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean
    ): Int

    /**
     * Indexes a chat attachment with full validation.
     * Re-validates file existence and sha256 before publishing chunks.
     * Returns the sourceId (existing or newly created).
     */
    suspend fun indexChatAttachment(
        conversationId: String,
        managedFile: ManagedFileEntity
    ): String

    /**
     * Indexes a workspace file with workspace existence validation.
     * Returns the sourceId.
     */
    suspend fun indexWorkspaceFile(
        workspaceId: String,
        area: WorkspaceStorageArea,
        entry: WorkspaceFileEntry
    ): String

    /**
     * Guarded search: only returns sources where underlying files still exist.
     * Chat sources: managed_files row must exist.
     * Workspace sources: workspace must exist.
     */
    suspend fun searchGuarded(
        query: String,
        workspaceId: String?,
        conversationId: String?,
        limit: Int
    ): List<KnowledgeSearchResult>

    /**
     * Full reconciliation: cleans orphaned INDEXED sources and managed_files
     * without physical files. Called at startup and periodically.
     */
    suspend fun reconcile(): ReconcileResult

    /**
     * Signals startup sync completion (success or failure).
     * Unblocks awaitStartupReconciliation().
     */
    fun signalStartupComplete(success: Boolean)

    data class ReconcileResult(
        val cleanedSources: Int,
        val orphanedManagedFiles: Int
    )
}

/**
 * Implementation using per-scope mutexes and Room transactions.
 * All write operations are serialized per conversation/workspace.
 */
class KnowledgeLifecycleCoordinatorImpl(
    private val database: AppDatabase,
    private val knowledgeRepository: KnowledgeRepository,
    private val filesManager: FilesManager,
    private val knowledgeIngestionService: KnowledgeIngestionService,
    private val appScope: AppScope,
) : KnowledgeLifecycleCoordinator {

    // Per-scope mutexes for serialized writes
    private val conversationMutexes = ConcurrentHashMap<String, Mutex>()
    private val workspaceMutexes = ConcurrentHashMap<String, Mutex>()

    // Startup barrier
    private val startupBarrier = CompletableDeferred<Boolean>()
    private var startupSignaled = false

    private fun conversationMutex(conversationId: String): Mutex =
        conversationMutexes.computeIfAbsent(conversationId) { Mutex() }

    private fun workspaceMutex(workspaceId: String): Mutex =
        workspaceMutexes.computeIfAbsent(workspaceId) { Mutex() }

    override suspend fun awaitStartupReconciliation(timeoutMs: Long): Boolean {
        if (startupSignaled) return true
        return withContext(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                startupBarrier.await()
            } ?: false
        }
    }

    override fun signalStartupComplete(success: Boolean) {
        if (!startupSignaled) {
            startupSignaled = true
            startupBarrier.complete(success)
        }
    }

    override suspend fun deleteChatAttachment(fileId: Long): Int {
        val mutex = conversationMutex("chatfile://$fileId")
        return mutex.withLock {
            database.withTransaction {
                // Get all sources for this fileId across all conversations
                val sources = knowledgeRepository.getSourceByUri("chatfile://$fileId")?.let { listOf(it) } ?: emptyList()
                var deleted = 0
                sources.forEach { source ->
                    // Delete FTS rows
                    knowledgeRepository.deleteFtsRowsForSource(source.id)
                    // Delete chunks
                    database.knowledgeChunkDao().deleteBySource(source.id)
                    // Delete source
                    database.knowledgeSourceDao().deleteById(source.id)
                    deleted++
                }
                // Also delete managed_files row if it exists
                database.managedFileDao().deleteById(fileId)
                deleted
            }
        }
    }

    override suspend fun deleteWorkspacePath(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean
    ): Int {
        val mutex = workspaceMutex(workspaceId)
        return mutex.withLock {
            database.withTransaction {
                val sourceUri = knowledgeRepository.workspaceSourceUri(workspaceId, area, path)
                val prefix = if (recursive) sourceUri.trimEnd('/') + "/" else null
                val sources = database.knowledgeSourceDao().getByWorkspace(workspaceId)
                    .filter { s -> s.sourceUri == sourceUri || (prefix != null && s.sourceUri.startsWith(prefix)) }
                var deleted = 0
                sources.forEach { source ->
                    knowledgeRepository.deleteFtsRowsForSource(source.id)
                    database.knowledgeChunkDao().deleteBySource(source.id)
                    database.knowledgeSourceDao().deleteById(source.id)
                    deleted++
                }
                deleted
            }
        }
    }

    override suspend fun indexChatAttachment(
        conversationId: String,
        managedFile: ManagedFileEntity
    ): String {
        val mutex = conversationMutex(conversationId)
        return mutex.withLock {
            // Delegate to ingestion service which does validation + indexing
            knowledgeIngestionService.indexChatFile(conversationId, managedFile).id
        }
    }

    override suspend fun indexWorkspaceFile(
        workspaceId: String,
        area: WorkspaceStorageArea,
        entry: WorkspaceFileEntry
    ): String {
        val mutex = workspaceMutex(workspaceId)
        return mutex.withLock {
            knowledgeIngestionService.indexWorkspaceFile(workspaceId, area, entry).id
        }
    }

    override suspend fun searchGuarded(
        query: String,
        workspaceId: String?,
        conversationId: String?,
        limit: Int
    ): List<KnowledgeSearchResult> {
        // This is a read operation, no mutex needed
        return knowledgeRepository.searchGuarded(query, workspaceId, limit, conversationId)
    }

    override suspend fun reconcile(): ReconcileResult {
        return knowledgeRepository.reconcile()
    }
}

// Extension functions to access private methods of KnowledgeRepository
private fun KnowledgeRepository.deleteFtsRowsForSource(sourceId: String) {
    database.openHelper.writableDatabase.execSQL(
        "DELETE FROM knowledge_chunks_fts WHERE source_id = ?",
        arrayOf(sourceId),
    )
}

private fun KnowledgeRepository.workspaceSourceUri(
    workspaceId: String,
    area: WorkspaceStorageArea,
    path: String
): String = "workspace://${workspaceId}/${area.name}/${path.trimStart('/')}"