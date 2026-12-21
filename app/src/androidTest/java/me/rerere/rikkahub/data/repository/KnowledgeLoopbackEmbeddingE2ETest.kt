package me.rerere.rikkahub.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.utils.JsonInstant
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class KnowledgeLoopbackEmbeddingE2ETest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var directory: File
    private lateinit var database: AppDatabase
    private lateinit var repository: KnowledgeRepository

    @Before
    fun setUp() {
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "knowledge-loopback-").toFile()
        database = AppDatabaseFactory.create(context, File(directory, "database").absolutePath)
        repository = KnowledgeRepository(database, context) { null }
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        directory.deleteRecursively()
    }

    @Test
    fun loopbackEmbeddingProviderIndexesAndRetrievesMarkdownFixture(): Unit = runBlocking {
        val fixture = File(directory, "source.md").apply {
            writeText("# Loopback Knowledge\n\nNeedle source passage. " + "context ".repeat(180), Charsets.UTF_8)
        }
        val extracted = extractKnowledgeText(fixture, "md")
        val source = KnowledgeSourceEntity(
            id = UUID.randomUUID().toString(),
            sourceUri = "fixture://${fixture.name}",
            workspaceId = null,
            scopeKey = "",
            displayName = fixture.name,
            mimeType = "text/markdown",
            sizeBytes = fixture.length(),
            contentSha256 = "synthetic-fixture",
            status = KnowledgeRepository.STATUS_PENDING,
            indexedAt = null,
            errorMessage = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
        ServerSocket(0).use { server ->
            server.soTimeout = 10_000
            val serverJob = async(Dispatchers.IO) {
                server.accept().use { socket ->
                    socket.soTimeout = 10_000
                    val input = BufferedInputStream(socket.getInputStream())
                    val headerBytes = ByteArrayOutputStream()
                    var state = 0
                    while (state != 4) {
                        val next = input.read()
                        check(next >= 0) { "Client closed before HTTP headers completed" }
                        headerBytes.write(next)
                        state = when (state) {
                            0 -> if (next == 13) 1 else 0
                            1 -> if (next == 10) 2 else if (next == 13) 1 else 0
                            2 -> if (next == 13) 3 else 0
                            else -> if (next == 10) 4 else if (next == 13) 1 else 0
                        }
                    }
                    val headers = headerBytes.toString(Charsets.ISO_8859_1.name())
                    val contentLength = headers.lineSequence()
                        .firstOrNull { it.startsWith("Content-Length:", true) }
                        ?.substringAfter(':')?.trim()?.toInt() ?: error("Missing Content-Length")
                    val body = ByteArray(contentLength)
                    var offset = 0
                    while (offset < body.size) {
                        val count = input.read(body, offset, body.size - offset)
                        check(count > 0) { "Incomplete embedding request body" }
                        offset += count
                    }
                    val request = JsonInstant.parseToJsonElement(body.toString(Charsets.UTF_8)).jsonObject
                    val vectorCount = request["input"]!!.jsonArray.size
                    val vectors = buildJsonArray {
                        repeat(vectorCount) {
                            add(buildJsonObject {
                                put("embedding", JsonArray(listOf(JsonPrimitive(1.0), JsonPrimitive(0.0))))
                            })
                        }
                    }
                    val responseBody = buildJsonObject { put("data", vectors) }.toString()
                    val responseBytes = responseBody.toByteArray(Charsets.UTF_8)
                    val responseHeaders = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${responseBytes.size}\r\nConnection: close\r\n\r\n"
                    socket.getOutputStream().apply {
                        write(responseHeaders.toByteArray(Charsets.US_ASCII))
                        write(responseBytes)
                        flush()
                    }
                }
            }
            val embedder = KnowledgeChunkEmbedder { chunks ->
                val payload = buildJsonObject {
                    put("input", JsonArray(chunks.map { JsonPrimitive(it.content) }))
                }.toString()
                val response = withContext(Dispatchers.IO) {
                    OkHttpClient().newCall(
                        Request.Builder()
                            .url("http://127.0.0.1:${server.localPort}/v1/embeddings")
                            .post(payload.toRequestBody("application/json".toMediaType()))
                            .build()
                    ).execute()
                }
                response.use {
                    check(it.isSuccessful) { "Loopback embedding provider returned HTTP ${it.code}" }
                    val vectorsFromServer = JsonInstant.parseToJsonElement(it.body!!.string()).jsonObject["data"]!!.jsonArray
                        .map { item -> item.jsonObject["embedding"]!!.jsonArray.map { value -> value.jsonPrimitive.content.toFloat() } }
                    require(vectorsFromServer.size == chunks.size)
                    chunks.zip(vectorsFromServer).map { (chunk, vector) ->
                        chunk.copy(
                            embedding = encodeKnowledgeEmbedding(vector),
                            embeddingModelKey = "loopback-model",
                            embeddingDimension = vector.size,
                        )
                    }
                }
            }
            val indexed = publishGlobalKnowledgeText(source, extracted, null, repository, embedder)
            serverJob.await()
            assertEquals(KnowledgeRepository.STATUS_INDEXED, indexed.status)
            val results = KnowledgeRepository(database, context) {
                KnowledgeQueryVector("loopback-model", floatArrayOf(1f, 0f))
            }.searchGuarded("needle", limit = 8)
            assertTrue(results.any { it.content.contains("Needle source passage") })
            assertTrue(results.any { it.sourceUri == source.sourceUri })
            assertTrue(repository.getChunks(source.id).all { it.embeddingModelKey == "loopback-model" })
        }
    }
}
