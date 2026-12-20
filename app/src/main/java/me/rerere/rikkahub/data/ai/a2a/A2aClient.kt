package me.rerere.rikkahub.data.ai.a2a

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URI
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

@Serializable
data class A2aSkill(
    val id: String,
    val name: String,
    val description: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class A2aCapabilities(
    val streaming: Boolean = false,
    val pushNotifications: Boolean = false,
    val stateTransitionHistory: Boolean = false,
)

@Serializable
data class A2aAgentCard(
    val name: String,
    val url: String,
    val capabilities: A2aCapabilities,
    val skills: List<A2aSkill>,
    val description: String = "",
    val version: String = "",
) {
    fun validate(): A2aAgentCard {
        require(name.isNotBlank()) { "Agent Card name is required" }
        val endpoint = URI(url)
        require(endpoint.scheme.equals("https", true) || endpoint.scheme.equals("http", true)) {
            "Agent Card URL must use HTTP or HTTPS"
        }
        require(!endpoint.host.isNullOrBlank() && endpoint.userInfo == null && endpoint.fragment == null) {
            "Agent Card URL is invalid"
        }
        require(skills.isNotEmpty() && skills.all { it.id.isNotBlank() && it.name.isNotBlank() }) {
            "Agent Card skills are invalid"
        }
        return this
    }
}

data class A2aHttpResponse(val code: Int, val body: String)

class A2aProtocolException(message: String) : IOException(message)

class A2aClient @Deprecated("Use A2aClient.createSecure() for production") constructor(
    private val callFactory: Call.Factory,
    private val json: Json = Json { ignoreUnknownKeys = true; explicitNulls = false },
    private val timeoutMillis: Long = 20_000,
    private val defaultHeaders: Map<String, String> = emptyMap(),
    private val requireHttps: Boolean = false,
) {
    internal fun withHeaders(headers: Map<String, String>): A2aClient =
        A2aClient(callFactory, json, timeoutMillis, defaultHeaders + headers, requireHttps)

    private fun Request.Builder.applyAgentHeaders(): Request.Builder {
        defaultHeaders.forEach { (name, value) -> header(name, value) }
        return this
    }
    init {
        require(timeoutMillis in 1..120_000) { "A2A timeout is outside the allowed range" }
    }

    suspend fun discover(agentBaseUrl: String, cardUrl: String? = null): A2aAgentCard {
        val base = requireSafeEndpoint(agentBaseUrl)
        val endpoint = requireSafeEndpoint(
            cardUrl ?: base.trimEnd('/') + "/.well-known/agent.json"
        )
        val response = execute(Request.Builder().url(endpoint).get().applyAgentHeaders().build())
        requireSuccess(response)
        return try {
            json.decodeFromString<A2aAgentCard>(response.body).validate().also { card -> requireSafeEndpoint(card.url) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw A2aProtocolException("A2A Agent Card is invalid or malformed")
        }
    }

    suspend fun sendTask(endpoint: String, message: String): String =
        rpc(endpoint, "tasks/send", buildJsonObject {
            put("id", UUID.randomUUID().toString())
            put("message", buildJsonObject {
                put("kind", "message")
                put("role", "user")
                put("parts", kotlinx.serialization.json.buildJsonArray {
                    add(buildJsonObject { put("kind", "text"); put("text", message) })
                })
            })
        })

    suspend fun sendMessage(endpoint: String, message: String): String =
        rpc(endpoint, "message/send", buildJsonObject {
            put("message", buildJsonObject {
                put("role", "user")
                put("parts", kotlinx.serialization.json.buildJsonArray {
                    add(buildJsonObject { put("kind", "text"); put("text", message) })
                })
            })
        })

    /** Consume A2A 0.2.x message/stream SSE updates; cancellation closes the HTTP call. */
    fun streamMessage(card: A2aAgentCard, message: String): Flow<String> {
        card.validate()
        if (!card.capabilities.streaming) {
            throw A2aProtocolException("A2A agent does not advertise streaming support")
        }
        require(message.isNotBlank()) { "A2A message is required" }
        val params = buildJsonObject {
            put("message", buildJsonObject {
                put("role", "user")
                put("parts", kotlinx.serialization.json.buildJsonArray {
                    add(buildJsonObject { put("kind", "text"); put("text", message) })
                })
            })
        }
        return streamRpc(card.url, "message/stream", params)
    }

    /** Resume updates after an SSE connection is interrupted; the caller owns reconnect policy. */
    fun resubscribeTask(card: A2aAgentCard, taskId: String): Flow<String> {
        card.validate()
        if (!card.capabilities.streaming) {
            throw A2aProtocolException("A2A agent does not advertise streaming support")
        }
        require(taskId.isNotBlank()) { "A2A task id is required" }
        return streamRpc(
            card.url,
            "tasks/resubscribe",
            buildJsonObject { put("id", taskId) },
        ).map { result ->
            validateResubscribedTask(result, taskId)
            result
        }
    }

    private fun validateResubscribedTask(result: String, expectedTaskId: String) {
        val payload = try {
            json.parseToJsonElement(result).jsonObject
        } catch (_: Exception) {
            throw A2aProtocolException("A2A resubscription event is malformed")
        }
        val actualTaskId = payload["id"]?.let {
            (it as? JsonPrimitive)?.contentOrNull
        } ?: payload["taskId"]?.let {
            (it as? JsonPrimitive)?.contentOrNull
        }
        if (actualTaskId != expectedTaskId) {
            throw A2aProtocolException("A2A resubscription event task id does not match the requested task")
        }
    }

    private fun streamRpc(endpoint: String, method: String, params: JsonObject): Flow<String> {
        val safeEndpoint = requireSafeEndpoint(endpoint)
        val id = UUID.randomUUID().toString()
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val request = Request.Builder()
            .url(safeEndpoint)
            .post(json.encodeToString(JsonObject.serializer(), payload).toRequestBody(JSON))
            .applyAgentHeaders()
            .build()

        return callbackFlow {
            val call = callFactory.newCall(request)
            call.timeout().timeout(timeoutMillis, TimeUnit.MILLISECONDS)
            val readerJob = AtomicReference<Job?>()
            val activeResponse = AtomicReference<Response?>()
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    close(A2aProtocolException("A2A streaming request failed"))
                }

                override fun onResponse(call: Call, response: Response) {
                    activeResponse.set(response)
                    if (!this@callbackFlow.isActive) {
                        activeResponse.getAndSet(null)?.close()
                        return
                    }
                    readerJob.set(launch(Dispatchers.IO) {
                        // Transfer ownership atomically: either this reader closes via use{},
                        // or awaitClose closes the response if cancellation wins the race.
                        val ownedResponse = activeResponse.getAndSet(null) ?: return@launch
                        try {
                            ownedResponse.use {
                                if (it.code !in 200..299) {
                                    throw A2aProtocolException("A2A HTTP request failed (HTTP ${it.code})")
                                }
                                val contentType = it.header("Content-Type")?.substringBefore(';')?.trim()
                                if (contentType != "text/event-stream") {
                                    throw A2aProtocolException("A2A streaming response has an invalid content type")
                                }
                                val source = it.body?.source()
                                    ?: throw A2aProtocolException("A2A streaming response has no body")
                                val data = StringBuilder()
                                while (true) {
                                    val line = source.readUtf8Line() ?: break
                                    if (line.isEmpty()) {
                                        if (data.isNotEmpty()) {
                                            if (!trySend(decodeRpcResult(data.toString(), id)).isSuccess) return@launch
                                            data.setLength(0)
                                        }
                                    } else if (line.startsWith("data:")) {
                                        if (data.isNotEmpty()) data.append('\n')
                                        data.append(line.substringAfter("data:").removePrefix(" "))
                                    }
                                }
                                if (data.isNotEmpty() && !trySend(decodeRpcResult(data.toString(), id)).isSuccess) {
                                    return@launch
                                }
                            }
                            close()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: A2aProtocolException) {
                            close(e)
                        } catch (_: Exception) {
                            close(A2aProtocolException("A2A streaming request failed"))
                        }
                    })
                }
            })
            awaitClose {
                call.cancel()
                readerJob.get()?.cancel()
                runCatching { activeResponse.getAndSet(null)?.body?.close() }
            }
        }
    }

    suspend fun getTask(endpoint: String, taskId: String): String =
        rpc(endpoint, "tasks/get", buildJsonObject { put("id", taskId) })

    suspend fun cancelTask(endpoint: String, taskId: String): String =
        rpc(endpoint, "tasks/cancel", buildJsonObject { put("id", taskId) })

    private suspend fun rpc(endpoint: String, method: String, params: JsonObject): String {
        val safeEndpoint = requireSafeEndpoint(endpoint)
        val id = UUID.randomUUID().toString()
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val request = Request.Builder()
            .url(safeEndpoint)
            .post(json.encodeToString(JsonObject.serializer(), payload).toRequestBody(JSON))
            .applyAgentHeaders()
            .build()
        val response = execute(request)
        requireSuccess(response)
        return decodeRpcResult(response.body, id)
    }

    private fun decodeRpcResult(body: String, expectedId: String): String {
        val envelope = try {
            json.parseToJsonElement(body).jsonObject
        } catch (_: Exception) {
            throw A2aProtocolException("A2A returned malformed JSON-RPC data")
        }
        if (envelope["jsonrpc"] != JsonPrimitive("2.0")) {
            throw A2aProtocolException("A2A returned an invalid JSON-RPC version")
        }
        if (envelope["id"] != JsonPrimitive(expectedId)) {
            throw A2aProtocolException("A2A returned a mismatched JSON-RPC response id")
        }
        envelope["error"]?.let {
            if (it !is kotlinx.serialization.json.JsonNull) {
                throw A2aProtocolException("A2A JSON-RPC request failed")
            }
        }
        return envelope["result"]?.toString()
            ?: throw A2aProtocolException("A2A JSON-RPC response has no result")
    }

    private suspend fun execute(request: Request): A2aHttpResponse {
        val call = callFactory.newCall(request)
        call.timeout().timeout(timeoutMillis, TimeUnit.MILLISECONDS)
        return try {
            withTimeout(timeoutMillis) {
                suspendCancellableCoroutine { continuation ->
                    continuation.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (continuation.isActive) continuation.resume(A2aHttpResponse(0, ""))
                        }

                        override fun onResponse(call: Call, response: Response) {
                            response.use {
                                val result = try {
                                    A2aHttpResponse(it.code, it.body?.string().orEmpty())
                                } catch (_: Exception) {
                                    A2aHttpResponse(0, "")
                                }
                                if (continuation.isActive) continuation.resume(result)
                            }
                        }
                    })
                }.also {
                    if (it.code == 0) throw A2aProtocolException("A2A network request failed")
                }
            }
        } catch (_: TimeoutCancellationException) {
            throw A2aProtocolException("A2A request timed out")
        } catch (e: CancellationException) {
            throw e
        }
    }

    private fun requireSuccess(response: A2aHttpResponse) {
        if (response.code !in 200..299) {
            throw A2aProtocolException("A2A HTTP request failed (HTTP ${response.code})")
        }
    }

    private fun requireSafeEndpoint(value: String): String {
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            throw A2aProtocolException("A2A endpoint URL is invalid")
        }
        require(uri.scheme.equals("https", true) || (!requireHttps && uri.scheme.equals("http", true))) {
            "A2A endpoint must use HTTPS"
        }
        require(!uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null)
        if (requireHttps && isIpLiteral(uri.host)) {
            val address = runCatching { InetAddress.getByName(uri.host.removePrefix("[").removeSuffix("]")) }.getOrNull()
                ?: throw A2aProtocolException("A2A endpoint host is invalid")
            if (isUnsafeAddress(address)) throw A2aProtocolException("A2A endpoint resolves to a prohibited address")
        }
        return uri.toASCIIString()
    }

    companion object {
        fun createSecure(
            headers: Map<String, String> = emptyMap(),
            bearerToken: String? = null,
            timeoutMillis: Long = 20_000,
            dns: Dns = Dns.SYSTEM,
        ): A2aClient {
            val safeDns = Dns { hostname ->
                val addresses = dns.lookup(hostname)
                if (addresses.isEmpty() || addresses.any(::isUnsafeAddress)) {
                    throw UnknownHostException("A2A DNS resolved to a prohibited address")
                }
                addresses
            }
            val secureHeaders = buildMap {
                putAll(headers)
                if (!bearerToken.isNullOrBlank()) put("Authorization", "Bearer $bearerToken")
            }
            val http = OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .dns(safeDns)
                .addInterceptor { chain ->
                    val url = chain.request().url
                    if (url.scheme != "https") throw IOException("A2A production transport requires HTTPS")
                    if (isIpLiteral(url.host) && isUnsafeAddress(InetAddress.getByName(url.host))) {
                        throw IOException("A2A endpoint resolves to a prohibited address")
                    }
                    chain.proceed(chain.request())
                }
                .build()
            return A2aClient(http, timeoutMillis = timeoutMillis, defaultHeaders = secureHeaders, requireHttps = true)
        }

        private fun isIpLiteral(host: String): Boolean =
            host.startsWith("[") || host.matches(Regex("[0-9.]+")) || host.contains(":")

        private fun isUnsafeAddress(address: InetAddress): Boolean {
            if (address.isAnyLocalAddress || address.isLoopbackAddress ||
                address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress
            ) return true
            if (address is Inet6Address && ((address.address[0].toInt() and 0xff) and 0xfe) == 0xfc) return true
            if (address is Inet4Address) {
                val bytes = address.address.map { it.toInt() and 0xff }
                if (bytes[0] == 100 && bytes[1] in 64..127) return true
                if (bytes[0] == 169 && bytes[1] == 254) return true
                if (bytes[0] >= 224) return true
            }
            return false
        }

        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
