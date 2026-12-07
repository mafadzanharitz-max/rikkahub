package me.rerere.rikkahub.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.entity.KnowledgeChunkEntity
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class KnowledgeRepositoryReconcileTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var databaseDirectory: File
    private lateinit var managedFilesDirectory: File
    private lateinit var database: AppDatabase
    private lateinit var repository: KnowledgeRepository

    @Before
    fun setUp() {
        databaseDirectory = Files.createTempDirectory(context.cacheDir.toPath(), "knowledge-reconcile-db-").toFile()
        managedFilesDirectory = File(context.filesDir, "knowledge-reconcile-${UUID.randomUUID()}")
        assertTrue(managedFilesDirectory.mkdirs())
        database = AppDatabaseFactory.create(context, File(databaseDirectory, "database").path)
        repository = KnowledgeRepository(
            database = database,
            appContext = context,
            embedQuery = { null },
        )
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        databaseDirectory.deleteRecursively()
        managedFilesDirectory.deleteRecursively()
    }

    @Test
    fun missingManagedFileRowRemovesSourceChunksAndFtsInSamePass() = runBlocking {
        val managedFileId = 4242L
        val sourceId = seedSource(managedFileId)

        val result = repository.reconcile()

        assertEquals(1, result.cleanedSources)
        assertEquals(0, result.orphanedManagedFiles)
        assertNull(database.knowledgeSourceDao().getById(sourceId))
        assertEquals(0, database.knowledgeChunkDao().countBySource(sourceId))
        assertEquals(0, ftsRowCount(sourceId))
    }

    @Test
    fun missingPhysicalFileRemovesManagedRowSourceChunksAndFtsInSamePass() = runBlocking {
        val relativePath = relativePath("missing")
        val managedFileId = insertManagedFile(relativePath)
        val sourceId = seedSource(managedFileId)

        assertFalse(File(context.filesDir, relativePath).exists())

        val result = repository.reconcile()

        assertEquals(1, result.cleanedSources)
        assertEquals(1, result.orphanedManagedFiles)
        assertNull(database.managedFileDao().getById(managedFileId))
        assertNull(database.knowledgeSourceDao().getById(sourceId))
        assertEquals(0, database.knowledgeChunkDao().countBySource(sourceId))
        assertEquals(0, ftsRowCount(sourceId))
    }

    @Test
    fun reconciliationDeletesOnlyOldUnreferencedManualFiles() = runBlocking {
        val manualDirectory = File(context.filesDir, "knowledge_manual")
        assertTrue(manualDirectory.mkdirs() || manualDirectory.isDirectory)
        val orphanId = UUID.randomUUID().toString()
        val retainedId = UUID.randomUUID().toString()
        val recentOrphanId = UUID.randomUUID().toString()
        val orphanFile = File(manualDirectory, "$orphanId.txt")
        val retainedFile = File(manualDirectory, "$retainedId.txt")
        val recentOrphanFile = File(manualDirectory, "$recentOrphanId.txt")
        try {
            orphanFile.writeText("orphaned manual content")
            retainedFile.writeText("retained manual content")
            recentOrphanFile.writeText("recent in-flight manual content")
            val oldTimestamp = System.currentTimeMillis() - 2L * 24L * 60L * 60L * 1_000L
            assertTrue(orphanFile.setLastModified(oldTimestamp))
            assertTrue(retainedFile.setLastModified(oldTimestamp))
            val now = System.currentTimeMillis()
            database.knowledgeSourceDao().upsert(
                KnowledgeSourceEntity(
                    id = "manual-source-$retainedId",
                    sourceUri = "manual://$retainedId",
                    displayName = "Retained manual note",
                    mimeType = "text/plain",
                    sizeBytes = retainedFile.length(),
                    contentSha256 = "retained-manual-hash",
                    status = KnowledgeRepository.STATUS_FAILED,
                    createdAt = now,
                    updatedAt = now,
                )
            )

            repository.reconcile(context)

            assertFalse(orphanFile.exists())
            assertTrue(retainedFile.exists())
            assertTrue(recentOrphanFile.exists())
            assertNotNull(database.knowledgeSourceDao().getByUri("manual://$retainedId", ""))
        } finally {
            orphanFile.delete()
            retainedFile.delete()
            recentOrphanFile.delete()
            if (manualDirectory.listFiles()?.isEmpty() == true) manualDirectory.delete()
        }
    }

    @Test
    fun existingPhysicalFilePreservesManagedRowSourceChunksAndFts() = runBlocking {
        val relativePath = relativePath("present")
        val managedFileId = insertManagedFile(relativePath)
        val file = File(context.filesDir, relativePath)
        assertTrue(file.parentFile?.isDirectory == true)
        file.writeText("retained managed knowledge attachment")
        val sourceId = seedSource(managedFileId)

        val result = repository.reconcile()

        assertEquals(0, result.cleanedSources)
        assertEquals(0, result.orphanedManagedFiles)
        assertTrue(file.exists())
        assertNotNull(database.managedFileDao().getById(managedFileId))
        assertNotNull(database.knowledgeSourceDao().getById(sourceId))
        assertEquals(1, database.knowledgeChunkDao().countBySource(sourceId))
        assertEquals(1, ftsRowCount(sourceId))
    }

    private fun relativePath(label: String): String =
        "${managedFilesDirectory.name}/$label.txt"

    private suspend fun insertManagedFile(relativePath: String): Long {
        val now = System.currentTimeMillis()
        return database.managedFileDao().insert(
            ManagedFileEntity(
                folder = "chat",
                relativePath = relativePath,
                displayName = File(relativePath).name,
                mimeType = "text/plain",
                sizeBytes = 32,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    private suspend fun seedSource(managedFileId: Long): String {
        val now = System.currentTimeMillis()
        val sourceId = "knowledge-source-$managedFileId"
        val content = "reconciliation attachment $managedFileId"
        database.knowledgeSourceDao().upsert(
            KnowledgeSourceEntity(
                id = sourceId,
                sourceUri = "chatfile://$managedFileId",
                displayName = "attachment-$managedFileId.txt",
                mimeType = "text/plain",
                sizeBytes = content.length.toLong(),
                contentSha256 = "test-content-hash-$managedFileId",
                status = KnowledgeRepository.STATUS_INDEXED,
                indexedAt = now,
                createdAt = now,
                updatedAt = now,
            )
        )
        val chunkId = "knowledge-chunk-$managedFileId"
        database.knowledgeChunkDao().insertAll(
            listOf(
                KnowledgeChunkEntity(
                    id = chunkId,
                    sourceId = sourceId,
                    ordinal = 0,
                    content = content,
                    charStart = 0,
                    charEnd = content.length,
                    tokenEstimate = content.length,
                )
            )
        )
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
            arrayOf(content, chunkId, sourceId),
        )
        return sourceId
    }

    private fun ftsRowCount(sourceId: String): Int =
        database.openHelper.writableDatabase.query(
            "SELECT COUNT(*) FROM knowledge_chunks_fts WHERE source_id = ?",
            arrayOf(sourceId),
        ).use {
            check(it.moveToFirst())
            it.getInt(0)
        }
}
