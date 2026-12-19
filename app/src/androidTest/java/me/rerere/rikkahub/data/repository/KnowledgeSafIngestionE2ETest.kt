package me.rerere.rikkahub.data.repository

import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.repository.FilesRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class KnowledgeSafIngestionE2ETest {
    private val instrumentationContext = InstrumentationRegistry.getInstrumentation().context
    private val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File
    private lateinit var providerDirectory: File
    private lateinit var providerFile: File
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var appScope: AppScope
    private lateinit var filesManager: FilesManager
    private lateinit var repository: KnowledgeRepository

    @Before
    fun setUp() {
        root = Files.createTempDirectory(baseContext.cacheDir.toPath(), "knowledge-saf-").toFile()
        providerDirectory = Files.createTempDirectory(
            instrumentationContext.cacheDir.toPath(),
            "knowledge-saf-provider-",
        ).toFile()
        providerFile = File(providerDirectory, "saf-source.txt").apply {
            writeText("SAFNEEDLE is preserved from the selected document URI. " + "retrieval context ".repeat(100))
        }
        val resolver = instrumentationContext.contentResolver
        context = object : ContextWrapper(baseContext) {
            override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
            override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }
            override fun getContentResolver(): ContentResolver = resolver
        }

        database = AppDatabaseFactory.create(context, File(root, "knowledge.db").absolutePath)
        repository = KnowledgeRepository(database, context) {
            KnowledgeQueryVector("saf-fixture-model", floatArrayOf(1f, 0f))
        }
        appScope = AppScope()
        val lifecycle = KnowledgeFileLifecycle(
            database = database,
            knowledgeRepository = repository,
            filesDir = context.filesDir,
            locks = KnowledgeLifecycleLockRegistry(),
        )
        filesManager = FilesManager(
            context = context,
            repository = FilesRepository(database.managedFileDao()),
            appScope = appScope,
            knowledgeFileLifecycle = lifecycle,
        )
    }

    @After
    fun tearDown() {
        if (::appScope.isInitialized) appScope.cancel()
        if (::database.isInitialized) database.close()
        if (::root.isInitialized) root.deleteRecursively()
        if (::providerDirectory.isInitialized) providerDirectory.deleteRecursively()
    }

    @Test
    fun safUriFlowsThroughManagedFileExtractionChunkingHybridIndexAndRetrieval(): Unit = runBlocking {
        val uri = Uri.parse("content://$DOCUMENT_AUTHORITY/document/1")
            .buildUpon()
            .appendQueryParameter("fixture", providerFile.absolutePath)
            .build()
        val managed = filesManager.saveManagedFromUri(
            folder = FileFolders.UPLOAD,
            uri = uri,
            displayName = "saf-source.txt",
            mimeType = "text/plain",
        )
        val managedFile = filesManager.getFile(managed)
        assertTrue(managedFile.isFile)
        assertEquals(
            "SAFNEEDLE is preserved from the selected document URI. " + "retrieval context ".repeat(100),
            managedFile.readText(),
        )

        val extracted = extractKnowledgeText(managedFile, "txt")
        val sourceUri = "saf://$DOCUMENT_AUTHORITY/document/1"
        val sourceId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val source = KnowledgeSourceEntity(
            id = sourceId,
            sourceUri = sourceUri,
            workspaceId = null,
            scopeKey = "",
            displayName = managed.displayName,
            mimeType = managed.mimeType,
            sizeBytes = managedFile.length(),
            contentSha256 = "saf-fixture-content",
            status = KnowledgeRepository.STATUS_PENDING,
            indexedAt = null,
            errorMessage = null,
            createdAt = now,
            updatedAt = now,
        )
        val indexed = publishGlobalKnowledgeText(
            source = source,
            text = extracted,
            expectedPreviousSource = null,
            repository = repository,
            embedder = KnowledgeChunkEmbedder { chunks ->
                chunks.map { chunk ->
                    chunk.copy(
                        embedding = encodeKnowledgeEmbedding(listOf(1f, 0f)),
                        embeddingModelKey = "saf-fixture-model",
                        embeddingDimension = 2,
                    )
                }
            },
        )
        assertEquals(KnowledgeRepository.STATUS_INDEXED, indexed.status)
        assertTrue(database.managedFileDao().getById(managed.id) != null)
        val results = repository.searchGuarded("safneedle", limit = 8)
        assertTrue(results.any {
            it.sourceUri == sourceUri && it.content.contains("SAFNEEDLE", ignoreCase = true)
        })
        assertTrue(repository.getChunks(sourceId).all {
            it.embeddingModelKey == "saf-fixture-model" && it.embeddingDimension == 2
        })
    }

    private companion object {
        const val DOCUMENT_AUTHORITY = "rikkahub.knowledge.test"
    }
}
