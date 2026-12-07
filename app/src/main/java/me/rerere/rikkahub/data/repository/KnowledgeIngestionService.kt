package me.rerere.rikkahub.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Html
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import me.rerere.rikkahub.data.ai.mcp.McpOAuthNetworkPolicy
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import android.util.Log
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import me.rerere.document.DocxParser
import me.rerere.document.EpubParser
import me.rerere.document.PdfParser
import me.rerere.document.PptxParser
import me.rerere.rikkahub.data.db.entity.KnowledgeChunkEntity
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.workspace.WorkspaceFileEntry
import me.rerere.workspace.WorkspaceStorageArea
import java.io.File
import java.security.MessageDigest
import java.util.UUID

internal fun chunkKnowledgeText(sourceId: String, text: String): List<KnowledgeChunkEntity> {
    val chunks = mutableListOf<KnowledgeChunkEntity>()
    var start = 0
    var ordinal = 0
    while (start < text.length && chunks.size < MAX_KNOWLEDGE_CHUNKS_PER_SOURCE) {
        var end = (start + KNOWLEDGE_CHUNK_CHARS).coerceAtMost(text.length)
        if (end < text.length) {
            val paragraphBreak = text.lastIndexOf("\n\n", end)
            if (paragraphBreak > start + KNOWLEDGE_CHUNK_CHARS / 2) end = paragraphBreak
        }
        val content = text.substring(start, end).trim()
        if (content.isNotBlank()) {
            val actualStart = text.indexOf(content, start).takeIf { it >= 0 } ?: start
            chunks += KnowledgeChunkEntity(
                id = UUID.randomUUID().toString(),
                sourceId = sourceId,
                ordinal = ordinal++,
                content = content,
                charStart = actualStart,
                charEnd = actualStart + content.length,
                pageNumber = null,
                tokenEstimate = (content.length + 3) / 4,
            )
        }
        if (end >= text.length) break
        start = (end - KNOWLEDGE_CHUNK_OVERLAP_CHARS).coerceAtLeast(start + 1)
    }
    require(chunks.isNotEmpty()) { "No indexable text was extracted" }
    return chunks
}

internal data class WorkspaceKnowledgeFileLocation(
    val workspaceId: String,
    val area: WorkspaceStorageArea,
    val path: String,
)

internal fun parseWorkspaceKnowledgeFileLocation(
    workspaceId: String?,
    sourceUri: String,
): WorkspaceKnowledgeFileLocation? {
    val id = workspaceId?.takeIf { it.isNotBlank() } ?: return null
    val prefix = "workspace://$id/"
    if (!sourceUri.startsWith(prefix)) return null
    val relativePath = sourceUri.removePrefix(prefix)
    val areaName = relativePath.substringBefore('/')
    val path = relativePath.substringAfter('/', missingDelimiterValue = "")
    val area = runCatching { WorkspaceStorageArea.valueOf(areaName) }.getOrNull() ?: return null
    if (path.isBlank()) return null
    return WorkspaceKnowledgeFileLocation(id, area, path)
}

internal data class ChatKnowledgeFileLocation(
    val conversationId: String,
    val fileId: Long,
)

internal fun parseChatKnowledgeFileLocation(
    scopeKey: String,
    sourceUri: String,
): ChatKnowledgeFileLocation? {
    val conversationId = scopeKey.removePrefix("conversation:")
        .takeIf { scopeKey.startsWith("conversation:") && it.isNotBlank() } ?: return null
    val fileId = sourceUri.removePrefix("chatfile://")
        .takeIf { sourceUri.startsWith("chatfile://") }
        ?.toLongOrNull()
        ?.takeIf { it > 0 } ?: return null
    return ChatKnowledgeFileLocation(conversationId, fileId)
}

private const val KNOWLEDGE_CHUNK_CHARS = 1_200
private const val KNOWLEDGE_CHUNK_OVERLAP_CHARS = 160
private const val MAX_KNOWLEDGE_CHUNKS_PER_SOURCE = 2_000

internal fun isSupportedKnowledgeFileName(fileName: String): Boolean =
    fileName.substringAfterLast('.', "").lowercase() in KNOWLEDGE_SUPPORTED_EXTENSIONS

private val KNOWLEDGE_SUPPORTED_EXTENSIONS = setOf(
    "pdf", "docx", "pptx", "epub",
    "txt", "md", "markdown", "csv", "json", "xml", "html", "htm", "log",
    "yaml", "yml", "kt", "java", "py", "js", "ts", "css", "sql", "sh",
    "toml", "properties",
)

data class KnowledgeReembeddingProgress(
    val totalChunks: Int,
    val completedChunks: Int,
    val processedSources: Int,
    val totalSources: Int,
    val failedSources: Int,
    val skippedSources: Int,
)

data class KnowledgeReembeddingResult(
    val totalChunks: Int,
    val embeddedChunks: Int,
    val processedSources: Int,
    val failedSources: Int,
    val skippedSources: Int,
)

class KnowledgeIngestionService(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val knowledgeRepository: KnowledgeRepository,
    private val filesManager: FilesManager,
    private val embeddingService: KnowledgeEmbeddingService,
) {
    private val cacheDir = File(context.cacheDir, "knowledge_ingestion")

    suspend fun reembedStoredSources(
        onProgress: suspend (KnowledgeReembeddingProgress) -> Unit,
    ): KnowledgeReembeddingResult {
        val modelKey = embeddingService.selectedModelKey()
        val sources = knowledgeRepository.getIndexedSources()
        val totalChunks = sources.sumOf { knowledgeRepository.countStaleEmbeddings(it.id, modelKey) }
        var completedChunks = 0
        var failedSources = 0
        var skippedSources = 0
        var processedSources = 0
        onProgress(KnowledgeReembeddingProgress(totalChunks, completedChunks, 0, sources.size, failedSources, skippedSources))

        for (source in sources) {
            currentCoroutineContext().ensureActive()
            var sourceFailed = false
            var sourceSkipped = false
            try {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val inputs = knowledgeRepository.getEmbeddingInputs(source.id, modelKey, REEMBED_BATCH_SIZE)
                    if (inputs.isEmpty()) break
                    val updates = embeddingService.embedStoredBatch(inputs, modelKey)
                    if (!knowledgeRepository.updateEmbeddingBatch(source, modelKey, updates)) {
                        sourceSkipped = true
                        break
                    }
                    completedChunks += updates.size
                    onProgress(KnowledgeReembeddingProgress(
                        totalChunks, completedChunks, processedSources, sources.size,
                        failedSources, skippedSources,
                    ))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                sourceFailed = true
                Log.w(TAG, "Knowledge re-embedding failed for source " + source.id + " (" + error.javaClass.simpleName + ")")
            }
            if (sourceFailed) failedSources++
            if (sourceSkipped) skippedSources++
            processedSources++
            onProgress(KnowledgeReembeddingProgress(
                totalChunks, completedChunks, processedSources, sources.size,
                failedSources, skippedSources,
            ))
        }
        return KnowledgeReembeddingResult(
            totalChunks = totalChunks,
            embeddedChunks = completedChunks,
            processedSources = processedSources,
            failedSources = failedSources,
            skippedSources = skippedSources,
        )
    }
    private val remoteImportClient = McpOAuthNetworkPolicy.newPublicOnlyClient(
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(60, TimeUnit.SECONDS).build()
    )

    suspend fun importManualText(title: String, content: String): KnowledgeSourceEntity = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Manual note" }.take(180)
        val cleanContent = content.trim()
        require(cleanContent.isNotBlank()) { "Knowledge text cannot be empty" }
        require(cleanContent.length <= MAX_TEXT_FILE_BYTES) { "Knowledge text exceeds the 2 MiB limit" }
        require('\u0000' !in cleanContent) { "Knowledge text contains invalid null characters" }
        val id = UUID.randomUUID().toString()
        val sourceFile = File(context.filesDir, "knowledge_manual/$id.txt")
        sourceFile.parentFile?.mkdirs()
        sourceFile.writeText(cleanContent, Charsets.UTF_8)
        indexExternalText("manual://$id", cleanTitle, "text/plain", cleanContent)
    }

    suspend fun reindexManualSource(source: KnowledgeSourceEntity): KnowledgeSourceEntity = withContext(Dispatchers.IO) {
        require(source.sourceUri.startsWith("manual://")) { "Source is not a manual Knowledge note" }
        val id = source.sourceUri.removePrefix("manual://")
        require(id.matches(Regex("[A-Za-z0-9-]{36}"))) { "Invalid manual Knowledge source ID" }
        val sourceFile = File(context.filesDir, "knowledge_manual/$id.txt").canonicalFile
        val manualDirectory = File(context.filesDir, "knowledge_manual").canonicalFile
        require(sourceFile.parentFile == manualDirectory && sourceFile.isFile) { "Manual Knowledge content is missing" }
        indexExternalText(source.sourceUri, source.displayName, "text/plain", sourceFile.readText(Charsets.UTF_8))
    }

    fun deleteManualSourceFile(source: KnowledgeSourceEntity) {
        if (!source.sourceUri.startsWith("manual://")) return
        val id = source.sourceUri.removePrefix("manual://")
        if (!id.matches(Regex("[A-Za-z0-9-]{36}"))) return
        val directory = File(context.filesDir, "knowledge_manual").canonicalFile
        val file = File(directory, "$id.txt").canonicalFile
        if (file.parentFile == directory) file.delete()
    }

    /** Releases the persisted read grant retained for an imported Storage Access Framework document. */
    suspend fun releaseImportedDocumentPermission(source: KnowledgeSourceEntity) = withContext(Dispatchers.IO) {
        if (!source.sourceUri.startsWith("content://")) return@withContext
        val uri = Uri.parse(source.sourceUri)
        try {
            val resolver = context.contentResolver
            val hasPersistedReadGrant = resolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission
            }
            if (hasPersistedReadGrant) {
                resolver.releasePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        } catch (error: Exception) {
            Log.w(TAG, "Unable to release persisted Knowledge document permission (" + error.javaClass.simpleName + ")")
        }
    }

    suspend fun importRemoteSource(rawUrl: String): KnowledgeSourceEntity = withContext(Dispatchers.IO) {
        val url = rawUrl.trim().toHttpUrlOrNull() ?: error("Enter a valid HTTPS URL")
        require(url.isHttps && url.username.isEmpty() && url.password.isEmpty()) { "Only public HTTPS URLs are supported" }
        val sensitiveQuery = url.queryParameterNames.any { name ->
            val key = name.lowercase()
            listOf("token", "api_key", "apikey", "secret", "auth", "password", "signature").any(key::contains)
        }
        require(!sensitiveQuery) { "Remove credentials from the URL before importing; use a public link" }
        if (url.host.equals("github.com", ignoreCase = true) && url.pathSegments.size >= 2) {
            return@withContext importGitHubRepository(url)
        }
        val (body, mimeType) = fetchRemoteText(url, "text/html,text/plain,application/xhtml+xml")
        val text = if (mimeType.contains("html", ignoreCase = true)) Html.fromHtml(body, Html.FROM_HTML_MODE_COMPACT).toString() else body
        val pathName = url.encodedPath.substringAfterLast('/').takeIf { it.isNotBlank() } ?: url.host
        indexExternalText(url.toString(), pathName, mimeType, text)
    }

    suspend fun reindexRemoteSource(source: KnowledgeSourceEntity): KnowledgeSourceEntity = withContext(Dispatchers.IO) {
        when {
            source.sourceUri.startsWith("github://") -> {
                val parts = source.sourceUri.removePrefix("github://").split('/')
                require(parts.size == 2) { "Invalid GitHub Knowledge source" }
                importGitHubRepository(("https://github.com/" + parts[0] + "/" + parts[1]).toHttpUrlOrNull()!!)
            }
            source.sourceUri.startsWith("https://") -> importRemoteSource(source.sourceUri)
            else -> error("Unsupported remote Knowledge source")
        }
    }

    private suspend fun importGitHubRepository(url: HttpUrl): KnowledgeSourceEntity {
        val owner = url.pathSegments[0]
        val repository = url.pathSegments[1].removeSuffix(".git")
        require(owner.matches(Regex("[A-Za-z0-9_.-]{1,100}")) && repository.matches(Regex("[A-Za-z0-9_.-]{1,100}"))) {
            "Invalid GitHub repository URL"
        }
        val apiUrl = ("https://api.github.com/repos/" + owner + "/" + repository + "/readme").toHttpUrlOrNull()
            ?: error("Invalid GitHub README endpoint")
        val (text, mimeType) = fetchRemoteText(apiUrl, "application/vnd.github.raw+json")
        return indexExternalText("github://" + owner + "/" + repository, "$owner/$repository README", mimeType, text)
    }

    private fun fetchRemoteText(url: HttpUrl, accept: String): Pair<String, String> {
        var current = url
        var redirects = 0
        while (true) {
            require(current.isHttps && current.username.isEmpty() && current.password.isEmpty()) { "Remote imports must remain on HTTPS" }
            val request = Request.Builder().url(current).header("Accept", accept)
                .header("User-Agent", "RikkaHub-Knowledge-Importer").build()
            val response = remoteImportClient.newCall(request).execute()
            try {
                if (response.isRedirect) {
                    require(redirects < 5) { "Remote import exceeded the redirect limit" }
                    val location = response.header("Location") ?: error("Redirect has no Location header")
                    current = current.resolve(location) ?: error("Invalid redirect target")
                    redirects++
                    continue
                }
                if (!response.isSuccessful) error("Remote import failed with HTTP " + response.code)
                val body = response.body ?: error("Remote response is empty")
                val mime = body.contentType()?.toString().orEmpty()
                require(mime.contains("text/", true) || mime.contains("html", true) ||
                    mime.contains("json", true) || mime.contains("github.raw", true) || mime.isBlank()) {
                    "Remote URL did not return a text document"
                }
                val output = ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_REMOTE_TEXT_BYTES) { "Remote document exceeds the 2 MiB import limit" }
                        output.write(buffer, 0, count)
                    }
                }
                val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                return output.toByteArray().toString(charset) to mime
            } finally {
                response.close()
            }
        }
    }

    private suspend fun indexExternalText(sourceUri: String, displayName: String, mimeType: String, rawText: String): KnowledgeSourceEntity =
        withContext(Dispatchers.IO) {
            val text = rawText.trim()
            require(text.isNotBlank()) { "No readable text was found at the source URL" }
            require(text.length <= MAX_TEXT_FILE_BYTES) { "Imported text exceeds the 2 MiB limit" }
            require('\u0000' !in text) { "Imported text contains invalid null characters" }
            val bytes = text.toByteArray(Charsets.UTF_8)
            val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val existing = knowledgeRepository.getSourceByUri(sourceUri)
            if (existing?.contentSha256 == sha256 && existing.status == KnowledgeRepository.STATUS_INDEXED) {
                if (embeddingService.isCurrent(existing.id, knowledgeRepository::hasCurrentEmbeddings)) return@withContext existing
            }
            val now = System.currentTimeMillis()
            val source = KnowledgeSourceEntity(
                id = existing?.id ?: UUID.randomUUID().toString(), sourceUri = sourceUri,
                workspaceId = null, scopeKey = "", displayName = displayName.take(180),
                mimeType = mimeType.ifBlank { "text/plain" }, sizeBytes = bytes.size.toLong(),
                contentSha256 = sha256, status = KnowledgeRepository.STATUS_PENDING,
                indexedAt = null, errorMessage = null, createdAt = existing?.createdAt ?: now, updatedAt = now,
            )
            try {
                val chunks = embeddingService.embedChunks(chunkKnowledgeText(source.id, text))
                check(knowledgeRepository.replaceGlobalIndexedContent(source, chunks, existing)) { "Remote Knowledge source changed before indexing completed" }
                knowledgeRepository.getSource(source.id) ?: error("Remote Knowledge source disappeared")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                knowledgeRepository.recordGlobalIndexFailure(source, existing, error.message ?: "Remote Knowledge indexing failed")
                throw error
            }
        }

    suspend fun importDocument(uri: Uri): KnowledgeSourceEntity = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.takeIf { it.isNotBlank() } ?: "Imported document"
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val extension = displayName.substringAfterLast('.', "").lowercase()
        require(isSupportedKnowledgeFileName(displayName)) { "Unsupported Knowledge file type: .$extension" }
        val temporaryFile = File.createTempFile("import-", ".$extension", cacheDir.apply { mkdirs() })
        try {
            val input = resolver.openInputStream(uri) ?: error("Unable to open the selected document")
            input.use { source ->
                temporaryFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_INDEX_FILE_BYTES) { "Knowledge document exceeds the 64 MiB limit" }
                        output.write(buffer, 0, count)
                    }
                }
            }
            require(temporaryFile.length() > 0L) { "Selected document is empty" }
            val sha256 = temporaryFile.sha256()
            val sourceUri = uri.toString()
            val existing = knowledgeRepository.getSourceByUri(sourceUri)
            if (existing?.contentSha256 == sha256 && existing.status == KnowledgeRepository.STATUS_INDEXED) {
                if (embeddingService.isCurrent(existing.id, knowledgeRepository::hasCurrentEmbeddings)) return@withContext existing
            }
            val now = System.currentTimeMillis()
            val source = KnowledgeSourceEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                sourceUri = sourceUri,
                workspaceId = null,
                scopeKey = "",
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = temporaryFile.length(),
                contentSha256 = sha256,
                status = KnowledgeRepository.STATUS_PENDING,
                indexedAt = null,
                errorMessage = null,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            try {
                val text = extractText(temporaryFile, extension)
                val chunks = embeddingService.embedChunks(chunkKnowledgeText(source.id, text))
                currentCoroutineContext().ensureActive()
                check(knowledgeRepository.replaceGlobalIndexedContent(source, chunks, existing)) { "The imported document changed before indexing completed" }
                knowledgeRepository.getSource(source.id) ?: error("Imported Knowledge source disappeared")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                knowledgeRepository.recordGlobalIndexFailure(source, existing, error.message ?: "Document indexing failed")
                throw error
            }
        } finally {
            temporaryFile.delete()
        }
    }

    suspend fun reindexImportedDocument(source: KnowledgeSourceEntity): KnowledgeSourceEntity {
        require(source.sourceUri.startsWith("content://")) { "Source is not an imported Android document" }
        return importDocument(Uri.parse(source.sourceUri))
    }

    suspend fun indexWorkspaceFile(workspaceId: String, area: WorkspaceStorageArea, entry: WorkspaceFileEntry): KnowledgeSourceEntity =
        withContext(Dispatchers.IO) {
            require(!entry.isDirectory) { "Folders cannot be indexed" }
            require(entry.sizeBytes in 0..MAX_INDEX_FILE_BYTES) { "File exceeds the 64 MiB indexing limit" }
            val extension = entry.name.substringAfterLast('.', "").lowercase()
            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
            val sourceUri = workspaceSourceUri(workspaceId, area, entry.path)
            val existing = knowledgeRepository.getSourceByUri(sourceUri, workspaceId)
            val temporaryFile = File.createTempFile("source-", ".tmp", cacheDir.apply { mkdirs() })
            try {
                temporaryFile.outputStream().use { output ->
                    workspaceRepository.exportFile(workspaceId, area, entry.path, output)
                }
                currentCoroutineContext().ensureActive()
                val actualSize = temporaryFile.length()
                require(actualSize in 1..MAX_INDEX_FILE_BYTES) { "Exported file is empty or exceeds the 64 MiB indexing limit" }
                val sha256 = temporaryFile.sha256()
                if (existing?.contentSha256 == sha256 && existing.status == KnowledgeRepository.STATUS_INDEXED) {
                    if (embeddingService.isCurrent(existing.id, knowledgeRepository::hasCurrentEmbeddings)) return@withContext existing
                }
                val now = System.currentTimeMillis()
                val source = KnowledgeSourceEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    sourceUri = sourceUri,
                    workspaceId = workspaceId,
                    scopeKey = workspaceId,
                    displayName = entry.name,
                    mimeType = mimeType,
                    sizeBytes = actualSize,
                    contentSha256 = sha256,
                    status = KnowledgeRepository.STATUS_PENDING,
                    indexedAt = null,
                    errorMessage = null,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                )
                try {
                    val text = extractText(temporaryFile, extension)
                    val chunks = embeddingService.embedChunks(chunkKnowledgeText(source.id, text))
                    currentCoroutineContext().ensureActive()
                    check(knowledgeRepository.replaceWorkspaceIndexedContent(source, chunks, existing)) {
                        "The Workspace or source changed while it was being indexed; retry indexing"
                    }
                    knowledgeRepository.getSource(source.id)
                        ?: error("Indexed source disappeared before it could be verified")
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    knowledgeRepository.recordWorkspaceIndexFailure(
                        source,
                        existing,
                        error.message ?: "Document extraction failed",
                    )
                    throw error
                }
            } finally {
                temporaryFile.delete()
            }
        }

    /**
     * Index local files attached to a Chat conversation. Each source is scoped to
     * its originating conversation, never to the global Knowledge scope.
     */
    suspend fun indexChatAttachments(conversationId: String, attachmentUris: Collection<String>) {
        if (conversationId.isBlank() || attachmentUris.isEmpty()) return
        for (uri in attachmentUris.distinct()) {
            try {
                val managedFile = filesManager.getManagedChatFile(Uri.parse(uri)) ?: continue
                indexChatFile(conversationId, managedFile)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Chat attachment indexing failed (${error.javaClass.simpleName})")
            }
        }
    }

    suspend fun reindexChatSource(source: KnowledgeSourceEntity): KnowledgeSourceEntity {
        require(source.workspaceId == null) { "Chat source must not have a Workspace owner" }
        val location = parseChatKnowledgeFileLocation(source.scopeKey, source.sourceUri)
            ?: error("Knowledge source is not a valid Chat attachment")
        val managedFile = filesManager.get(location.fileId)
            ?: error("Original Chat attachment no longer exists")
        require(managedFile.folder == FileFolders.UPLOAD) { "Chat source is outside the upload store" }
        return indexChatFile(location.conversationId, managedFile)
    }

    /** Index a single chat attachment. Internal for coordinator access. */
    internal suspend fun indexChatFile(
        conversationId: String,
        managedFile: ManagedFileEntity,
    ): KnowledgeSourceEntity = withContext(Dispatchers.IO) {
        require(managedFile.folder == FileFolders.UPLOAD) { "Only managed Chat uploads can be indexed" }
        val file = filesManager.getFile(managedFile).canonicalFile
        val uploadDirectory = File(context.filesDir, FileFolders.UPLOAD).canonicalFile
        require(file.isFile && file.parentFile == uploadDirectory) {
            "Chat attachment is missing or outside the managed upload directory"
        }
        require(file.length() in 1..MAX_INDEX_FILE_BYTES) {
            "Chat attachment is empty or exceeds the 64 MiB indexing limit"
        }
        val sourceUri = "chatfile://${managedFile.id}"
        val scopeKey = knowledgeConversationScopeKey(conversationId)
        val existing = knowledgeRepository.getSourceByUriInScope(sourceUri, scopeKey)
        val extension = managedFile.displayName.substringAfterLast('.', "").lowercase()
        val temporaryFile = File.createTempFile("chat-source-", ".tmp", cacheDir.apply { mkdirs() })
        try {
            file.inputStream().buffered().use { input ->
                temporaryFile.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            currentCoroutineContext().ensureActive()
            val actualSize = temporaryFile.length()
            require(actualSize in 1..MAX_INDEX_FILE_BYTES) {
                "Chat attachment is empty or exceeds the 64 MiB indexing limit"
            }
            val sha256 = temporaryFile.sha256()
            if (existing?.contentSha256 == sha256 && existing.status == KnowledgeRepository.STATUS_UNSUPPORTED) {
                return@withContext existing
            }
            if (existing?.contentSha256 == sha256 && existing.status == KnowledgeRepository.STATUS_INDEXED) {
                if (embeddingService.isCurrent(existing.id, knowledgeRepository::hasCurrentEmbeddings)) return@withContext existing
            }

            val source = KnowledgeSourceEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                sourceUri = sourceUri,
                workspaceId = null,
                scopeKey = scopeKey,
                displayName = managedFile.displayName,
                mimeType = managedFile.mimeType,
                sizeBytes = actualSize,
                contentSha256 = sha256,
                status = KnowledgeRepository.STATUS_PENDING,
                indexedAt = null,
                errorMessage = null,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            )
            if (!isSupportedKnowledgeFileName(managedFile.displayName)) {
                check(
                    knowledgeRepository.markConversationSourceUnsupported(
                        source = source,
                        expectedPreviousSource = existing,
                        message = "Unsupported Knowledge format: .${extension.ifBlank { "unknown" }}",
                        conversationId = conversationId,
                    )
                ) { "The Chat source changed while its format was being checked" }
                return@withContext knowledgeRepository.getSource(source.id)
                    ?: error("Unsupported Chat source disappeared before it could be verified")
            }
            try {
                val text = extractText(temporaryFile, extension)
                val chunks = embeddingService.embedChunks(chunkKnowledgeText(source.id, text))
                currentCoroutineContext().ensureActive()
                check(
                    knowledgeRepository.replaceConversationIndexedContent(
                        source,
                        chunks,
                        existing,
                        conversationId,
                    )
                ) {
                    "The Chat source changed while it was being indexed; retry indexing"
                }
                knowledgeRepository.getSource(source.id)
                    ?: error("Indexed Chat source disappeared before it could be verified")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                knowledgeRepository.recordConversationIndexFailure(
                    source = source,
                    expectedPreviousSource = existing,
                    message = error.message ?: "Chat document extraction failed",
                    conversationId = conversationId,
                )
                throw error
            }
        } finally {
            temporaryFile.delete()
        }
    }

    suspend fun reindexWorkspaceSource(source: KnowledgeSourceEntity): KnowledgeSourceEntity {
        val location = parseWorkspaceKnowledgeFileLocation(source.workspaceId, source.sourceUri)
            ?: error("Knowledge source is not a valid Workspace file")
        val entry = workspaceRepository.getFileEntry(
            location.workspaceId,
            location.area,
            location.path,
        )
        return indexWorkspaceFile(location.workspaceId, location.area, entry)
    }

    suspend fun deleteWorkspacePath(workspaceId: String, area: WorkspaceStorageArea, path: String, recursive: Boolean) {
        knowledgeRepository.deleteWorkspacePath(
            workspaceId = workspaceId,
            sourceUri = workspaceSourceUri(workspaceId, area, path),
            recursive = recursive,
        )
    }

    private fun extractText(file: File, extension: String): String {
        val extracted = when (extension) {
            "pdf" -> PdfParser.parserPdf(file)
            "docx" -> DocxParser.parse(file)
            "pptx" -> PptxParser.parse(file)
            "epub" -> EpubParser.parse(file)
            in TEXT_EXTENSIONS -> {
                require(file.length() <= MAX_TEXT_FILE_BYTES) { "Text document exceeds the 2 MiB extraction limit" }
                file.readText(Charsets.UTF_8)
            }
            else -> error("Unsupported knowledge document type: .$extension")
        }
        require('\u0000' !in extracted) { "The file does not contain valid UTF-8 text" }
        val cleaned = extracted.lineSequence()
            .filterNot { it.contains("[Failed to extract text from this page:") }
            .joinToString("\n")
            .replace(Regex("(?m)^---Page \\d+:\\s*$"), "")
            .replace(Regex("(?m)^## Slide \\d+\\s*$"), "")
            .trim()
        require(cleaned.isNotBlank()) { "No readable text was found in the document" }
        val errorPrefixes = listOf("Error parsing", "Unable to find ", "Unable to read ", "No slides found ", "No readable content found ")
        require(errorPrefixes.none { cleaned.contains(it, ignoreCase = true) }) {
            "The document parser could not extract readable content"
        }
        return cleaned
    }

    private fun workspaceSourceUri(workspaceId: String, area: WorkspaceStorageArea, path: String): String =
        "workspace://${workspaceId}/${area.name}/${path.trimStart('/')}"

    private fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "KnowledgeIngestionService"
        private const val MAX_INDEX_FILE_BYTES = 64L * 1024 * 1024
        private const val MAX_TEXT_FILE_BYTES = 2L * 1024 * 1024
        private const val MAX_REMOTE_TEXT_BYTES = 2 * 1024 * 1024
        private const val REEMBED_BATCH_SIZE = 16
        private val TEXT_EXTENSIONS = KNOWLEDGE_SUPPORTED_EXTENSIONS - setOf("pdf", "docx", "pptx", "epub")
    }
}