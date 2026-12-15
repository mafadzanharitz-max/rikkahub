package me.rerere.rikkahub.data.ai.a2a

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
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

    @Test
    fun `discovers and validates a well formed Agent Card`() = runTest {
        val card = client(body = """{"name":"Research","url":"https://agent.example/rpc","capabilities":{"streaming":true},"skills":[{"id":"search","name":"Search"}]}""")
            .discover("https://agent.example")
        assertEquals("Research", card.name)
        assertEquals("search", card.skills.single().id)
    }

    @Test
    fun `rejects malformed card and unsafe endpoint`() = runTest {
        assertThrows(A2aProtocolException::class.java) {
            kotlinx.coroutines.runBlocking {
                client(body = """{"name":"Bad","url":"file:///tmp","capabilities":{},"skills":[{"id":"x","name":"X"}]}""")
                    .discover("https://agent.example")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client(body = "{}").discover("file:///etc")
            }
        }
    }

    @Test
    fun `sends task with JSON RPC and returns result payload`() = runTest {
        val result = client(body = """{"jsonrpc":"2.0","id":"response","result":{"artifacts":[{"name":"answer"}]}}""")
            .sendTask("https://agent.example/rpc", "find answer")
        assertEquals("""{"artifacts":[{"name":"answer"}]}""", result)
    }

    @Test
    fun `sanitizes HTTP and JSON RPC failures`() = runTest {
        assertThrows(A2aProtocolException::class.java) {
            kotlinx.coroutines.runBlocking {
                client(503, """secret response body""").sendTask("https://agent.example/rpc", "hello")
            }
        }
        assertThrows(A2aProtocolException::class.java) {
            kotlinx.coroutines.runBlocking {
                client(body = """{"jsonrpc":"2.0","id":"x","error":{"code":-1,"message":"secret"}}""")
                    .sendTask("https://agent.example/rpc", "hello")
            }
        }
    }
    @Test
    fun `request timeout is bounded and sanitized`() = runTest {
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
        assertThrows(A2aProtocolException::class.java) {
            kotlinx.coroutines.runBlocking {
                A2aClient(http, timeoutMillis = 25).sendTask("https://agent.example/rpc", "hello")
            }
        }
    }

    @Test
    fun `caller cancellation cancels the pending request`() = runTest {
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
        org.junit.Assert.assertTrue(job.isCancelled)
    }

}
