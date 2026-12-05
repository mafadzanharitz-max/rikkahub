package me.rerere.rikkahub.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.workspace.WorkspaceStorageArea
import me.rerere.workspace.WorkspaceFileEntry
import java.io.File
import java.util.concurrent.ConcurrentHashMap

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

    /** Deletes a workspace file and its Knowledge index under the same workspace mutex. */
    suspend fun deleteWorkspaceFile(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean
    ): Boolean

    /** Re-indexes a source while holding its conversation/workspace lifecycle mutex. */
    suspend fun reindexSource(source: KnowledgeSourceEntity): KnowledgeSourceEntity

    /**
     * Indexes a chat attachment with full validation.
     * Re-validates file existence and sha256 before publishing chunks.
     * Returns the sourceId (existing or newly created).
     */
    suspend fun indexChatAttachments(conversationId: String, attachmentUris: Collection<String>)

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
    private val workspaceRepository: WorkspaceRepository,
    private val knowledgeIngestionService: KnowledgeIngestionService,
    private val appScope: AppScope,
    private val context: Context,
) : KnowledgeLifecycleCoordinator {

    // Per-scope mutexes for serialized writes
    private val conversationMutexes = ConcurrentHashMap<String, Mutex>()
    private val workspaceMutexes = ConcurrentHashMap<String, Mutex>()

    // Startup barrier
    private val startupBarrier = CompletableDeferred<Boolean>()

    private fun conversationMutex(conversationId: String): Mutex =
        conversationMutexes.computeIfAbsent(conversationId) { Mutex() }

    private fun workspaceMutex(workspaceId: String): Mutex =
        workspaceMutexes.computeIfAbsent(workspaceId) { Mutex() }

    override suspend fun awaitStartupReconciliation(timeoutMs: Long): Boolean {
        return withContext(Dispatchers.IO) {
            kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                startupBarrier.await()
            } ?: false
        }
    }

    override fun signalStartupComplete(success: Boolean) {
        startupBarrier.complete(success)
    }

    override suspend fun deleteChatAttachment(fileId: Long): Int {
        // Get conversationId(s) from existing sources first
        val conversationIds = database.withTransaction {
            database.knowledgeSourceDao().getBySourceUri("chatfile://$fileId")
                .mapNotNull { it.scopeKey.removePrefix("conversation:").takeIf { it.isNotBlank() } }
                .distinct()
        }

        if (conversationIds.isEmpty()) {
            // No knowledge sources, but still delete managed_files row if exists
            return database.withTransaction {
                database.managedFileDao().deleteById(fileId)
            }
        }

        // Lock all involved conversations (deterministic order to avoid deadlock)
        val sortedIds = conversationIds.sorted()
        val locks = sortedIds.map { conversationMutex(it) }
        locks.forEach { it.lock() }
        try {
            return database.withTransaction {
                val sources = database.knowledgeSourceDao().getBySourceUri("chatfile://$fileId")
                var deleted = 0
                sources.forEach { source ->
                    knowledgeRepository.deleteFtsRowsForSource(source.id)
                    database.knowledgeChunkDao().deleteBySource(source.id)
                    database.knowledgeSourceDao().deleteById(source.id)
                    deleted++
                }
                // Also delete managed_files row (physical file already deleted by caller)
                database.managedFileDao().deleteById(fileId)
                deleted
            }
        } finally {
            locks.forEach { it.unlock() }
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
            deleteWorkspaceKnowledgePathLocked(workspaceId, area, path, recursive)
        }
    }

    override suspend fun deleteWorkspaceFile(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean
    ): Boolean {
        val mutex = workspaceMutex(workspaceId)
        return mutex.withLock {
            if (!workspaceRepository.deleteFile(workspaceId, area, path, recursive)) {
                return@withLock false
            }
            deleteWorkspaceKnowledgePathLocked(workspaceId, area, path, recursive)
            true
        }
    }

    private suspend fun deleteWorkspaceKnowledgePathLocked(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean
    ): Int = database.withTransaction {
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

    override suspend fun indexChatAttachments(conversationId: String, attachmentUris: Collection<String>) {
        if (conversationId.isBlank() || attachmentUris.isEmpty()) return
        for (uri in attachmentUris.distinct()) {
            try {
                val managedFile = filesManager.getManagedChatFile(Uri.parse(uri)) ?: continue
                indexChatAttachment(conversationId, managedFile)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("KnowledgeLifecycle", "Chat attachment indexing failed (${error.javaClass.simpleName})")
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

    override suspend fun reindexSource(source: KnowledgeSourceEntity): KnowledgeSourceEntity {
        val workspaceId = source.workspaceId
        if (workspaceId != null) {
            return workspaceMutex(workspaceId).withLock {
                knowledgeIngestionService.reindexWorkspaceSource(source)
            }
        }
        val conversationId = source.scopeKey
            .takeIf { it.startsWith("conversation:") }
            ?.removePrefix("conversation:")
            ?.takeIf { it.isNotBlank() }
            ?: error("This Knowledge source cannot be re-indexed from a local file")
        return conversationMutex(conversationId).withLock {
            knowledgeIngestionService.reindexChatSource(source)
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
        // Do not expose potentially stale indexes before managed-file sync and reconciliation finish.
        if (!awaitStartupReconciliation()) return emptyList()
        return knowledgeRepository.searchGuarded(query, workspaceId, limit, conversationId)
    }

    override suspend fun reconcile(): KnowledgeLifecycleCoordinator.ReconcileResult {
        return withContext(Dispatchers.IO) {
            val result = knowledgeRepository.reconcile(context)
            KnowledgeLifecycleCoordinator.ReconcileResult(
                result.cleanedSources,
                result.orphanedManagedFiles
            )
        }
    }
}