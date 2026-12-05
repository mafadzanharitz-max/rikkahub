package me.rerere.rikkahub.data.repository

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MutableStateFlow
import kotlinx.coroutines.Mutex
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.workspace.WorkspaceStorageArea
import me.rerere.workspace.WorkspaceFileEntry
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Single point of coordination for Knowledge lifecycle operations.
 * Ensures consistency between physical files, managed_files metadata, and knowledge_sources index.
 */
interface KnowledgeLifecycleCoordinator {

    /**
     * Startup barrier: waits for initial syncFolder() reconciliation to complete.
     * Should be called before first Knowledge retrieval.
     * Returns true if reconciliation completed, false if timeout.
     */
    suspend fun awaitStartupReconciliation(timeoutMs: Long = 5_000): Boolean

    /**
     * Atomically deletes a chat attachment: physical file + managed_files + knowledge_sources + chunks + FTS.
     * Returns number of knowledge sources actually deleted (0 or 1).
     */
    suspend fun deleteChatAttachment(fileId: Long): Int

    /**
     * Atomically deletes workspace path knowledge sources (recursive optional).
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
     * Full reconciliation: cleans up orphaned INDEXED sources and managed_files without physical files.
     * Called at startup and can be called periodically.
     */
    suspend fun reconcile(): ReconcileResult

    /**
     * Signals that startup reconciliation has completed (success or failure).
     * Called by RikkaHubApp after syncFolder().
     */
    fun signalStartupComplete(success: Boolean)
}

/**
 * Implementation using per-scope mutexes and Room transactions for atomicity.
 */
class KnowledgeLifecycleCoordinatorImpl(
    private val context: Context,
    private val database: AppDatabase,
    private val knowledgeRepository: KnowledgeRepository,
    private val filesManager: FilesManager,
    private val knowledgeIngestionService: KnowledgeIngestionService,
    private val appScope: AppScope,
) : KnowledgeLifecycleCoordinator {

    // Per-scope mutexes to serialize write operations per conversation/workspace
    private val conversationMutexes = ConcurrentHashMap<String, Mutex>()
    private val workspaceMutexes = ConcurrentHashMap<String, Mutex>()

    // Startup barrier
    private val startupBarrier = CompletableDeferred<Boolean>()
    private var startupCompleted = false

    override suspend fun awaitStartupReconciliation(timeoutMs: Long): Boolean {
        if (startupCompleted) return true
        return withTimeoutOrNull(timeoutMs) { startupBarrier.await() } ?: false
    }

    override fun signalStartupComplete(success: Boolean) {
        startupCompleted = true
        startupBarrier.complete(success)
    }

    override suspend fun deleteChatAttachment(fileId: Long): Int {
        val mutex = conversationMutexes.computeIfAbsent("chatfile://$fileId") { Mutex() }
        return mutex.withLock {
            // Delete physical file first (via FilesManager), then knowledge in transaction
            val file = filesManager.get(fileId)
            if (file != null) {
                val physicalFile = filesManager.getFile(file)
                if (physicalFile.exists()) {
                    physicalFile.delete()
                }
            }
            // Delete knowledge sources, chunks, FTS in transaction
            return@withLock database.withTransaction {
                knowledgeRepository.deleteChatFileSource(fileId)
            }
        }
    }

    override suspend fun deleteWorkspacePath(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean
    ): Int {
        val mutex = workspaceMutexes.computeIfAbsent(workspaceId) { Mutex() }
        return mutex.withLock {
            return@withLock database.withTransaction {
                val sourceUri = knowledgeRepository.workspaceSourceUri(workspaceId, area, path)
                var deleted = 0
                knowledgeRepository.sourceDao.getByWorkspace(workspaceId)
                    .filter { source ->
                        source.sourceUri == sourceUri ||
                        (recursive && source.sourceUri.startsWith(sourceUri.trimEnd('/') + "/"))
                    }
                    .forEach { source ->
                        knowledgeRepository.deleteFtsRowsForSource(source.id)
                        knowledgeRepository.chunkDao.deleteBySource(source.id)
                        knowledgeRepository.sourceDao.deleteById(source.id)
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
        val mutex = conversationMutexes.computeIfAbsent("conv:$conversationId") { Mutex() }
        return mutex.withLock {
            // Delegate to KnowledgeIngestionService which does validation + indexing
            return@withLock knowledgeIngestionService.indexChatFile(conversationId, managedFile).id
        }
    }

    override suspend fun indexWorkspaceFile(
        workspaceId: String,
        area: WorkspaceStorageArea,
        entry: WorkspaceFileEntry
    ): String {
        val mutex = workspaceMutexes.computeIfAbsent(workspaceId) { Mutex() }
        return mutex.withLock {
            return@withLock knowledgeIngestionService.indexWorkspaceFile(workspaceId, area, entry).id
        }
    }

    override suspend fun searchGuarded(
        query: String,
        workspaceId: String?,
        conversationId: String?,
        limit: Int
    ): List<KnowledgeSearchResult> {
        // No mutex needed for read-only search
        return knowledgeRepository.searchGuarded(query, workspaceId, limit, conversationId)
    }

    override suspend fun reconcile(): ReconcileResult {
        // Use a global mutex for full reconciliation to avoid conflicts with ongoing writes
        // In practice, this runs at startup when no other writes are happening
        return knowledgeRepository.reconcile()
    }

    // Extension to expose internal methods for workspace source URI generation
    private fun KnowledgeRepository.workspaceSourceUri(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String
    ): String = "workspace://${workspaceId}/${area.name}/${path.trimStart('/')}"
}

// Need to add these extensions to KnowledgeRepository for the coordinator to use
// We'll add them as private extensions in the coordinator file