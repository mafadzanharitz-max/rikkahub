package me.rerere.rikkahub.data.ai.a2a

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class A2aClientTest {
    private fun client(code: Int = 200, body: String): A2aClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("fixture")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        return A2aClient(http)
    }

    private fun rpcClient(
        code: Int = 200,
        responseBody: (String) -> String,
    ): A2aClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val buffer = Buffer()
            chain.request().body?.writeTo(buffer)
            val requestId = Json.parseToJsonElement(buffer.readUtf8())
                .jsonObject.getValue("id").jsonPrimitive.content
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("fixture")
                .body(responseBody(requestId).toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        return A2aClient(http)
    }

    private suspend fun <T : Throwable> assertSuspendThrows(
        expected: Class<T>,
        block: suspend () -> Unit,
    ): T {
        try {
            block()
        } catch (throwable: Throwable) {
            if (expected.isInstance(throwable)) return expected.cast(throwable)
            throw AssertionError("Expected ${expected.simpleName}, got ${throwable::class.simpleName}", throwable)
        }
        throw AssertionError("Expected ${expected.simpleName} to be thrown")
    }

    @Test
    fun `discovers and validates a well formed Agent Card`(): Unit = runBlocking {
        val card = client(body = """{"name":"Research","url":"https://agent.example/rpc","capabilities":{"streaming":true},"skills":[{"id":"search","name":"Search"}]}""")
            .discover("https://agent.example")
        assertEquals("Research", card.name)
        assertEquals("search", card.skills.single().id)
    }

    @Test
    fun `rejects malformed card and unsafe endpoint`(): Unit = runBlocking {
        assertSuspendThrows(A2aProtocolException::class.java) {
            client(body = """{"name":"Bad","url":"file:///tmp","capabilities":{},"skills":[{"id":"x","name":"X"}]}""")
                .discover("https://agent.example")
        }
        assertSuspendThrows(IllegalArgumentException::class.java) {
            client(body = "{}").discover("file:///etc")
        }
    }

    @Test
    fun `sends task with JSON RPC and returns result payload`(): Unit = runBlocking {
        val result = rpcClient { id ->
            """{"jsonrpc":"2.0","id":"$id","result":{"artifacts":[{"name":"answer"}]}}"""
        }.sendTask("https://agent.example/rpc", "find answer")
        assertEquals("""{"artifacts":[{"name":"answer"}]}""", result)
    }

    @Test
    fun `sanitizes HTTP and JSON RPC failures`(): Unit = runBlocking {
        assertSuspendThrows(A2aProtocolException::class.java) {
            rpcClient(code = 503) { "secret response body" }.sendTask("https://agent.example/rpc", "hello")
        }
        assertSuspendThrows(A2aProtocolException::class.java) {
            rpcClient { id ->
                """{"jsonrpc":"2.0","id":"$id","error":{"code":-1,"message":"secret"}}"""
            }.sendTask("https://agent.example/rpc", "hello")
        }
    }

    @Test
    fun `rejects a JSON RPC response whose id does not match the request`(): Unit = runBlocking {
        assertSuspendThrows(A2aProtocolException::class.java) {
            rpcClient {
                """{"jsonrpc":"2.0","id":"some-other-request","result":{}}"""
            }.sendMessage("https://agent.example/rpc", "hello")
        }
    }

    @Test
    fun `streams SSE events only when the Agent Card advertises streaming`(): Unit = runBlocking {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val buffer = Buffer()
            chain.request().body?.writeTo(buffer)
            val id = Json.parseToJsonElement(buffer.readUtf8()).jsonObject.getValue("id").jsonPrimitive.content
            val body = """
                data: {"jsonrpc":"2.0","id":"$id","result":{"status":"working"}}

                data: {"jsonrpc":"2.0","id":"$id","result":{"status":"completed"}}

            """.trimIndent()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("stream")
                .header("Content-Type", "text/event-stream")
                .body(body.toResponseBody("text/event-stream".toMediaType()))
                .build()
        }.build()
        val card = A2aAgentCard(
            name = "Streaming agent",
            url = "https://agent.example/rpc",
            capabilities = A2aCapabilities(streaming = true),
            skills = listOf(A2aSkill("work", "Work")),
        )

        val events = A2aClient(http).streamMessage(card, "do work").toList()
        assertEquals(2, events.size)
        assertTrue(events[0].contains("working"))
        assertTrue(events[1].contains("completed"))
        assertSuspendThrows(A2aProtocolException::class.java) {
            A2aClient(http).streamMessage(card.copy(capabilities = A2aCapabilities()), "do work").toList()
        }
    }

    @Test
    fun `request timeout is bounded and sanitized`(): Unit = runBlocking {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Thread.sleep(250)
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("late")
                .body("""{"jsonrpc":"2.0","id":"x","result":{}}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        assertSuspendThrows(A2aProtocolException::class.java) {
            A2aClient(http, timeoutMillis = 25).sendTask("https://agent.example/rpc", "hello")
        }
    }

    @Test
    fun `caller cancellation cancels the pending request`(): Unit = runBlocking {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Thread.sleep(1_000)
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("late")
                .body("""{"jsonrpc":"2.0","id":"x","result":{}}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val job = launch { A2aClient(http).sendTask("https://agent.example/rpc", "hello") }
        delay(25)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
    @Test
    fun `secure factory rejects HTTP and prohibited literal or DNS addresses`(): Unit = runBlocking {
        val secure = A2aClient.createSecure()
        assertSuspendThrows(IllegalArgumentException::class.java) {
            secure.discover("http://agent.example")
        }
        assertSuspendThrows(A2aProtocolException::class.java) {
            secure.discover("https://127.0.0.1")
        }
        val privateDns = okhttp3.Dns { listOf(java.net.InetAddress.getByName("10.0.0.8")) }
        val dnsProtected = A2aClient.createSecure(dns = privateDns)
        assertSuspendThrows(A2aProtocolException::class.java) {
            dnsProtected.discover("https://agent.example")
        }
    }

}
