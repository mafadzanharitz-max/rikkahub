package me.rerere.rikkahub.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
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
     * Deletes a Chat attachment through the shared lifecycle lock.
     * Filesystem deletion and Room cleanup cannot share one transaction; startup reconciliation
     * repairs interrupted cleanup if the process stops between those operations.
     * Returns the number of Knowledge sources actually deleted.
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
    private val knowledgeFileLifecycle: KnowledgeFileLifecycle,
    private val lifecycleLocks: KnowledgeLifecycleLockRegistry,
    private val workspaceRepository: WorkspaceRepository,
    private val knowledgeIngestionService: KnowledgeIngestionService,
    private val appScope: AppScope,
    private val context: Context,
) : KnowledgeLifecycleCoordinator {

    // Shared lock registry serializes indexing and deletion across entry points.
    private val startupBarrier = CompletableDeferred<Boolean>()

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

    override suspend fun deleteChatAttachment(fileId: Long): Int =
        knowledgeFileLifecycle.deleteChatAttachment(fileId)

    override suspend fun deleteWorkspacePath(
        workspaceId: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean
    ): Int {
        val mutex = lifecycleLocks.workspaceMutex(workspaceId)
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
        val mutex = lifecycleLocks.workspaceMutex(workspaceId)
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
        val mutex = lifecycleLocks.conversationMutex(conversationId)
        return lifecycleLocks.fileMutex(managedFile.id).withLock {
            mutex.withLock {
                knowledgeIngestionService.indexChatFile(conversationId, managedFile).id
            }
        }
    }

    override suspend fun reindexSource(source: KnowledgeSourceEntity): KnowledgeSourceEntity {
        val workspaceId = source.workspaceId
        if (workspaceId != null) {
            return lifecycleLocks.workspaceMutex(workspaceId).withLock {
                knowledgeIngestionService.reindexWorkspaceSource(source)
            }
        }
        if (source.sourceUri.startsWith("manual://")) {
            return knowledgeIngestionService.reindexManualSource(source)
        }
        if (source.sourceUri.startsWith("content://")) {
            return knowledgeIngestionService.reindexImportedDocument(source)
        }
        if (source.sourceUri.startsWith("https://") || source.sourceUri.startsWith("github://")) {
            return knowledgeIngestionService.reindexRemoteSource(source)
        }
        val conversationId = source.scopeKey
            .takeIf { it.startsWith("conversation:") }
            ?.removePrefix("conversation:")
            ?.takeIf { it.isNotBlank() }
            ?: error("This Knowledge source cannot be re-indexed from a local file")
        return lifecycleLocks.conversationMutex(conversationId).withLock {
            knowledgeIngestionService.reindexChatSource(source)
        }
    }

    override suspend fun indexWorkspaceFile(
        workspaceId: String,
        area: WorkspaceStorageArea,
        entry: WorkspaceFileEntry
    ): String {
        val mutex = lifecycleLocks.workspaceMutex(workspaceId)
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