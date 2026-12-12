package me.rerere.rikkahub.data.files

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.net.toFile
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import me.rerere.rikkahub.data.ai.mcp.McpOAuthNetworkPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.common.android.Logging
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.repository.FilesRepository
import me.rerere.rikkahub.data.repository.KnowledgeFileLifecycle
import me.rerere.rikkahub.utils.exportImage
import me.rerere.rikkahub.utils.exportImageFile
import me.rerere.rikkahub.utils.getActivity
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class ChatFileAttachment(val uri: String, val mimeType: String?)

class FilesManager(
    private val context: Context,
    private val repository: FilesRepository,
    private val appScope: AppScope,
    private val knowledgeFileLifecycle: KnowledgeFileLifecycle,
) {
    companion object {
        private const val TAG = "FilesManager"
        private const val MAX_FILE_BYTES = 50L * 1024 * 1024
        private const val MAX_IMAGE_BYTES = 20L * 1024 * 1024
        private const val MAX_IMAGE_BASE64_CHARS = ((MAX_IMAGE_BYTES + 2) / 3) * 4
        private const val IMAGE_CONNECT_TIMEOUT_MS = 15_000
        private const val IMAGE_READ_TIMEOUT_MS = 20_000
        private const val MAX_IMAGE_REDIRECTS = 5
        private val IMAGE_HTTP_CLIENT = McpOAuthNetworkPolicy.newPublicOnlyClient(
            OkHttpClient.Builder()
                .connectTimeout(IMAGE_CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(IMAGE_READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .callTimeout(60, TimeUnit.SECONDS)
                .build()
        )
    }

    suspend fun saveManagedFromUri(
        folder: String,
        uri: Uri,
        displayName: String? = null,
        mimeType: String? = null,
    ): ManagedFileEntity = withContext(Dispatchers.IO) {
        val resolvedName = displayName ?: getFileNameFromUri(uri) ?: "file"
        val resolvedMime = mimeType ?: getFileMimeType(uri) ?: "application/octet-stream"
        val target = createTargetFile(folder, resolvedName, resolvedMime)
        try {
            val input = requireNotNull(context.contentResolver.openInputStream(uri)) {
                "Unable to open selected file"
            }
            input.use {
                target.outputStream().use { output -> copyToBounded(it, output, MAX_FILE_BYTES) }
            }
            createManagedFileEntity(
                folder = folder,
                file = target,
                displayName = resolvedName,
                mimeType = resolvedMime,
            )
        } catch (error: Throwable) {
            target.delete()
            throw error
        }
    }

    suspend fun saveManagedFromBytes(
        folder: String,
        bytes: ByteArray,
        displayName: String,
        mimeType: String = "application/octet-stream",
    ): ManagedFileEntity = withContext(Dispatchers.IO) {
        require(bytes.size.toLong() <= MAX_FILE_BYTES) { "File exceeds the 50 MiB limit" }
        val target = createTargetFile(folder, displayName, mimeType)
        target.writeBytes(bytes)
        createManagedFileEntity(
            folder = folder,
            file = target,
            displayName = displayName,
            mimeType = mimeType,
        )
    }

    suspend fun saveManagedText(
        folder: String,
        text: String,
        displayName: String = "pasted_text.txt",
        mimeType: String = "text/plain",
    ): ManagedFileEntity = withContext(Dispatchers.IO) {
        require(isUtf8WithinLimit(text, MAX_FILE_BYTES)) { "Text file exceeds the 50 MiB limit" }
        val target = createTargetFile(folder, displayName, mimeType)
        target.writeText(text)
        createManagedFileEntity(
            folder = folder,
            file = target,
            displayName = displayName,
            mimeType = mimeType,
        )
    }

    fun observe(folder: String = FileFolders.UPLOAD): Flow<List<ManagedFileEntity>> =
        repository.listByFolder(folder)

    suspend fun list(folder: String = FileFolders.UPLOAD): List<ManagedFileEntity> =
        repository.listByFolder(folder).first()

    suspend fun get(id: Long): ManagedFileEntity? = repository.getById(id)

    suspend fun getByRelativePath(relativePath: String): ManagedFileEntity? = repository.getByPath(relativePath)

    /** Resolve only managed files inside the app's Chat upload directory. */
    suspend fun getManagedChatFile(uri: Uri): ManagedFileEntity? = withContext(Dispatchers.IO) {
        if (uri.scheme != "file") return@withContext null
        val file = runCatching { uri.toFile().canonicalFile }.getOrNull() ?: return@withContext null
        val uploadDirectory = File(context.filesDir, FileFolders.UPLOAD).canonicalFile
        if (!file.isFile || file.parentFile != uploadDirectory) return@withContext null
        val relativePath = getRelativePathInFilesDir(file) ?: return@withContext null
        var entity = repository.getByPath(relativePath)
        if (entity == null) {
            // trackManagedFile() may insert the same row while this folder scan runs.
            try {
                syncFolder(FileFolders.UPLOAD)
            } catch (_: android.database.sqlite.SQLiteConstraintException) {
                // The concurrent tracker won the unique-path insert.
            }
            entity = repository.getByPath(relativePath)
        }
        entity?.takeIf {
            it.folder == FileFolders.UPLOAD &&
                runCatching { getFile(it).canonicalFile == file }.getOrDefault(false)
        }
    }

    fun getFile(entity: ManagedFileEntity): File =
        File(context.filesDir, entity.relativePath)

    fun createChatFilesByContents(uris: List<Uri>): List<Uri> =
        createChatFilesByContentsWithMime(uris).map { it.uri.toUri() }

    fun createChatFilesByContentsWithMime(uris: List<Uri>): List<ChatFileAttachment> {
        val newAttachments = mutableListOf<ChatFileAttachment>()
        val dir = context.filesDir.resolve(FileFolders.UPLOAD)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        uris.forEach { uri ->
            var partialFile: File? = null
            runCatching {
                val sourceName = getFileNameFromUri(uri) ?: uri.lastPathSegment ?: "file"
                val sourceMime = getFileMimeType(uri)
                val file = FileUtils.createUniqueFile(dir, fileName = { buildUuidFileName(sourceName, sourceMime) })
                // Assign only after exclusive creation: cleanup must never delete a pre-existing file.
                partialFile = file
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: error("Failed to open input stream for $uri")
                inputStream.use { input ->
                    file.outputStream().use { output ->
                        copyToBounded(input, output, MAX_FILE_BYTES)
                    }
                }
                val guessedMime = sourceMime ?: guessMimeType(file, sourceName)
                trackManagedFile(
                    folder = FileFolders.UPLOAD,
                    file = file,
                    displayName = sourceName,
                    mimeType = guessedMime
                )
                newAttachments.add(ChatFileAttachment(file.toUri().toString(), sourceMime))
            }.onFailure {
                partialFile?.delete()
                it.printStackTrace()
                Log.e(TAG, "createChatFilesByContents: Failed to save file from $uri", it)
                Logging.log(
                    TAG,
                    "createChatFilesByContents: Failed to save file from $uri ${it.message} | ${it.stackTraceToString()}"
                )
            }
        }
        return newAttachments
    }

    fun createChatFilesByByteArrays(
        byteArrays: List<ByteArray>,
        displayName: String = "image.png",
        mimeType: String = "image/png",
    ): List<Uri> {
        val newUris = mutableListOf<Uri>()
        val dir = context.filesDir.resolve(FileFolders.UPLOAD)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        byteArrays.forEach { byteArray ->
            require(byteArray.size.toLong() <= MAX_FILE_BYTES) { "File exceeds the 50 MiB limit" }
            val file = FileUtils.createUniqueFile(dir, fileName = { buildUuidFileName(displayName, mimeType) })
            try {
                file.outputStream().use { outputStream ->
                    outputStream.write(byteArray)
                }
            } catch (error: Throwable) {
                file.delete()
                throw error
            }
            val newUri = file.toUri()
            trackManagedFile(
                folder = FileFolders.UPLOAD,
                file = file,
                displayName = displayName,
                mimeType = mimeType
            )
            newUris.add(newUri)
        }
        return newUris
    }

    @OptIn(ExperimentalEncodingApi::class)
    suspend fun convertBase64ImagePartToLocalFile(message: UIMessage): UIMessage =
        withContext(Dispatchers.IO) {
            message.copy(
                parts = message.parts.map { part ->
                    when (part) {
                        is UIMessagePart.Image -> {
                            if (part.url.startsWith("data:image")) {
                                val encoded = part.url.substringAfter("base64,")
                                require(encoded.length.toLong() <= MAX_IMAGE_BASE64_CHARS) {
                                    "Image exceeds the 20 MiB limit"
                                }
                                val sourceByteArray = Base64.decode(encoded.toByteArray())
                                val bitmap = decodeImageBitmap(sourceByteArray)
                                val byteArray = FileUtils.compressBitmapToPng(bitmap)
                                val urls = createChatFilesByByteArrays(listOf(byteArray))
                                Log.i(
                                    TAG,
                                    "convertBase64ImagePartToLocalFile: convert base64 img to ${urls.joinToString(", ")}"
                                )
                                part.copy(
                                    url = urls.first().toString(),
                                )
                            } else {
                                part
                            }
                        }

                        else -> part
                    }
                }
            )
        }

    fun deleteChatFiles(uris: List<Uri>) {
        appScope.launch(Dispatchers.IO) {
            uris.filter { it.scheme == "file" }.forEach { uri ->
                val file = runCatching { uri.toFile().canonicalFile }.getOrNull() ?: return@forEach
                val path = getRelativePathInFilesDir(file) ?: return@forEach
                val entity = repository.getByPath(path)
                if (entity?.folder == FileFolders.UPLOAD) {
                    knowledgeFileLifecycle.deleteChatAttachment(entity.id)
                } else {
                    val existed = file.exists()
                    val deleted = !existed || runCatching { file.delete() }.getOrDefault(false)
                    if (shouldRemoveManagedFileRecord(existed, deleted)) repository.deleteByPath(path)
                }
            }
        }
    }

    suspend fun countChatFiles(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val dir = context.filesDir.resolve(FileFolders.UPLOAD)
        if (!dir.exists()) {
            return@withContext Pair(0, 0)
        }
        val files = dir.listFiles() ?: return@withContext Pair(0, 0)
        val count = files.size
        val size = files.sumOf { it.length() }
        Pair(count, size)
    }

    fun createChatTextFile(text: String): UIMessagePart.Document {
        require(isUtf8WithinLimit(text, MAX_FILE_BYTES)) {
            "Text file exceeds the 50 MiB limit"
        }
        val dir = context.filesDir.resolve(FileFolders.UPLOAD)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val fileName = buildUuidFileName(displayName = "pasted_text.txt", mimeType = "text/plain")
        val file = dir.resolve(fileName)
        file.writeText(text)
        trackManagedFile(
            folder = FileFolders.UPLOAD,
            file = file,
            displayName = "pasted_text.txt",
            mimeType = "text/plain"
        )
        return UIMessagePart.Document(
            url = file.toUri().toString(),
            fileName = "pasted_text.txt",
            mime = "text/plain"
        )
    }

    fun getImagesDir(): File {
        val dir = context.filesDir.resolve("images")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun createImageFileFromBase64(base64Data: String, filePath: String): File {
        val data = if (base64Data.startsWith("data:image")) {
            base64Data.substringAfter("base64,")
        } else {
            base64Data
        }

        require(data.length.toLong() <= MAX_IMAGE_BASE64_CHARS) { "Image exceeds the 20 MiB limit" }
        val byteArray = Base64.decode(data.toByteArray())
        require(byteArray.size.toLong() <= MAX_IMAGE_BYTES) { "Image exceeds the 20 MiB limit" }
        val file = File(filePath)
        file.parentFile?.mkdirs()
        file.writeBytes(byteArray)
        return file
    }

    fun listImageFiles(): List<File> {
        val imagesDir = getImagesDir()
        return imagesDir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in listOf("png", "jpg", "jpeg", "webp") }
            ?.toList()
            ?: emptyList()
    }

    private fun decodeImageBitmap(bytes: ByteArray): android.graphics.Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        requireImageDimensionsWithinLimit(bounds.outWidth, bounds.outHeight)
        return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
            "Unsupported or invalid image data"
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    suspend fun saveMessageImage(activityContext: Context, image: String) = withContext(Dispatchers.IO) {
        val activity = requireNotNull(activityContext.getActivity()) { "Activity not found" }
        when {
            image.startsWith("data:image") -> {
                val encoded = image.substringAfter("base64,")
                require(encoded.length.toLong() <= MAX_IMAGE_BASE64_CHARS) {
                    "Image exceeds the 20 MiB limit"
                }
                val byteArray = Base64.decode(encoded.toByteArray())
                val bitmap = decodeImageBitmap(byteArray)
                activityContext.exportImage(activity, bitmap)
            }

            image.startsWith("file:") -> {
                val file = image.toUri().toFile()
                require(file.length() <= MAX_IMAGE_BYTES) { "Image exceeds the 20 MiB limit" }
                activityContext.exportImageFile(activity, file)
            }

            image.startsWith("/") -> {
                val file = File(image)
                require(file.length() <= MAX_IMAGE_BYTES) { "Image exceeds the 20 MiB limit" }
                activityContext.exportImageFile(activity, file)
            }

            else -> {
                val bytes = downloadImageBytes(image)
                val bitmap = decodeImageBitmap(bytes)
                activityContext.exportImage(activity, bitmap)
            }
        }
    }

    private fun downloadImageBytes(initialUrl: String): ByteArray {
        var currentUrl = initialUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid image URL")
        for (redirectCount in 0..MAX_IMAGE_REDIRECTS) {
            require(currentUrl.isHttps) {
                "Image downloads require HTTPS"
            }
            require(currentUrl.username.isEmpty() && currentUrl.password.isEmpty()) {
                "Image URL must not contain credentials"
            }

            var nextUrl: HttpUrl? = null
            var downloaded: ByteArray? = null
            val request = Request.Builder().url(currentUrl).get().build()
            IMAGE_HTTP_CLIENT.newCall(request).execute().use { response ->
                if (response.code in 300..399) {
                    require(redirectCount < MAX_IMAGE_REDIRECTS) { "Too many image redirects" }
                    val location = requireNotNull(response.header("Location")) {
                        "Image redirect has no Location header"
                    }
                    val resolved = requireNotNull(currentUrl.resolve(location)) {
                        "Invalid image redirect URL"
                    }
                    require(resolved.isHttps) {
                        "Image redirects require HTTPS"
                    }
                    require(resolved.username.isEmpty() && resolved.password.isEmpty()) {
                        "Image redirect URL must not contain credentials"
                    }
                    nextUrl = resolved
                } else {
                    require(response.code == 200) {
                        "Image download failed with HTTP ${response.code}"
                    }
                    val body = requireNotNull(response.body) { "Image response has no body" }
                    val contentLength = body.contentLength()
                    require(contentLength < 0 || contentLength <= MAX_IMAGE_BYTES) {
                        "Image exceeds the 20 MiB limit"
                    }
                    downloaded = body.byteStream().use { input ->
                        val output = ByteArrayOutputStream()
                        copyToBounded(input, output, MAX_IMAGE_BYTES)
                        output.toByteArray()
                    }
                }
            }
            val redirect = nextUrl
            if (redirect != null) {
                currentUrl = redirect
            } else {
                return requireNotNull(downloaded) { "Image download returned no content" }
            }
        }
        throw IOException("Too many image redirects")
    }

    suspend fun syncFolder(folder: String = FileFolders.UPLOAD): SyncResult = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, folder)
        val diskFiles = if (dir.exists()) {
            dir.listFiles()?.filter { it.isFile }
                ?: return@withContext SyncResult(inserted = 0, removed = 0)
        } else {
            emptyList()
        }

        // 磁盘 -> 数据库：补录尚未登记的文件
        var inserted = 0
        val diskRelativePaths = HashSet<String>()
        diskFiles.forEach { file ->
            val relativePath = "${folder}/${file.name}"
            diskRelativePaths.add(relativePath)
            val existing = repository.getByPath(relativePath)
            if (existing == null) {
                val now = System.currentTimeMillis()
                val displayName = file.name
                val mimeType = guessMimeType(file, displayName)
                repository.insert(
                    ManagedFileEntity(
                        folder = folder,
                        relativePath = relativePath,
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = file.length(),
                        createdAt = file.lastModified().takeIf { it > 0 } ?: now,
                        updatedAt = now,
                    )
                )
                inserted += 1
            }
        }

        // 数据库 -> 磁盘：清理文件已不存在的孤儿记录
        var removed = 0
        repository.listByFolder(folder).first().forEach { entity ->
            if (entity.relativePath !in diskRelativePaths && !getFile(entity).isFile) {
                if (folder == FileFolders.UPLOAD) {
                    knowledgeFileLifecycle.removeMissingChatAttachment(entity.id)
                    removed++
                } else removed += repository.deleteByPath(entity.relativePath)
            }
        }

        SyncResult(inserted = inserted, removed = removed)
    }

    suspend fun delete(id: Long, deleteFromDisk: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        val entity = repository.getById(id) ?: return@withContext false
        if (deleteFromDisk) {
            val file = getFile(entity)
            val existed = file.exists()
            val deleted = !existed || runCatching { file.delete() }.getOrDefault(false)
            if (!shouldRemoveManagedFileRecord(existed, deleted)) return@withContext false
        }
        if (entity.folder == FileFolders.UPLOAD) {
            knowledgeFileLifecycle.deleteChatAttachment(id)
            true
        } else repository.deleteById(id) > 0
    }

    suspend fun deleteAll(folder: String = FileFolders.UPLOAD): Boolean = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, folder)
        val entries = dir.listFiles()
        if (dir.exists() && entries == null) {
            return@withContext false
        }

        var allDeletedFromDisk = true
        entries.orEmpty().forEach { entry ->
            if (!runCatching { entry.deleteRecursively() }.getOrDefault(false)) {
                allDeletedFromDisk = false
            }
        }

        val entities = repository.listByFolder(folder).first()
        if (allDeletedFromDisk) {
            if (folder == FileFolders.UPLOAD) entities.forEach { knowledgeFileLifecycle.deleteChatAttachment(it.id) }
            else repository.deleteByFolder(folder)
            return@withContext true
        }
        entities.forEach { entity ->
            if (!getFile(entity).exists()) {
                if (folder == FileFolders.UPLOAD) knowledgeFileLifecycle.removeMissingChatAttachment(entity.id)
                else repository.deleteById(entity.id)
            }
        }
        false
    }

    suspend fun deleteOlderThan(
        folder: String = FileFolders.UPLOAD,
        cutoffMillis: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        var allDeleted = true
        repository.listByFolder(folder).first()
            .filter { it.createdAt < cutoffMillis }
            .forEach { entity ->
                val file = getFile(entity)
                val deletedFromDisk = !file.exists() || runCatching {
                    file.deleteRecursively()
                }.getOrDefault(false)

                if (deletedFromDisk) {
                    if (folder == FileFolders.UPLOAD) knowledgeFileLifecycle.deleteChatAttachment(entity.id)
                    else if (repository.deleteById(entity.id) == 0) allDeleted = false
                } else {
                    allDeleted = false
                }
            }
        allDeleted
    }

    private fun createTargetFile(folder: String, displayName: String, mimeType: String?): File {
        val dir = File(context.filesDir, folder)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return File(dir, FileUtils.buildUuidFileName(displayName = displayName, mimeType = mimeType))
    }

    private fun buildUuidFileName(displayName: String?, mimeType: String?): String =
        FileUtils.buildUuidFileName(displayName, mimeType)

    private suspend fun createManagedFileEntity(
        folder: String,
        file: File,
        displayName: String,
        mimeType: String,
    ): ManagedFileEntity {
        val now = System.currentTimeMillis()
        return repository.insert(
            ManagedFileEntity(
                folder = folder,
                relativePath = buildRelativePath(folder, file),
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = file.length(),
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    private fun trackManagedFile(folder: String, file: File, displayName: String, mimeType: String) {
        val relativePath = buildRelativePath(folder, file)
        appScope.launch(Dispatchers.IO) {
            runCatching {
                val existing = repository.getByPath(relativePath)
                if (existing != null) {
                    return@runCatching
                }
                val now = System.currentTimeMillis()
                repository.insert(
                    ManagedFileEntity(
                        folder = folder,
                        relativePath = relativePath,
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = file.length(),
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            }.onFailure {
                Log.e(TAG, "trackManagedFile: Failed to track file ${file.absolutePath}", it)
                Logging.log(
                    TAG,
                    "trackManagedFile: Failed to track file ${file.absolutePath} ${it.message} | ${it.stackTraceToString()}"
                )
            }
        }
    }

    private fun buildRelativePath(folder: String, file: File): String =
        FileUtils.buildRelativePath(folder, file)

    private fun getRelativePathInFilesDir(file: File): String? =
        FileUtils.getRelativePathInFilesDir(context.filesDir, file)

    fun getFileNameFromUri(uri: Uri): String? =
        FileUtils.getFileNameFromUri(context, uri)

    fun getFileMimeType(uri: Uri): String? =
        FileUtils.getFileMimeType(context, uri)

    private fun guessMimeType(file: File, fileName: String): String =
        FileUtils.guessMimeType(file, fileName)
}

private fun isUtf8WithinLimit(value: String, maximumBytes: Long): Boolean {
    var total = 0L
    var index = 0
    while (index < value.length) {
        val character = value[index]
        val bytes = when {
            character.code <= 0x7F -> 1
            character.code <= 0x7FF -> 2
            character.isHighSurrogate() && index + 1 < value.length && value[index + 1].isLowSurrogate() -> {
                index++
                4
            }
            else -> 3
        }
        total += bytes
        if (total > maximumBytes) return false
        index++
    }
    return true
}

private fun copyToBounded(
    input: java.io.InputStream,
    output: java.io.OutputStream,
    maximumBytes: Long,
) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        if (total > maximumBytes) {
            throw IOException("File exceeds the ${maximumBytes / (1024 * 1024)} MiB limit")
        }
        output.write(buffer, 0, count)
    }
}

data class SyncResult(
    val inserted: Int,
    val removed: Int,
)

object FileFolders {
    const val UPLOAD = "upload"
    const val SKILLS = "skills"
    const val BUILTIN_SKILLS = "builtin_skills"
    const val FONTS = "fonts"
    const val TOOL_OUTPUTS = "tool_outputs"
    const val MEDIA_CREATION = "media_creation"
}

suspend fun FilesManager.saveUploadFromUri(
    uri: Uri,
    displayName: String? = null,
    mimeType: String? = null,
): ManagedFileEntity = saveManagedFromUri(
    folder = FileFolders.UPLOAD,
    uri = uri,
    displayName = displayName,
    mimeType = mimeType,
)

suspend fun FilesManager.saveUploadFromBytes(
    bytes: ByteArray,
    displayName: String,
    mimeType: String = "application/octet-stream",
): ManagedFileEntity = saveManagedFromBytes(
    folder = FileFolders.UPLOAD,
    bytes = bytes,
    displayName = displayName,
    mimeType = mimeType,
)

suspend fun FilesManager.saveUploadText(
    text: String,
    displayName: String = "pasted_text.txt",
    mimeType: String = "text/plain",
): ManagedFileEntity = saveManagedText(
    folder = FileFolders.UPLOAD,
    text = text,
    displayName = displayName,
    mimeType = mimeType,
)
