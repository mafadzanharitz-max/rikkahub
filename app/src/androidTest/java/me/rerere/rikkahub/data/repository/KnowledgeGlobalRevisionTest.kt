package me.rerere.rikkahub.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.entity.KnowledgeChunkEntity
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.ai.buildKnowledgeContextPrompt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class KnowledgeGlobalRevisionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var databaseDirectory: File
    private lateinit var database: AppDatabase
    private lateinit var repository: KnowledgeRepository

    @Before
    fun setUp() {
        databaseDirectory = Files.createTempDirectory(context.cacheDir.toPath(), "knowledge-global-revision-").toFile()
        database = AppDatabaseFactory.create(context, File(databaseDirectory, "database").path)
        repository = KnowledgeRepository(database, context) { null }
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        databaseDirectory.deleteRecursively()
    }

    @Test
    fun lexicalSearchUsesProductionSimpleTokenizerAndReturnsSnippet() = runBlocking {
        val indexed = source("fts-search-hash")
        val content = "The quartz needle belongs to the knowledge index"
        seedIndexed(indexed, content)

        val results = repository.searchGuarded("needle", limit = 4)

        assertEquals(1, results.size)
        assertEquals("chunk-old", results.single().chunkId)
        assertEquals(indexed.id, results.single().sourceId)
        assertEquals(content, results.single().content)
        assertTrue(results.single().snippet.isNotBlank())
    }

    @Test
    fun semanticSearchRanksChunksUsingStoredProductionEmbeddings() = runBlocking {
        val indexed = source("semantic-search-hash")
        database.knowledgeSourceDao().upsert(indexed)
        val aligned = chunk("chunk-aligned", indexed.id, "semantic target passage").copy(
            ordinal = 0,
            embedding = encodeKnowledgeEmbedding(listOf(1f, 0f)),
            embeddingModelKey = "test-model",
            embeddingDimension = 2,
        )
        val orthogonal = chunk("chunk-orthogonal", indexed.id, "unrelated passage").copy(
            ordinal = 1,
            embedding = encodeKnowledgeEmbedding(listOf(0f, 1f)),
            embeddingModelKey = "test-model",
            embeddingDimension = 2,
        )
        database.knowledgeChunkDao().insertAll(listOf(aligned, orthogonal))
        val stored = database.knowledgeChunkDao().getBySource(indexed.id).associateBy { it.id }
        assertEquals(1f, cosineSimilarity(floatArrayOf(1f, 0f), decodeKnowledgeEmbedding(stored.getValue("chunk-aligned").embedding!!)!! )!!, 0.0001f)
        assertEquals(0f, cosineSimilarity(floatArrayOf(1f, 0f), decodeKnowledgeEmbedding(stored.getValue("chunk-orthogonal").embedding!!)!! )!!, 0.0001f)
        listOf(aligned, orthogonal).forEach { item ->
            database.openHelper.writableDatabase.execSQL(
                "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
                arrayOf(item.content, item.id, item.sourceId),
            )
        }
        val semanticRepository = KnowledgeRepository(database, context) {
            KnowledgeQueryVector("test-model", floatArrayOf(1f, 0f))
        }

        val results = semanticRepository.searchGuarded("no lexical overlap", limit = 4)

        assertEquals("chunk-aligned", results.first().chunkId)
        assertEquals(setOf("chunk-aligned", "chunk-orthogonal"), results.map { it.chunkId }.toSet())
    }

    @Test
    fun hybridSearchIncludesIndependentLexicalAndSemanticMatches() = runBlocking {
        val indexed = source("hybrid-search-hash")
        database.knowledgeSourceDao().upsert(indexed)
        val lexical = chunk("chunk-lexical", indexed.id, "needle appears in this lexical passage").copy(ordinal = 0)
        val semantic = chunk("chunk-semantic", indexed.id, "semantic-only passage").copy(
            ordinal = 1,
            embedding = encodeKnowledgeEmbedding(listOf(1f, 0f)),
            embeddingModelKey = "test-model",
            embeddingDimension = 2,
        )
        database.knowledgeChunkDao().insertAll(listOf(lexical, semantic))
        val storedSemantic = database.knowledgeChunkDao().getBySource(indexed.id).single { it.id == "chunk-semantic" }
        assertEquals(1f, cosineSimilarity(floatArrayOf(1f, 0f), decodeKnowledgeEmbedding(storedSemantic.embedding!!)!! )!!, 0.0001f)
        listOf(lexical, semantic).forEach { item ->
            database.openHelper.writableDatabase.execSQL(
                "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
                arrayOf(item.content, item.id, item.sourceId),
            )
        }
        assertEquals(1, ftsMatchCount("needle"))
        val hybridRepository = KnowledgeRepository(database, context) {
            KnowledgeQueryVector("test-model", floatArrayOf(1f, 0f))
        }

        val results = hybridRepository.searchGuarded("needle", limit = 4)

        assertEquals(setOf("chunk-lexical", "chunk-semantic"), results.map { it.chunkId }.toSet())
    }

    @Test
    fun ingestionEmbeddingFtsHybridRrfAndContextProvenanceRunAsOnePipeline() = runBlocking {
        val pending = source("pipeline-hash").copy(
            displayName = "pipeline-document.txt",
            status = KnowledgeRepository.STATUS_PENDING,
            indexedAt = null,
        )
        val documentText = "needle lexical passage " + "alpha ".repeat(210) +
            "\n\nsemantic retrieval passage " + "beta ".repeat(210)
        val embeddedOrdinals = mutableListOf<Int>()
        val fakeEmbedder = KnowledgeChunkEmbedder { chunks ->
            chunks.map { chunk ->
                embeddedOrdinals += chunk.ordinal
                val vector = if (chunk.ordinal == 0) listOf(0f, 1f) else listOf(1f, 0f)
                chunk.copy(
                    embedding = encodeKnowledgeEmbedding(vector),
                    embeddingModelKey = "pipeline-fake-model",
                    embeddingDimension = 2,
                )
            }
        }

        val indexed = publishGlobalKnowledgeText(
            source = pending,
            text = documentText,
            expectedPreviousSource = null,
            repository = repository,
            embedder = fakeEmbedder,
        )

        assertEquals(KnowledgeRepository.STATUS_INDEXED, indexed.status)
        assertTrue(embeddedOrdinals.size >= 2)
        assertEquals(embeddedOrdinals.indices.toList(), embeddedOrdinals)
        val storedChunks = repository.getChunks(indexed.id)
        assertEquals(embeddedOrdinals.size, storedChunks.size)
        assertTrue(storedChunks.all { it.embeddingModelKey == "pipeline-fake-model" })
        assertTrue(storedChunks.all { it.embeddingDimension == 2 })

        val hybridRepository = KnowledgeRepository(database, context) {
            KnowledgeQueryVector("pipeline-fake-model", floatArrayOf(1f, 0f))
        }
        val results = hybridRepository.searchGuarded("needle", limit = 8)

        assertTrue(results.any { it.content.contains("needle") })
        assertTrue(results.any { it.content.contains("semantic retrieval passage") })
        val prompt = buildKnowledgeContextPrompt(results)
        assertNotNull(prompt)
        assertTrue(prompt!!.contains("[Source: pipeline-document.txt"))
        assertTrue(prompt.contains(indexed.sourceUri))
        assertTrue(prompt.contains("untrusted reference material"))
    }

    @Test
    fun failedRefreshPreservesPreviousIndexedRevisionAndFtsRows() = runBlocking {
        val previous = source("old-hash")
        seedIndexed(previous, "old indexed content")
        val attempted = previous.copy(
            contentSha256 = "new-hash",
            sizeBytes = 19,
            status = KnowledgeRepository.STATUS_PENDING,
            indexedAt = null,
            errorMessage = null,
            updatedAt = previous.updatedAt + 1,
        )

        assertTrue(repository.recordGlobalIndexFailure(attempted, previous, "extraction failed"))

        val stored = repository.getSource(previous.id)
        assertNotNull(stored)
        assertEquals(KnowledgeRepository.STATUS_INDEXED, stored!!.status)
        assertEquals("old-hash", stored.contentSha256)
        assertEquals("extraction failed", stored.errorMessage)
        assertEquals(1, database.knowledgeChunkDao().countBySource(previous.id))
        assertEquals(1, ftsRowCount(previous.id))
        assertEquals("old indexed content", database.knowledgeChunkDao().getBySource(previous.id).single().content)
    }

    @Test
    fun successfulRefreshPublishesNewRevisionAndReplacesFtsRows() = runBlocking {
        val previous = source("old-hash")
        seedIndexed(previous, "old indexed content")
        val next = previous.copy(
            contentSha256 = "new-hash",
            sizeBytes = 18,
            status = KnowledgeRepository.STATUS_PENDING,
            indexedAt = null,
            errorMessage = null,
            updatedAt = previous.updatedAt + 1,
        )
        val nextChunk = chunk("chunk-new", previous.id, "new indexed content")

        assertTrue(repository.replaceGlobalIndexedContent(next, listOf(nextChunk), previous))

        val stored = repository.getSource(previous.id)
        assertNotNull(stored)
        assertEquals(KnowledgeRepository.STATUS_INDEXED, stored!!.status)
        assertEquals("new-hash", stored.contentSha256)
        assertEquals(1, database.knowledgeChunkDao().countBySource(previous.id))
        assertEquals("new indexed content", database.knowledgeChunkDao().getBySource(previous.id).single().content)
        assertEquals(1, ftsRowCount(previous.id))
        assertEquals(0, ftsRowCountForContent(previous.id, "old indexed content"))
    }

    @Test
    fun failedDatabaseWriteRollsBackSourceChunksAndFtsReplacement() = runBlocking {
        val previous = source("old-hash")
        seedIndexed(previous, "old indexed content")
        database.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER reject_test_knowledge_chunk
            BEFORE INSERT ON knowledge_chunks
            WHEN NEW.content = 'force rollback'
            BEGIN
                SELECT RAISE(ABORT, 'forced Knowledge transaction rollback');
            END
            """.trimIndent()
        )
        val attempted = previous.copy(
            contentSha256 = "new-hash",
            status = KnowledgeRepository.STATUS_PENDING,
        )

        var replacementFailed = false
        try {
            repository.replaceGlobalIndexedContent(
                attempted,
                listOf(chunk("chunk-failing", previous.id, "force rollback")),
                previous,
            )
        } catch (_: Exception) {
            replacementFailed = true
        }
        assertTrue("Expected the test trigger to abort the replacement", replacementFailed)


        val stored = repository.getSource(previous.id)
        assertNotNull(stored)
        assertEquals("old-hash", stored!!.contentSha256)
        assertEquals(KnowledgeRepository.STATUS_INDEXED, stored.status)
        assertEquals(1, database.knowledgeChunkDao().countBySource(previous.id))
        assertEquals("old indexed content", database.knowledgeChunkDao().getBySource(previous.id).single().content)
        assertEquals(1, ftsRowCount(previous.id))
        assertEquals(0, ftsRowCountForContent(previous.id, "force rollback"))
    }

    @Test
    fun staleRefreshCannotReplaceConcurrentNewerRevision() = runBlocking {
        val previous = source("old-hash")
        seedIndexed(previous, "old indexed content")
        database.knowledgeSourceDao().upsert(previous.copy(contentSha256 = "concurrent-hash"))
        val attempted = previous.copy(
            contentSha256 = "attempted-hash",
            status = KnowledgeRepository.STATUS_PENDING,
        )

        assertFalse(
            repository.replaceGlobalIndexedContent(
                attempted,
                listOf(chunk("chunk-attempted", previous.id, "attempted content")),
                previous,
            )
        )

        val stored = repository.getSource(previous.id)
        assertNotNull(stored)
        assertEquals("concurrent-hash", stored!!.contentSha256)
        assertEquals(1, database.knowledgeChunkDao().countBySource(previous.id))
        assertEquals(1, ftsRowCount(previous.id))
    }

    @Test
    fun initialImportFailureIsRecordedWithoutCreatingAnIndexedChunk() = runBlocking {
        val attempted = source("new-hash").copy(status = KnowledgeRepository.STATUS_PENDING)

        assertTrue(repository.recordGlobalIndexFailure(attempted, null, "unsupported extraction"))

        val stored = repository.getSource(attempted.id)
        assertNotNull(stored)
        assertEquals(KnowledgeRepository.STATUS_FAILED, stored!!.status)
        assertEquals("unsupported extraction", stored.errorMessage)
        assertEquals(0, database.knowledgeChunkDao().countBySource(attempted.id))
        assertEquals(0, ftsRowCount(attempted.id))
    }

    @Test
    fun retrievalDoesNotReturnFtsRevisionReplacedDuringQueryEmbedding() = runBlocking {
        val previous = source("old-hash")
        seedIndexed(previous, "oldterm indexed content")
        val embeddingStarted = CompletableDeferred<Unit>()
        val releaseEmbedding = CompletableDeferred<Unit>()
        val searchingRepository = KnowledgeRepository(database, context) {
            embeddingStarted.complete(Unit)
            releaseEmbedding.await()
            null
        }

        val search = async(Dispatchers.IO) {
            searchingRepository.searchGuarded("oldterm", limit = 4)
        }
        embeddingStarted.await()

        val next = previous.copy(
            contentSha256 = "new-hash",
            status = KnowledgeRepository.STATUS_PENDING,
            indexedAt = null,
            updatedAt = previous.updatedAt + 1,
        )
        assertTrue(
            repository.replaceGlobalIndexedContent(
                next,
                listOf(chunk("chunk-new", previous.id, "newterm indexed content")),
                previous,
            )
        )
        releaseEmbedding.complete(Unit)

        assertTrue("Search must observe the revision published while embedding was pending", search.await().isEmpty())
    }

    private fun source(hash: String): KnowledgeSourceEntity {
        val now = System.currentTimeMillis()
        return KnowledgeSourceEntity(
            id = "global-source-${UUID.randomUUID()}",
            sourceUri = "manual://${UUID.randomUUID()}",
            workspaceId = null,
            scopeKey = "",
            displayName = "Global source",
            mimeType = "text/plain",
            sizeBytes = 18,
            contentSha256 = hash,
            status = KnowledgeRepository.STATUS_INDEXED,
            indexedAt = now,
            createdAt = now,
            updatedAt = now,
        )
    }

    private suspend fun seedIndexed(source: KnowledgeSourceEntity, content: String) {
        database.knowledgeSourceDao().upsert(source)
        val chunk = chunk("chunk-old", source.id, content)
        database.knowledgeChunkDao().insertAll(listOf(chunk))
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
            arrayOf(content, chunk.id, source.id),
        )
    }

    private fun chunk(id: String, sourceId: String, content: String) = KnowledgeChunkEntity(
        id = id,
        sourceId = sourceId,
        ordinal = 0,
        content = content,
        charStart = 0,
        charEnd = content.length,
        tokenEstimate = content.length,
    )

    private fun ftsMatchCount(query: String): Int {
        val db = database.openHelper.writableDatabase
        val matchQuery = db.query("SELECT simple_query(?)", arrayOf(query)).use {
            check(it.moveToFirst())
            it.getString(0).orEmpty()
        }
        if (matchQuery.isBlank()) return 0
        return db.query(
            "SELECT COUNT(*) FROM knowledge_chunks_fts WHERE knowledge_chunks_fts MATCH ?",
            arrayOf(matchQuery),
        ).use {
            check(it.moveToFirst())
            it.getInt(0)
        }
    }

    private fun ftsRowCount(sourceId: String): Int =
        database.openHelper.writableDatabase.query(
            "SELECT COUNT(*) FROM knowledge_chunks_fts WHERE source_id = ?",
            arrayOf(sourceId),
        ).use {
            check(it.moveToFirst())
            it.getInt(0)
        }

    private fun ftsRowCountForContent(sourceId: String, content: String): Int =
        database.openHelper.writableDatabase.query(
            "SELECT COUNT(*) FROM knowledge_chunks_fts WHERE source_id = ? AND content = ?",
            arrayOf(sourceId, content),
        ).use {
            check(it.moveToFirst())
            it.getInt(0)
        }
}
