package me.rerere.rikkahub.data.repository

import android.content.Context
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.dao.KnowledgeEmbeddingInput
import me.rerere.rikkahub.data.db.dao.KnowledgeEmbeddingUpdate
import me.rerere.rikkahub.data.db.entity.KnowledgeChunkEntity
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.db.fts.buildFtsMatchQuery
import me.rerere.rikkahub.data.db.fts.buildFtsFallbackMatchQuery
import java.io.File

internal fun knowledgeScopeKey(workspaceId: String?): String = workspaceId.orEmpty()

internal fun knowledgeConversationScopeKey(conversationId: String): String =
    "conversation:$conversationId"

internal fun knowledgeSearchScopeKeys(workspaceId: String?, conversationId: String?): Pair<String, String> {
    val primary = knowledgeScopeKey(workspaceId)
    val conversation = conversationId?.takeIf { it.isNotBlank() }?.let(::knowledgeConversationScopeKey) ?: primary
    return primary to conversation
}

internal fun canSaveConversationKnowledge(
    workspaceId: String?,
    scopeKey: String,
    conversationId: String,
): Boolean = workspaceId == null && scopeKey == knowledgeConversationScopeKey(conversationId)

internal fun canSaveWorkspaceKnowledge(
    workspaceExists: Boolean,
    sourceWorkspaceId: String?,
    workspaceId: String,
): Boolean = workspaceExists && sourceWorkspaceId == workspaceId

internal fun isSameKnowledgeIndexRevision(
    current: KnowledgeSourceEntity,
    expected: KnowledgeSourceEntity,
): Boolean = current.id == expected.id &&
    current.sourceUri == expected.sourceUri &&
    current.scopeKey == expected.scopeKey &&
    current.contentSha256 == expected.contentSha256

internal fun canReplaceKnowledgeIndexRevision(
    current: KnowledgeSourceEntity?,
    expected: KnowledgeSourceEntity?,
): Boolean = when {
    expected == null -> current == null
    current == null -> false
    else -> isSameKnowledgeIndexRevision(current, expected)
}

data class KnowledgeSearchResult(
    val chunkId: String,
    val sourceId: String,
    val ordinal: Int,
    val content: String,
    val charStart: Int,
    val charEnd: Int,
    val pageNumber: Int?,
    val displayName: String,
    val sourceUri: String,
    val workspaceId: String?,
    val snippet: String,
)

data class ReconcileResult(
    val cleanedSources: Int,
    val orphanedManagedFiles: Int,
)

class KnowledgeRepository(
    private val database: AppDatabase,
    private val appContext: Context,
    private val embedQuery: suspend (String) -> KnowledgeQueryVector?,
) {
    private val sourceDao = database.knowledgeSourceDao()
    private val chunkDao = database.knowledgeChunkDao()
    private val workspaceDao = database.workspaceDao()
    private val managedFileDao = database.managedFileDao()
    private val db: SupportSQLiteDatabase
        get() = database.openHelper.writableDatabase

    fun observeSources(): Flow<List<KnowledgeSourceEntity>> = sourceDao.observeAll()

    suspend fun getSource(id: String): KnowledgeSourceEntity? = sourceDao.getById(id)

    suspend fun getSourceByUri(
        sourceUri: String,
        workspaceId: String? = null,
    ): KnowledgeSourceEntity? = sourceDao.getByUri(sourceUri, knowledgeScopeKey(workspaceId))

    suspend fun getSourceByUriInScope(sourceUri: String, scopeKey: String): KnowledgeSourceEntity? =
        sourceDao.getByUri(sourceUri, scopeKey)

    suspend fun saveSource(source: KnowledgeSourceEntity) = database.withTransaction {
        saveSourceInTransaction(source)
    }

    /**
     * Persists a workspace source only while its owning workspace still exists.
     * The existence check and upsert share a transaction with workspace deletion.
     */
    suspend fun saveWorkspaceSource(source: KnowledgeSourceEntity): Boolean {
        val workspaceId = source.workspaceId ?: return false
        val scopedSource = source.withNormalizedScope()
        return database.withTransaction {
            if (!canSaveWorkspaceKnowledge(
                    workspaceExists = workspaceDao.getById(workspaceId) != null,
                    sourceWorkspaceId = scopedSource.workspaceId,
                    workspaceId = workspaceId,
                )
            ) {
                return@withTransaction false
            }
            saveSourceInTransaction(scopedSource)
            true
        }
    }

    private suspend fun saveSourceInTransaction(source: KnowledgeSourceEntity) {
        val scopedSource = source.withNormalizedScope()
        val previous = sourceDao.getById(scopedSource.id)
        if (previous != null && previous.contentSha256 != scopedSource.contentSha256) {
            deleteFtsRowsForSource(scopedSource.id)
            chunkDao.deleteBySource(scopedSource.id)
        }
        sourceDao.upsert(scopedSource)
    }

    /**
     * Removes workspace knowledge and the workspace row atomically.
     * This also prevents an in-flight index operation from recreating orphaned sources.
     */
    suspend fun deleteWorkspace(workspaceId: String): Boolean = database.withTransaction {
        sourceDao.getByWorkspace(workspaceId).forEach { source ->
            deleteFtsRowsForSource(source.id)
        }
        sourceDao.deleteByWorkspace(workspaceId)
        workspaceDao.deleteById(workspaceId) > 0
    }

    suspend fun getChunks(sourceId: String): List<KnowledgeChunkEntity> =
        chunkDao.getBySource(sourceId)

    suspend fun hasCurrentEmbeddings(sourceId: String, modelKey: String): Boolean =
        chunkDao.hasCurrentEmbeddings(sourceId, modelKey)

    suspend fun getIndexedSources(): List<KnowledgeSourceEntity> =
        sourceDao.getIndexedSources()

    suspend fun countStaleEmbeddings(sourceId: String, modelKey: String): Int =
        chunkDao.countStaleEmbeddings(sourceId, modelKey)

    suspend fun getEmbeddingInputs(sourceId: String, modelKey: String, limit: Int): List<KnowledgeEmbeddingInput> =
        chunkDao.getEmbeddingInputs(sourceId, modelKey, limit)

    suspend fun updateEmbeddingBatch(
        expectedSource: KnowledgeSourceEntity,
        modelKey: String,
        updates: List<KnowledgeEmbeddingUpdate>,
    ): Boolean {
        require(updates.isNotEmpty() && updates.all {
            it.sourceId == expectedSource.id && it.embedding.isNotEmpty() &&
                it.modelKey == modelKey && it.dimension in 1..2048 &&
                it.embedding.size == it.dimension * 4
        }) { "Embedding batch contains invalid or mismatched vectors" }
        return database.withTransaction {
            val current = sourceDao.getById(expectedSource.id) ?: return@withTransaction false
            if (current.status != STATUS_INDEXED || !isSameKnowledgeIndexRevision(current, expectedSource)) {
                return@withTransaction false
            }
            updates.forEach { chunk ->
                val changed = chunkDao.updateEmbedding(
                    chunkId = chunk.chunkId,
                    sourceId = chunk.sourceId,
                    embedding = chunk.embedding,
                    modelKey = modelKey,
                    dimension = chunk.dimension,
                )
                check(changed == 1) { "Knowledge chunk changed during embedding update" }
            }
            true
        }
    }

    /**
     * Atomically publishes a fully extracted Workspace revision. Previous indexed
     * content remains searchable until this transaction commits successfully.
     */
    suspend fun replaceWorkspaceIndexedContent(
        source: KnowledgeSourceEntity,
        chunks: List<KnowledgeChunkEntity>,
        expectedPreviousSource: KnowledgeSourceEntity?,
    ): Boolean {
        val scopedSource = source.withNormalizedScope()
        val workspaceId = scopedSource.workspaceId ?: return false
        require(chunks.isNotEmpty() && chunks.all { it.sourceId == scopedSource.id }) {
            "Every knowledge chunk must belong to the supplied source"
        }
        require(chunks.map { it.ordinal }.distinct().size == chunks.size) {
            "Knowledge chunk ordinals must be unique within a source"
        }
        require(chunks.all { it.content.isNotBlank() && it.charStart >= 0 && it.charEnd >= it.charStart }) {
            "Knowledge chunks must contain valid text ranges"
        }

        return database.withTransaction {
            if (workspaceDao.getById(workspaceId) == null) return@withTransaction false
            val current = sourceDao.getById(scopedSource.id)
            if (!canReplaceKnowledgeIndexRevision(current, expectedPreviousSource?.withNormalizedScope())) {
                return@withTransaction false
            }

            val now = System.currentTimeMillis()
            sourceDao.upsert(
                scopedSource.copy(
                    status = STATUS_INDEXED,
                    indexedAt = now,
                    errorMessage = null,
                    updatedAt = now,
                )
            )
            deleteFtsRowsForSource(scopedSource.id)
            chunkDao.deleteBySource(scopedSource.id)
            chunkDao.insertAll(chunks)
            chunks.forEach { chunk ->
                db.execSQL(
                    "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
                    arrayOf(chunk.content, chunk.id, chunk.sourceId),
                )
            }
            true
        }
    }

    /**
     * Records an initial indexing failure, or annotates an existing revision
     * without changing its status or deleting its searchable chunks.
     */
    suspend fun recordWorkspaceIndexFailure(
        source: KnowledgeSourceEntity,
        expectedPreviousSource: KnowledgeSourceEntity?,
        message: String,
    ): Boolean {
        val expected = source.withNormalizedScope()
        val workspaceId = expected.workspaceId ?: return false
        return database.withTransaction {
            if (workspaceDao.getById(workspaceId) == null) return@withTransaction false
            val current = sourceDao.getById(expected.id)
            if (!canReplaceKnowledgeIndexRevision(current, expectedPreviousSource?.withNormalizedScope())) {
                return@withTransaction false
            }
            val now = System.currentTimeMillis()
            if (current == null) {
                // A concurrent index operation may have created the same URI under
                // another ID; do not violate the unique (scope_key, source_uri) index.
                if (sourceDao.getByUri(expected.sourceUri, expected.scopeKey) != null) {
                    return@withTransaction false
                }
                sourceDao.upsert(
                    expected.copy(
                        status = STATUS_FAILED,
                        indexedAt = null,
                        errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                        updatedAt = now,
                    )
                )
            } else {
                sourceDao.upsert(
                    current.copy(
                        errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                        updatedAt = now,
                    )
                )
            }
            true
        }
    }

    suspend fun replaceConversationIndexedContent(
        source: KnowledgeSourceEntity,
        chunks: List<KnowledgeChunkEntity>,
        expectedPreviousSource: KnowledgeSourceEntity?,
        conversationId: String,
    ): Boolean {
        val scopedSource = source.withNormalizedScope()
        if (
            !canSaveConversationKnowledge(scopedSource.workspaceId, scopedSource.scopeKey, conversationId)
        ) {
            return false
        }
        require(chunks.isNotEmpty() && chunks.all { it.sourceId == scopedSource.id }) {
            "Every knowledge chunk must belong to the supplied source"
        }
        require(chunks.map { it.ordinal }.distinct().size == chunks.size) {
            "Knowledge chunk ordinals must be unique within a source"
        }
        require(chunks.all { it.content.isNotBlank() && it.charStart >= 0 && it.charEnd >= it.charStart }) {
            "Knowledge chunks must contain valid text ranges"
        }
        return database.withTransaction {
            val current = sourceDao.getById(scopedSource.id)
            if (!canReplaceKnowledgeIndexRevision(current, expectedPreviousSource?.withNormalizedScope())) {
                return@withTransaction false
            }
            if (current == null && sourceDao.getByUri(scopedSource.sourceUri, scopedSource.scopeKey) != null) {
                return@withTransaction false
            }
            val now = System.currentTimeMillis()
            sourceDao.upsert(
                scopedSource.copy(
                    status = STATUS_INDEXED,
                    indexedAt = now,
                    errorMessage = null,
                    updatedAt = now,
                )
            )
            deleteFtsRowsForSource(scopedSource.id)
            chunkDao.deleteBySource(scopedSource.id)
            chunkDao.insertAll(chunks)
            chunks.forEach { chunk ->
                db.execSQL(
                    "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
                    arrayOf(chunk.content, chunk.id, chunk.sourceId),
                )
            }
            true
        }
    }

    suspend fun recordConversationIndexFailure(
        source: KnowledgeSourceEntity,
        expectedPreviousSource: KnowledgeSourceEntity?,
        message: String,
        conversationId: String,
    ): Boolean {
        val expected = source.withNormalizedScope()
        if (!canSaveConversationKnowledge(expected.workspaceId, expected.scopeKey, conversationId)) {
            return false
        }
        return database.withTransaction {
            val current = sourceDao.getById(expected.id)
            if (!canReplaceKnowledgeIndexRevision(current, expectedPreviousSource?.withNormalizedScope())) {
                return@withTransaction false
            }
            val now = System.currentTimeMillis()
            if (current == null) {
                if (sourceDao.getByUri(expected.sourceUri, expected.scopeKey) != null) return@withTransaction false
                sourceDao.upsert(
                    expected.copy(
                        status = STATUS_FAILED,
                        indexedAt = null,
                        errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                        updatedAt = now,
                    )
                )
            } else {
                sourceDao.upsert(
                    current.copy(
                        errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                        updatedAt = now,
                    )
                )
            }
            true
        }
    }

    suspend fun markConversationSourceUnsupported(
        source: KnowledgeSourceEntity,
        expectedPreviousSource: KnowledgeSourceEntity?,
        message: String,
        conversationId: String,
    ): Boolean {
        val expected = source.withNormalizedScope()
        if (!canSaveConversationKnowledge(expected.workspaceId, expected.scopeKey, conversationId)) {
            return false
        }
        return database.withTransaction {
            val current = sourceDao.getById(expected.id)
            if (!canReplaceKnowledgeIndexRevision(current, expectedPreviousSource?.withNormalizedScope())) {
                return@withTransaction false
            }
            if (current == null && sourceDao.getByUri(expected.sourceUri, expected.scopeKey) != null) {
                return@withTransaction false
            }
            val now = System.currentTimeMillis()
            sourceDao.upsert(
                expected.copy(
                    status = STATUS_UNSUPPORTED,
                    indexedAt = null,
                    errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                    updatedAt = now,
                )
            )
            deleteFtsRowsForSource(expected.id)
            chunkDao.deleteBySource(expected.id)
            true
        }
    }

    suspend fun deleteChatFileSource(fileId: Long): Int = database.withTransaction {
        val sources = sourceDao.getBySourceUri("chatfile://$fileId")
        sources.forEach { source ->
            deleteFtsRowsForSource(source.id)
            chunkDao.deleteBySource(source.id)
            sourceDao.deleteById(source.id)
        }
        sources.size
    }

    /**
     * Atomically publishes a global source revision. The previous indexed revision
     * remains searchable until extraction and embedding have completed successfully.
     */
    suspend fun replaceGlobalIndexedContent(
        source: KnowledgeSourceEntity,
        chunks: List<KnowledgeChunkEntity>,
        expectedPreviousSource: KnowledgeSourceEntity?,
    ): Boolean {
        val scopedSource = source.withNormalizedScope()
        if (scopedSource.workspaceId != null || scopedSource.scopeKey.isNotBlank()) return false
        require(chunks.isNotEmpty() && chunks.all { it.sourceId == scopedSource.id }) {
            "Every knowledge chunk must belong to the supplied source"
        }
        require(chunks.map { it.ordinal }.distinct().size == chunks.size) {
            "Knowledge chunk ordinals must be unique within a source"
        }
        require(chunks.all { it.content.isNotBlank() && it.charStart >= 0 && it.charEnd >= it.charStart }) {
            "Knowledge chunks must contain valid text ranges"
        }

        return database.withTransaction {
            val current = sourceDao.getById(scopedSource.id)
            if (!canReplaceKnowledgeIndexRevision(current, expectedPreviousSource?.withNormalizedScope())) {
                return@withTransaction false
            }
            if (current == null && sourceDao.getByUri(scopedSource.sourceUri, scopedSource.scopeKey) != null) {
                return@withTransaction false
            }

            val now = System.currentTimeMillis()
            sourceDao.upsert(
                scopedSource.copy(
                    status = STATUS_INDEXED,
                    indexedAt = now,
                    errorMessage = null,
                    updatedAt = now,
                )
            )
            deleteFtsRowsForSource(scopedSource.id)
            chunkDao.deleteBySource(scopedSource.id)
            chunkDao.insertAll(chunks)
            chunks.forEach { chunk ->
                db.execSQL(
                    "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
                    arrayOf(chunk.content, chunk.id, chunk.sourceId),
                )
            }
            true
        }
    }

    /**
     * Records a failed global import without invalidating a previously indexed revision.
     * A new source is recorded as FAILED; an existing source keeps its indexed status,
     * content hash, chunks and FTS rows while receiving an error annotation.
     */
    suspend fun recordGlobalIndexFailure(
        source: KnowledgeSourceEntity,
        expectedPreviousSource: KnowledgeSourceEntity?,
        message: String,
    ): Boolean {
        val expected = source.withNormalizedScope()
        if (expected.workspaceId != null || expected.scopeKey.isNotBlank()) return false
        return database.withTransaction {
            val current = sourceDao.getById(expected.id)
            if (!canReplaceKnowledgeIndexRevision(current, expectedPreviousSource?.withNormalizedScope())) {
                return@withTransaction false
            }
            val now = System.currentTimeMillis()
            if (current == null) {
                if (sourceDao.getByUri(expected.sourceUri, expected.scopeKey) != null) {
                    return@withTransaction false
                }
                sourceDao.upsert(
                    expected.copy(
                        status = STATUS_FAILED,
                        indexedAt = null,
                        errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                        updatedAt = now,
                    )
                )
            } else {
                sourceDao.upsert(
                    current.copy(
                        errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                        updatedAt = now,
                    )
                )
            }
            true
        }
    }

    suspend fun replaceIndexedContent(
        source: KnowledgeSourceEntity,
        chunks: List<KnowledgeChunkEntity>,
    ): Boolean {
        val scopedSource = source.withNormalizedScope()
        require(chunks.all { it.sourceId == scopedSource.id }) {
            "Every knowledge chunk must belong to the supplied source"
        }
        require(chunks.map { it.ordinal }.distinct().size == chunks.size) {
            "Knowledge chunk ordinals must be unique within a source"
        }
        require(chunks.all { it.content.isNotBlank() && it.charStart >= 0 && it.charEnd >= it.charStart }) {
            "Knowledge chunks must contain valid text ranges"
        }

        return database.withTransaction {
            val current = sourceDao.getById(scopedSource.id)
                ?: return@withTransaction false
            if (!isSameKnowledgeIndexRevision(current, scopedSource)) {
                return@withTransaction false
            }

            val now = System.currentTimeMillis()
            sourceDao.upsert(
                current.copy(
                    status = STATUS_INDEXED,
                    indexedAt = now,
                    errorMessage = null,
                    updatedAt = now,
                )
            )
            deleteFtsRowsForSource(current.id)
            chunkDao.deleteBySource(current.id)
            if (chunks.isNotEmpty()) {
                chunkDao.insertAll(chunks)
                chunks.forEach { chunk ->
                    db.execSQL(
                        "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
                        arrayOf(chunk.content, chunk.id, chunk.sourceId),
                    )
                }
            }
            true
        }
    }

    suspend fun markIndexingFailed(source: KnowledgeSourceEntity, message: String): Boolean {
        val expected = source.withNormalizedScope()
        return database.withTransaction {
            val current = sourceDao.getById(expected.id)
                ?: return@withTransaction false
            if (!isSameKnowledgeIndexRevision(current, expected)) {
                return@withTransaction false
            }

            sourceDao.upsert(
                current.copy(
                    status = STATUS_FAILED,
                    indexedAt = null,
                    errorMessage = message.take(MAX_ERROR_MESSAGE_CHARS),
                    updatedAt = System.currentTimeMillis(),
                )
            )
            deleteFtsRowsForSource(current.id)
            chunkDao.deleteBySource(current.id)
            true
        }
    }

    suspend fun deleteSource(sourceId: String): Boolean = database.withTransaction {
        deleteFtsRowsForSource(sourceId)
        sourceDao.deleteById(sourceId) > 0
    }

    suspend fun deleteWorkspacePath(workspaceId: String, sourceUri: String, recursive: Boolean) {
        val prefix = if (recursive) sourceUri.trimEnd('/') + "/" else null
        sourceDao.getByWorkspace(workspaceId)
            .filter { source -> source.sourceUri == sourceUri || (prefix != null && source.sourceUri.startsWith(prefix)) }
            .forEach { source -> deleteSource(source.id) }
    }

    /**
     * Searches knowledge with guarded validation: chat sources (source_uri like 'chatfile://%')
     * are only returned if a corresponding managed_files row still exists.
     * Workspace sources are only returned if their workspace still exists.
     */
    suspend fun searchGuarded(
        query: String,
        workspaceId: String? = null,
        limit: Int = DEFAULT_SEARCH_LIMIT,
        conversationId: String? = null,
    ): List<KnowledgeSearchResult> = withContext(Dispatchers.IO) {
        val normalizedQuery = query.trim().take(MAX_QUERY_CHARS)
        if (normalizedQuery.isEmpty()) return@withContext emptyList()
        val safeLimit = limit.coerceIn(1, MAX_SEARCH_LIMIT)
        val scopeKeys = knowledgeSearchScopeKeys(workspaceId, conversationId)
        // Never suspend for a remote embedding call after reading FTS rows. Both retrieval
        // strategies then observe one database snapshot while revisions are published atomically.
        val queryVector = embedQuery(normalizedQuery)
        database.withTransaction {
            val lexical = searchFtsGuarded(normalizedQuery, scopeKeys, safeLimit)
            val semantic = queryVector?.let { searchSemanticGuarded(it, scopeKeys, safeLimit) }.orEmpty()
            if (semantic.isEmpty()) return@withTransaction lexical
            val fused = LinkedHashMap<String, Pair<Double, KnowledgeSearchResult>>()
            fun addRanked(results: List<KnowledgeSearchResult>) {
                results.forEachIndexed { index, result ->
                    val contribution = 1.0 / (60.0 + index + 1)
                    val previous = fused[result.chunkId]
                    fused[result.chunkId] = ((previous?.first ?: 0.0) + contribution) to result
                }
            }
            addRanked(semantic)
            addRanked(lexical)
            fused.values.sortedByDescending { it.first }.take(safeLimit).map { it.second }
        }
    }

    private fun searchFtsGuarded(normalizedQuery: String, scopeKeys: Pair<String, String>, safeLimit: Int): List<KnowledgeSearchResult> {
        val strictQuery = buildFtsMatchQuery(normalizedQuery, ::simpleQuery)
        val fallbackQuery = buildFtsFallbackMatchQuery(normalizedQuery, ::simpleQuery)
        val matchQueries = listOfNotNull(strictQuery, fallbackQuery).distinct()
        if (matchQueries.isEmpty()) return emptyList()
        for (matchQuery in matchQueries) {
            val results = mutableListOf<KnowledgeSearchResult>()
            db.query(
                """
                SELECT c.id, c.source_id, c.ordinal, c.content, c.char_start, c.char_end,
                       c.page_number, s.display_name, s.source_uri, s.workspace_id,
                       simple_snippet(knowledge_chunks_fts, 0, '[', ']', '…', 24)
                FROM knowledge_chunks_fts JOIN knowledge_chunks AS c ON c.id = knowledge_chunks_fts.chunk_id
                JOIN knowledge_sources AS s ON s.id = c.source_id
                WHERE knowledge_chunks_fts MATCH ? AND s.status = '$STATUS_INDEXED'
                  AND s.scope_key IN (?, ?)
                  AND (s.source_uri NOT LIKE 'chatfile://%' OR EXISTS (SELECT 1 FROM managed_files mf WHERE mf.id = CAST(REPLACE(s.source_uri, 'chatfile://', '') AS INTEGER)))
                  AND (s.workspace_id IS NULL OR EXISTS (SELECT 1 FROM workspaces w WHERE w.id = s.workspace_id))
                ORDER BY knowledge_chunks_fts.rank LIMIT ?
                """.trimIndent(),
                arrayOf<Any>(matchQuery, scopeKeys.first, scopeKeys.second, safeLimit),
            ).use { cursor ->
                while (cursor.moveToNext()) results += KnowledgeSearchResult(
                    chunkId = cursor.getString(0), sourceId = cursor.getString(1), ordinal = cursor.getInt(2),
                    content = cursor.getString(3), charStart = cursor.getInt(4), charEnd = cursor.getInt(5),
                    pageNumber = if (cursor.isNull(6)) null else cursor.getInt(6), displayName = cursor.getString(7),
                    sourceUri = cursor.getString(8), workspaceId = if (cursor.isNull(9)) null else cursor.getString(9), snippet = cursor.getString(10),
                )
            }
            if (results.isNotEmpty()) return results
        }
        return emptyList()
    }

    private fun searchSemanticGuarded(queryVector: KnowledgeQueryVector, scopeKeys: Pair<String, String>, safeLimit: Int): List<KnowledgeSearchResult> {
        val scored = ArrayList<Pair<String, Float>>()
        db.query(
            """
            SELECT c.id, c.embedding FROM knowledge_chunks AS c JOIN knowledge_sources AS s ON s.id = c.source_id
            WHERE c.embedding_model_key = ? AND c.embedding_dimension = ? AND c.embedding IS NOT NULL
              AND s.status = '$STATUS_INDEXED' AND s.scope_key IN (?, ?)
              AND (s.source_uri NOT LIKE 'chatfile://%' OR EXISTS (SELECT 1 FROM managed_files mf WHERE mf.id = CAST(REPLACE(s.source_uri, 'chatfile://', '') AS INTEGER)))
              AND (s.workspace_id IS NULL OR EXISTS (SELECT 1 FROM workspaces w WHERE w.id = s.workspace_id))
            ORDER BY s.updated_at DESC, c.ordinal ASC LIMIT ?
            """.trimIndent(),
            arrayOf<Any>(queryVector.modelKey, queryVector.values.size, scopeKeys.first, scopeKeys.second, MAX_SEMANTIC_CANDIDATES),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val vector = decodeKnowledgeEmbedding(cursor.getBlob(1) ?: continue) ?: continue
                val score = cosineSimilarity(queryVector.values, vector) ?: continue
                scored += cursor.getString(0) to score
            }
        }
        val topIds = scored.sortedByDescending { it.second }.take((safeLimit * 4).coerceIn(24, MAX_SEMANTIC_RESULTS)).map { it.first }
        if (topIds.isEmpty()) return emptyList()
        val placeholders = topIds.joinToString(",") { "?" }
        val results = HashMap<String, KnowledgeSearchResult>(topIds.size)
        db.query(
            """
            SELECT c.id, c.source_id, c.ordinal, c.content, c.char_start, c.char_end,
                   c.page_number, s.display_name, s.source_uri, s.workspace_id, substr(c.content, 1, 240)
            FROM knowledge_chunks AS c JOIN knowledge_sources AS s ON s.id = c.source_id
            WHERE c.id IN ($placeholders) AND s.status = '$STATUS_INDEXED' AND s.scope_key IN (?, ?)
              AND (s.source_uri NOT LIKE 'chatfile://%' OR EXISTS (SELECT 1 FROM managed_files mf WHERE mf.id = CAST(REPLACE(s.source_uri, 'chatfile://', '') AS INTEGER)))
              AND (s.workspace_id IS NULL OR EXISTS (SELECT 1 FROM workspaces w WHERE w.id = s.workspace_id))
            """.trimIndent(),
            (topIds + listOf(scopeKeys.first, scopeKeys.second)).toTypedArray(),
        ).use { cursor ->
            while (cursor.moveToNext()) results[cursor.getString(0)] = KnowledgeSearchResult(
                chunkId = cursor.getString(0), sourceId = cursor.getString(1), ordinal = cursor.getInt(2),
                content = cursor.getString(3), charStart = cursor.getInt(4), charEnd = cursor.getInt(5),
                pageNumber = if (cursor.isNull(6)) null else cursor.getInt(6), displayName = cursor.getString(7),
                sourceUri = cursor.getString(8), workspaceId = if (cursor.isNull(9)) null else cursor.getString(9), snippet = cursor.getString(10),
            )
        }
        return topIds.mapNotNull(results::get).take(safeLimit)
    }

    /**
     * Reconciles knowledge sources and managed files:
     * - Removes INDEXED sources where the underlying file no longer exists
     *   (chat sources: managed_files row missing; workspace sources: workspace missing)
     * - Removes managed_files rows where the physical file no longer exists
     * Returns counts of cleaned sources and orphaned managed files.
     */
    suspend fun reconcile(): ReconcileResult = reconcile(appContext)

    /** Reconcile with explicit context (for coordinator). */
    internal suspend fun reconcile(context: Context): ReconcileResult = withContext(Dispatchers.IO) {
        val result = database.withTransaction {
            var cleanedSources = 0
            var orphanedManagedFiles = 0

            suspend fun deleteSourceRows(source: KnowledgeSourceEntity) {
                deleteFtsRowsForSource(source.id)
                chunkDao.deleteBySource(source.id)
                sourceDao.deleteById(source.id)
            }

            // Remove sources whose managed-file row or workspace owner is already missing.
            sourceDao.getOrphanedChatSources().forEach { source ->
                deleteSourceRows(source)
                cleanedSources++
            }
            sourceDao.getOrphanedWorkspaceSources().forEach { source ->
                deleteSourceRows(source)
                cleanedSources++
            }

            // A physical file can disappear while its managed_files row remains.
            // Remove every scoped Knowledge source for that file in this same transaction.
            managedFileDao.getAll().forEach { entity ->
                val file = File(context.filesDir, entity.relativePath)
                if (!file.exists()) {
                    sourceDao.getBySourceUri("chatfile://${entity.id}").forEach { source ->
                        deleteSourceRows(source)
                        cleanedSources++
                    }
                    managedFileDao.deleteById(entity.id)
                    orphanedManagedFiles++
                }
            }

            ReconcileResult(cleanedSources, orphanedManagedFiles)
        }
        cleanupOrphanedManualFiles(context)
        result
    }

    /**
     * Repairs interrupted manual-source deletion/import cleanup without touching recent files.
     * A grace period prevents racing a manual import that has written its file but has not
     * committed the corresponding source row yet.
     */
    private suspend fun cleanupOrphanedManualFiles(context: Context) {
        val filesRoot = context.filesDir.canonicalFile
        val directory = File(filesRoot, "knowledge_manual").canonicalFile
        if (directory.parentFile != filesRoot || !directory.isDirectory) return
        val referencedUris = sourceDao.getManualSourceUris().toHashSet()
        val cutoff = System.currentTimeMillis() - MANUAL_ORPHAN_GRACE_PERIOD_MS
        directory.listFiles()?.forEach { file ->
            val id = file.name.removeSuffix(".txt")
            if (!file.name.endsWith(".txt") || !id.matches(MANUAL_SOURCE_ID_PATTERN) || !file.isFile) {
                return@forEach
            }
            val canonicalFile = file.canonicalFile
            val modifiedAt = file.lastModified()
            if (canonicalFile.parentFile != directory || modifiedAt <= 0L || modifiedAt > cutoff) {
                return@forEach
            }
            if ("manual://$id" !in referencedUris) {
                file.delete()
            }
        }
    }

    private fun simpleQuery(text: String): String =
        db.query("SELECT simple_query(?)", arrayOf(text)).use {
            if (it.moveToFirst()) it.getString(0).orEmpty() else ""
        }

    private fun KnowledgeSourceEntity.withNormalizedScope(): KnowledgeSourceEntity =
        copy(scopeKey = workspaceId?.let(::knowledgeScopeKey) ?: scopeKey)

    /** Deletes FTS rows for a source. Internal for coordinator access. */
    internal fun deleteFtsRowsForSource(sourceId: String) {
        db.execSQL(
            "DELETE FROM knowledge_chunks_fts WHERE source_id = ?",
            arrayOf(sourceId),
        )
    }

    /** Builds workspace source URI. Internal for coordinator access. */
    internal fun workspaceSourceUri(
        workspaceId: String,
        area: me.rerere.workspace.WorkspaceStorageArea,
        path: String
    ): String = "workspace://${workspaceId}/${area.name}/${path.trimStart('/')}"

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_INDEXED = "INDEXED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_UNSUPPORTED = "UNSUPPORTED"

        private const val DEFAULT_SEARCH_LIMIT = 8
        private const val MAX_SEARCH_LIMIT = 20
        private const val MAX_QUERY_CHARS = 512
        private const val MAX_SEMANTIC_CANDIDATES = 1_500
        private const val MAX_SEMANTIC_RESULTS = 80
        private const val MAX_ERROR_MESSAGE_CHARS = 500
        private const val MANUAL_ORPHAN_GRACE_PERIOD_MS = 24L * 60L * 60L * 1_000L
        private val MANUAL_SOURCE_ID_PATTERN = Regex("[A-Za-z0-9-]{36}")
    }
}