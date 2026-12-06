package me.rerere.rikkahub.data.repository

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import me.rerere.ai.provider.EmbeddingGenerationParams
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.db.entity.KnowledgeChunkEntity
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.sqrt

private const val TAG = "KnowledgeEmbedding"
private const val EMBEDDING_BATCH_SIZE = 16
private const val MAX_EMBEDDING_DIMENSIONS = 2_048

data class KnowledgeQueryVector(val modelKey: String, val values: FloatArray)

internal fun encodeKnowledgeEmbedding(values: List<Float>): ByteArray {
    require(values.isNotEmpty() && values.size <= MAX_EMBEDDING_DIMENSIONS)
    require(values.all { it.isFinite() })
    return ByteBuffer.allocate(values.size * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        .apply { values.forEach { putFloat(it) } }.array()
}

internal fun decodeKnowledgeEmbedding(bytes: ByteArray): FloatArray? {
    if (bytes.isEmpty() || bytes.size % Float.SIZE_BYTES != 0) return null
    val dimensions = bytes.size / Float.SIZE_BYTES
    if (dimensions !in 1..MAX_EMBEDDING_DIMENSIONS) return null
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    return FloatArray(dimensions) { buffer.float }.takeIf { values -> values.all { it.isFinite() } }
}

internal fun cosineSimilarity(left: FloatArray, right: FloatArray): Float? {
    if (left.isEmpty() || left.size != right.size) return null
    var dot = 0.0
    var leftNorm = 0.0
    var rightNorm = 0.0
    for (index in left.indices) {
        val a = left[index].toDouble()
        val b = right[index].toDouble()
        if (!a.isFinite() || !b.isFinite()) return null
        dot += a * b
        leftNorm += a * a
        rightNorm += b * b
    }
    if (leftNorm <= 0.0 || rightNorm <= 0.0) return null
    return (dot / (sqrt(leftNorm) * sqrt(rightNorm))).toFloat().takeIf { it.isFinite() }
}

class KnowledgeEmbeddingService(
    private val providerManager: ProviderManager,
    private val settingsStore: SettingsStore,
) {
    private data class Selection(val provider: ProviderSetting.OpenAI, val model: Model, val modelKey: String)

    private suspend fun resolveSelection(): Selection? {
        val settings = settingsStore.awaitLoaded()
        val modelId = settings.knowledgeEmbeddingModelId ?: return null
        val configured = settings.providers.filterIsInstance<ProviderSetting.OpenAI>()
            .filter { it.enabled }.asSequence()
            .flatMap { provider -> provider.models.asSequence().filter { it.id == modelId }.map { provider to it } }
            .firstOrNull() ?: error("The selected Knowledge embedding model is no longer available")
        val model = configured.second
        require(model.type == ModelType.EMBEDDING) { "The selected Knowledge model is not an embedding model" }
        val provider = model.findProvider(settings.providers) as? ProviderSetting.OpenAI
            ?: error("Knowledge embeddings currently require an OpenAI-compatible provider")
        require(provider.enabled) { "The selected embedding provider is disabled" }
        val fingerprintInput = listOf(provider.id.toString(), provider.baseUrl.trimEnd('/'), model.modelId).joinToString("\n")
        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(fingerprintInput.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return Selection(provider, model, fingerprint)
    }

    suspend fun isCurrent(chunks: List<KnowledgeChunkEntity>): Boolean {
        if (chunks.isEmpty()) return false
        val selection = try { resolveSelection() } catch (error: CancellationException) { throw error }
        catch (_: Exception) { return false } ?: return true
        return chunks.all { chunk ->
            val dimension = chunk.embeddingDimension
            chunk.embeddingModelKey == selection.modelKey && chunk.embedding != null &&
                dimension != null && dimension in 1..MAX_EMBEDDING_DIMENSIONS &&
                chunk.embedding.size == dimension * Float.SIZE_BYTES
        }
    }

    suspend fun embedChunks(chunks: List<KnowledgeChunkEntity>): List<KnowledgeChunkEntity> {
        if (chunks.isEmpty()) return chunks
        val selection = try { resolveSelection() } catch (error: CancellationException) { throw error }
        catch (error: Exception) {
            Log.w(TAG, "Embedding configuration unavailable (" + error.javaClass.simpleName + "); keeping FTS index")
            return chunks
        } ?: return chunks
        return try {
            val provider = providerManager.getProviderByType(selection.provider)
            val embedded = ArrayList<KnowledgeChunkEntity>(chunks.size)
            for (batch in chunks.chunked(EMBEDDING_BATCH_SIZE)) {
                currentCoroutineContext().ensureActive()
                val result = provider.generateEmbedding(
                    selection.provider,
                    EmbeddingGenerationParams(
                        model = selection.model, input = batch.map { it.content },
                        customHeaders = selection.model.customHeaders, customBody = selection.model.customBodies,
                    ),
                )
                require(result.embeddings.size == batch.size) { "Embedding provider returned an invalid vector count" }
                val dimensions = result.embeddings.firstOrNull()?.size ?: error("Embedding provider returned no vectors")
                require(dimensions in 1..MAX_EMBEDDING_DIMENSIONS) { "Embedding dimension exceeds the ARMv7 storage limit" }
                require(result.embeddings.all { it.size == dimensions }) { "Embedding provider returned inconsistent dimensions" }
                batch.zip(result.embeddings).forEach { (chunk, vector) ->
                    embedded += chunk.copy(
                        embedding = encodeKnowledgeEmbedding(vector),
                        embeddingModelKey = selection.modelKey,
                        embeddingDimension = dimensions,
                    )
                }
            }
            embedded
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) {
            Log.w(TAG, "Embedding generation failed (" + error.javaClass.simpleName + "); keeping FTS index")
            chunks
        }
    }

    suspend fun embedQuery(text: String): KnowledgeQueryVector? {
        val selection = try { resolveSelection() } catch (error: CancellationException) { throw error }
        catch (error: Exception) {
            Log.w(TAG, "Query embedding configuration unavailable (" + error.javaClass.simpleName + "); using FTS")
            return null
        } ?: return null
        return try {
            val result = providerManager.getProviderByType(selection.provider).generateEmbedding(
                selection.provider,
                EmbeddingGenerationParams(
                    model = selection.model, input = listOf(text),
                    customHeaders = selection.model.customHeaders, customBody = selection.model.customBodies,
                ),
            )
            val vector = result.embeddings.singleOrNull() ?: error("Embedding provider returned an invalid query vector count")
            require(vector.size in 1..MAX_EMBEDDING_DIMENSIONS && vector.all { it.isFinite() })
            KnowledgeQueryVector(selection.modelKey, vector.toFloatArray())
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) {
            Log.w(TAG, "Query embedding failed (" + error.javaClass.simpleName + "); using FTS")
            null
        }
    }
}
