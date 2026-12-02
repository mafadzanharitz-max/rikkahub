package me.rerere.common.js

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.Buffer
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

private val json = Json { ignoreUnknownKeys = true }

data class QuickJsFetchPolicy(
    val maxRequests: Int = 20,
    val maxResponseBytes: Long = 1_048_576,
    val maxRequestBodyBytes: Int = 16_384,
    val requireHttps: Boolean = true,
    val rejectPrivateAddresses: Boolean = true,
) {
    init {
        require(maxRequests > 0 && maxResponseBytes > 0 && maxRequestBodyBytes > 0)
    }
}

internal fun InetAddress.isPublicForFetch(): Boolean {
    if (isAnyLocalAddress || isLoopbackAddress || isLinkLocalAddress ||
        isSiteLocalAddress || isMulticastAddress
    ) return false
    val bytes = address.map { it.toInt() and 0xff }
    if (bytes.size == 4) {
        val first = bytes[0]
        val second = bytes[1]
        val third = bytes[2]
        if (first == 0 || first == 10 || first == 127 || first >= 224) return false
        if (first == 169 && second == 254) return false
        if (first == 172 && second in 16..31) return false
        if (first == 192 && (second == 168 || second == 0)) return false
        if (first == 192 && second == 88 && third == 99) return false
        if (first == 100 && second in 64..127) return false
        if (first == 198 && (second in 18..19 || second == 51)) return false
        if (first == 203 && second == 0 && third == 113) return false
    } else if (bytes.size == 16) {
        if ((bytes[0] and 0xfe) == 0xfc) return false
        if (bytes[0] == 0xfe && (bytes[1] and 0xc0) == 0x80) return false
        if (bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0x0d && bytes[3] == 0xb8) return false
    }
    return true
}

internal fun requirePublicFetchAddresses(addresses: List<InetAddress>) {
    if (addresses.isEmpty() || addresses.any { !it.isPublicForFetch() }) {
        error("Private or non-public network destinations are not allowed")
    }
}

internal fun pinnedFetchDns(host: String, addresses: List<InetAddress>): Dns {
    require(addresses.isNotEmpty()) { "At least one validated address is required" }
    return Dns { requestedHost ->
        if (!requestedHost.equals(host, ignoreCase = true)) {
            throw UnknownHostException("No validated addresses available for host")
        }
        addresses
    }
}

/**
 * Validates the destination and returns the exact public addresses that must be used
 * for the subsequent connection. Pinning this result prevents a second DNS lookup
 * from resolving the same hostname to a private address after validation.
 */
fun validateFetchUrl(url: String, policy: QuickJsFetchPolicy): List<InetAddress> {
    val parsed = url.toHttpUrlOrNull() ?: error("Only absolute HTTP(S) URLs are supported")
    if (policy.requireHttps && !parsed.isHttps) error("Built-in requests require HTTPS")
    if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
        error("URLs containing credentials are not allowed")
    }
    if (!policy.rejectPrivateAddresses) return emptyList()

    val host = parsed.host.lowercase()
    if (host == "localhost" || host.endsWith(".localhost") ||
        host.endsWith(".local") || host.endsWith(".internal")
    ) error("Local and internal hosts are not allowed")

    val addresses = InetAddress.getAllByName(host).toList()
    requirePublicFetchAddresses(addresses)
    return addresses
}

@Serializable
private data class HttpResponseDto(
    val status: Int,
    val ok: Boolean,
    val statusText: String,
    val body: String,
)

// Keep fetch() synchronous for compatibility with existing custom search scripts.
// Both direct use and `await fetch(...)` work with this Response object.
private const val FETCH_POLYFILL = """
globalThis.fetch = function(url, options) {
    options = options || {};
    var method = (options.method || 'GET').toUpperCase();
    var headers = options.headers ? JSON.stringify(options.headers) : null;
    var body = options.body;
    if (typeof body === 'object' && body !== null) {
        body = JSON.stringify(body);
    } else if (typeof body !== 'string') {
        body = null;
    }

    var raw = __httpRequest(url, method, headers, body);
    var data = JSON.parse(raw);
    return {
        status: data.status,
        ok: data.ok,
        statusText: data.statusText,
        url: url,
        _body: data.body,
        text: function() { return this._body; },
        json: function() { return JSON.parse(this._body); }
    };
};
"""

suspend fun QuickJs.injectFetch(httpClient: OkHttpClient, policy: QuickJsFetchPolicy? = null) {
    val parentJob = currentCoroutineContext().job
    val requestCount = AtomicInteger(0)
    function("__httpRequest") { args ->
        val url = args[0] as? String ?: error("url is required")
        val method = (args[1] as? String ?: "GET").uppercase()
        val headersJson = args[2] as? String
        val body = args[3] as? String

        val pinnedAddresses = if (policy != null) {
            if (requestCount.incrementAndGet() > policy.maxRequests) {
                error("Built-in request limit exceeded")
            }
            validateFetchUrl(url, policy).takeIf { policy.rejectPrivateAddresses }
                ?.also {
                    if (body != null && body.toByteArray(Charsets.UTF_8).size > policy.maxRequestBodyBytes) {
                        error("Request body exceeds the built-in size limit")
                    }
                    if (method !in setOf("GET", "HEAD", "POST")) {
                        error("HTTP method is not allowed by the built-in provider")
                    }
                }
        } else {
            null
        }

        if (policy != null && pinnedAddresses == null) {
            if (body != null && body.toByteArray(Charsets.UTF_8).size > policy.maxRequestBodyBytes) {
                error("Request body exceeds the built-in size limit")
            }
            if (method !in setOf("GET", "HEAD", "POST")) {
                error("HTTP method is not allowed by the built-in provider")
            }
        }

        val parsedUrl = url.toHttpUrlOrNull() ?: error("Only absolute HTTP(S) URLs are supported")
        val requestBuilder = Request.Builder().url(parsedUrl)

        val parsedHeaders = if (!headersJson.isNullOrBlank() && headersJson != "null") {
            json.parseToJsonElement(headersJson).jsonObject
        } else null

        parsedHeaders?.entries?.forEach { (key, value) ->
            requestBuilder.addHeader(key, value.jsonPrimitive.content)
        }

        val contentType = try {
            parsedHeaders?.get("Content-Type")?.jsonPrimitive?.content
        } catch (_: Exception) {
            null
        }

        val mediaType = (contentType ?: "application/json").toMediaType()
        when (method) {
            "GET" -> requestBuilder.get()
            "HEAD" -> requestBuilder.head()
            else -> {
                val reqBody = body?.toRequestBody(mediaType)
                    ?: if (method in setOf("POST", "PUT", "PATCH")) {
                        "".toRequestBody(mediaType)
                    } else {
                        null
                    }
                requestBuilder.method(method, reqBody)
            }
        }

        val requestClient = if (pinnedAddresses != null) {
            httpClient.newBuilder()
                .dns(pinnedFetchDns(parsedUrl.host, pinnedAddresses))
                .proxy(Proxy.NO_PROXY)
                .build()
        } else {
            httpClient
        }
        val call = requestClient.newCall(requestBuilder.build())
        // Native JS interruption cannot interrupt a blocking HTTP callback. A child job
        // observes cancellation immediately, even while evaluate() is still running.
        val cancellation = Job(parentJob)
        cancellation.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        try {
            call.execute().use { response ->
                json.encodeToString(
                    HttpResponseDto(
                        status = response.code,
                        ok = response.isSuccessful,
                        statusText = response.message,
                        body = if (policy == null) {
                            response.body.string()
                        } else {
                            val source = response.body.source()
                            val buffer = Buffer()
                            var remaining = policy.maxResponseBytes + 1
                            while (remaining > 0) {
                                val read = source.read(buffer, minOf(8_192L, remaining))
                                if (read == -1L) break
                                remaining -= read
                            }
                            if (buffer.size > policy.maxResponseBytes) {
                                error("Response exceeds the built-in size limit")
                            }
                            buffer.readUtf8()
                        },
                    )
                )
            }
        } finally {
            cancellation.complete()
        }
    }

    evaluate<Unit>(FETCH_POLYFILL + "\nvoid 0;")
}
