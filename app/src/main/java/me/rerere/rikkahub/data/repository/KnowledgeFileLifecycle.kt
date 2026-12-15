package me.rerere.rikkahub.data.repository
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.files.FileFolders
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
class KnowledgeLifecycleLockRegistry {
    private val fileLocks = ConcurrentHashMap<Long, Mutex>()
    private val conversationLocks = ConcurrentHashMap<String, Mutex>()
    private val workspaceLocks = ConcurrentHashMap<String, Mutex>()
    fun fileMutex(id: Long): Mutex = fileLocks.computeIfAbsent(id) { Mutex() }
    fun conversationMutex(id: String): Mutex = conversationLocks.computeIfAbsent(id) { Mutex() }
    fun workspaceMutex(id: String): Mutex = workspaceLocks.computeIfAbsent(id) { Mutex() }
}
/** Coordinates filesystem deletion with transactional Room cleanup. */
class KnowledgeFileLifecycle(
    private val database: AppDatabase,
    private val knowledgeRepository: KnowledgeRepository,
    private val filesDir: File,
    private val locks: KnowledgeLifecycleLockRegistry,
) {
    suspend fun deleteChatAttachment(fileId: Long): Int = locks.fileMutex(fileId).withLock {
        val managedFiles = database.managedFileDao()
        val entity = managedFiles.getById(fileId) ?: return@withLock 0
        require(entity.folder == FileFolders.UPLOAD) { "Only Chat uploads can be deleted as attachments" }
        val uploadDir = File(filesDir, FileFolders.UPLOAD).canonicalFile
        val file = File(filesDir, entity.relativePath).canonicalFile
        require(file.parentFile == uploadDir) { "Managed Chat attachment is outside the upload directory" }
        if (file.exists() && !file.delete()) throw IOException("Unable to delete managed Chat attachment")
        val sourceDao = database.knowledgeSourceDao()
        val chunkDao = database.knowledgeChunkDao()
        val uri = "chatfile://$fileId"
        val ids = database.withTransaction {
            sourceDao.getBySourceUri(uri).mapNotNull {
                it.scopeKey.removePrefix("conversation:").takeIf(String::isNotBlank)
            }.distinct().sorted()
        }
        val held = ids.map(locks::conversationMutex)
        held.forEach { it.lock() }
        try {
            database.withTransaction {
                val sources = sourceDao.getBySourceUri(uri)
                sources.forEach { source ->
                    knowledgeRepository.deleteFtsRowsForSource(source.id)
                    chunkDao.deleteBySource(source.id)
                    sourceDao.deleteById(source.id)
                }
                managedFiles.deleteById(fileId)
                sources.size
            }
        } finally { held.asReversed().forEach { it.unlock() } }
    }
    suspend fun removeMissingChatAttachment(fileId: Long): Int = locks.fileMutex(fileId).withLock {
        val managedFiles = database.managedFileDao()
        val entity = managedFiles.getById(fileId) ?: return@withLock 0
        if (entity.folder != FileFolders.UPLOAD) return@withLock 0
        val sourceDao = database.knowledgeSourceDao()
        val chunkDao = database.knowledgeChunkDao()
        val uri = "chatfile://$fileId"
        val ids = database.withTransaction {
            sourceDao.getBySourceUri(uri).mapNotNull {
                it.scopeKey.removePrefix("conversation:").takeIf(String::isNotBlank)
            }.distinct().sorted()
        }
        val held = ids.map(locks::conversationMutex)
        held.forEach { it.lock() }
        try {
            database.withTransaction {
                val sources = sourceDao.getBySourceUri(uri)
                sources.forEach { source ->
                    knowledgeRepository.deleteFtsRowsForSource(source.id)
                    chunkDao.deleteBySource(source.id)
                    sourceDao.deleteById(source.id)
                }
                managedFiles.deleteById(fileId)
                sources.size
            }
        } finally { held.asReversed().forEach { it.unlock() } }
    }
}
