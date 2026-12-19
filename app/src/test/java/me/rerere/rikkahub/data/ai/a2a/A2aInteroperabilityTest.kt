package me.rerere.rikkahub.data.ai.a2a

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private fun startA2aLoopbackServer(handler: (HttpExchange) -> Unit): HttpServer {
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    // Run blocking SSE handlers independently from the test's runBlocking thread.
    server.executor = Executor { command ->
        Thread(command, "a2a-loopback-http").apply { isDaemon = true }.start()
    }
    server.createContext("/rpc") { exchange -> handler(exchange) }
    server.start()
    return server
}

private fun readRpcRequest(exchange: HttpExchange): JsonObject =
    Json.parseToJsonElement(exchange.requestBody.bufferedReader().use { it.readText() }).jsonObject

private fun writeSse(exchange: HttpExchange, events: List<String>) {
    exchange.responseHeaders.set("Content-Type", "text/event-stream")
    exchange.sendResponseHeaders(200, 0)
    exchange.responseBody.bufferedWriter(Charsets.UTF_8).use { writer ->
        events.forEach { event ->
            writer.write("data: $event\n\n")
            writer.flush()
        }
    }
}

private fun streamingCard(url: String) = A2aAgentCard(
    name = "Loopback agent",
    url = url,
    capabilities = A2aCapabilities(streaming = true),
    skills = listOf(A2aSkill("shared-skill", "Shared skill")),
)

class A2aSseSessionInteropTest {
    @Test
    fun resubscribeReconnectsAfterStreamEndsAndPreservesOrderedCorrelatedEvents(): Unit = runBlocking {
        val requestCount = AtomicInteger()
        val initialRequest = AtomicReference<JsonObject?>()
        val resumedRequest = AtomicReference<JsonObject?>()
        val server = startA2aLoopbackServer { exchange ->
            val rpc = readRpcRequest(exchange)
            val rpcId = rpc.getValue("id").jsonPrimitive.content
            if (requestCount.incrementAndGet() == 1) {
                initialRequest.set(rpc)
                writeSse(exchange, listOf(
                    """{"jsonrpc":"2.0","id":"$rpcId","result":{"id":"task-42","status":{"state":"working"}}}""",
                ))
            } else {
                resumedRequest.set(rpc)
                writeSse(exchange, listOf(
                    """{"jsonrpc":"2.0","id":"$rpcId","result":{"taskId":"task-42","status":{"state":"working"}}}""",
                    """{"jsonrpc":"2.0","id":"$rpcId","result":{"taskId":"task-42","status":{"state":"completed"}}}""",
                ))
            }
        }
        try {
            val card = streamingCard("http://127.0.0.1:${server.address.port}/rpc")
            val client = A2aClient(OkHttpClient())
            val initialEvents = client.streamMessage(card, "start task").toList()
            val resumedEvents = client.resubscribeTask(card, "task-42").toList()

            assertEquals("message/stream", initialRequest.get()!!.getValue("method").jsonPrimitive.content)
            assertEquals("tasks/resubscribe", resumedRequest.get()!!.getValue("method").jsonPrimitive.content)
            assertEquals("task-42", resumedRequest.get()!!.getValue("params").jsonObject.getValue("id").jsonPrimitive.content)
            assertEquals(1, initialEvents.size)
            assertEquals(2, resumedEvents.size)
            assertTrue(resumedEvents[0].contains("working"))
            assertTrue(resumedEvents[1].contains("completed"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun resubscribeRejectsEventsForAnotherTask(): Unit = runBlocking {
        val server = startA2aLoopbackServer { exchange ->
            val rpc = readRpcRequest(exchange)
            val rpcId = rpc.getValue("id").jsonPrimitive.content
            writeSse(exchange, listOf(
                """{"jsonrpc":"2.0","id":"$rpcId","result":{"taskId":"another-task","status":{"state":"working"}}}""",
            ))
        }
        try {
            val card = streamingCard("http://127.0.0.1:${server.address.port}/rpc")
            var rejected = false
            try {
                A2aClient(OkHttpClient()).resubscribeTask(card, "task-expected").toList()
            } catch (_: A2aProtocolException) {
                rejected = true
            }
            assertTrue("A2A task correlation must fail closed", rejected)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun resubscribeRejectsMismatchedJsonRpcResponseId(): Unit = runBlocking {
        val server = startA2aLoopbackServer { exchange ->
            readRpcRequest(exchange)
            writeSse(exchange, listOf(
                """{"jsonrpc":"2.0","id":"wrong-rpc-id","result":{"taskId":"task-expected","status":{"state":"working"}}}""",
            ))
        }
        try {
            val card = streamingCard("http://127.0.0.1:${server.address.port}/rpc")
            var rejected = false
            try {
                A2aClient(OkHttpClient()).resubscribeTask(card, "task-expected").toList()
            } catch (_: A2aProtocolException) {
                rejected = true
            }
            assertTrue("JSON-RPC response id must match the stream request", rejected)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun cancellingResubscriptionClosesActiveSseConnection(): Unit = runBlocking {
        val eventSent = CountDownLatch(1)
        val eventReceived = CountDownLatch(1)
        val responseBodyClosed = CountDownLatch(1)
        val serverFinished = CountDownLatch(1)
        val keepConnectionOpen = CountDownLatch(1)
        val clientFailure = AtomicReference<Throwable?>()
        val serverFailure = AtomicReference<Throwable?>()
        val serverSocket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val acceptedSocket = AtomicReference<Socket?>()
        val serverThread = Thread({
            try {
                serverSocket.accept().use { socket ->
                    acceptedSocket.set(socket)
                    val requestReader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    var contentLength = 0
                    while (true) {
                        val line = requestReader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(':').trim().toInt()
                        }
                    }
                    val requestBody = CharArray(contentLength)
                    var bodyOffset = 0
                    while (bodyOffset < contentLength) {
                        val count = requestReader.read(requestBody, bodyOffset, contentLength - bodyOffset)
                        check(count >= 0) { "incomplete JSON-RPC request body" }
                        bodyOffset += count
                    }
                    val rpcId = Json.parseToJsonElement(String(requestBody)).jsonObject
                        .getValue("id").jsonPrimitive.content
                    val output = socket.getOutputStream()
                    output.write(
                        "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-cache\r\nConnection: keep-alive\r\n\r\n"
                            .toByteArray(Charsets.US_ASCII),
                    )
                    output.flush()
                    output.write(
                        """data: {"jsonrpc":"2.0","id":"$rpcId","result":{"taskId":"task-cancel","status":{"state":"working"}}}""".toByteArray(Charsets.UTF_8),
                    )
                    output.write("\n\n".toByteArray(Charsets.US_ASCII))
                    output.flush()
                    eventSent.countDown()
                    keepConnectionOpen.await(5, TimeUnit.SECONDS)
                }
            } catch (failure: Throwable) {
                serverFailure.set(failure)
            } finally {
                serverFinished.countDown()
            }
        }, "a2a-raw-sse-server").apply { isDaemon = true }
        serverThread.start()
        try {
            val card = streamingCard("http://127.0.0.1:${serverSocket.localPort}/rpc")
            val client = OkHttpClient.Builder()
                .callTimeout(10, TimeUnit.SECONDS)
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .addNetworkInterceptor { chain ->
                    val response = chain.proceed(chain.request())
                    val body = response.body ?: return@addNetworkInterceptor response
                    val trackedSource = object : ForwardingSource(body.source()) {
                        override fun close() {
                            try {
                                super.close()
                            } finally {
                                responseBodyClosed.countDown()
                            }
                        }
                    }
                    val bufferedSource: BufferedSource = trackedSource.buffer()
                    val trackedBody = object : ResponseBody() {
                        override fun contentType() = body.contentType()
                        override fun contentLength() = body.contentLength()
                        override fun source(): BufferedSource = bufferedSource
                        override fun close() {
                            try {
                                super.close()
                            } finally {
                                responseBodyClosed.countDown()
                            }
                        }
                    }
                    response.newBuilder().body(trackedBody).build()
                }
                .build()
            val job = launch(Dispatchers.IO) {
                try {
                    A2aClient(client).resubscribeTask(card, "task-cancel").collect {
                        eventReceived.countDown()
                    }
                } catch (failure: Throwable) {
                    if (failure is CancellationException) throw failure
                    clientFailure.set(failure)
                }
            }
            assertTrue(
                "server should send the first event; clientFailure=${clientFailure.get()?.stackTraceToString()}",
                eventSent.await(3, TimeUnit.SECONDS),
            )
            assertTrue(
                "client should receive the first SSE event; clientFailure=${clientFailure.get()?.stackTraceToString()}",
                eventReceived.await(3, TimeUnit.SECONDS),
            )
            job.cancelAndJoin()
            assertTrue(
                "coroutine cancellation should close the OkHttp response body",
                responseBodyClosed.await(3, TimeUnit.SECONDS),
            )
        } finally {
            keepConnectionOpen.countDown()
            runCatching { acceptedSocket.get()?.close() }
            runCatching { serverSocket.close() }
            serverFinished.await(3, TimeUnit.SECONDS)
        }
        assertEquals(null, serverFailure.get())
    }
}

class A2aMultiServerInteropTest {
    @Test
    fun sameSkillOnTwoAgentsGetsDistinctNamesAndCorrectDispatch(): Unit = runBlocking {
        val firstRequest = AtomicReference<JsonObject?>()
        val secondRequest = AtomicReference<JsonObject?>()
        fun rpcServer(result: String, captured: AtomicReference<JsonObject?>): HttpServer =
            startA2aLoopbackServer { exchange ->
                val rpc = readRpcRequest(exchange)
                captured.set(rpc)
                val rpcId = rpc.getValue("id").jsonPrimitive.content
                val body = """{"jsonrpc":"2.0","id":"$rpcId","result":{"source":"$result"}}"""
                val bytes = body.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.set("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }

        val first = rpcServer("first-agent", firstRequest)
        val second = rpcServer("second-agent", secondRequest)
        try {
            val client = A2aClient(OkHttpClient())
            val firstCard = streamingCard("http://127.0.0.1:${first.address.port}/rpc").copy(capabilities = A2aCapabilities())
            val secondCard = streamingCard("http://127.0.0.1:${second.address.port}/rpc").copy(capabilities = A2aCapabilities())
            val firstTool = createA2aTool(firstCard, firstCard.skills.single(), client)
            val secondTool = createA2aTool(secondCard, secondCard.skills.single(), client)
            assertNotEquals(firstTool.name, secondTool.name)
            assertEquals(firstTool.name, createA2aTool(firstCard, firstCard.skills.single(), client).name)

            val firstOutput = firstTool.execute(buildJsonObject { put("message", "route to first") })
            val secondOutput = secondTool.execute(buildJsonObject { put("message", "route to second") })
            assertTrue((firstOutput.single() as me.rerere.ai.ui.UIMessagePart.Text).text.contains("first-agent"))
            assertTrue((secondOutput.single() as me.rerere.ai.ui.UIMessagePart.Text).text.contains("second-agent"))
            assertEquals("message/send", firstRequest.get()!!.getValue("method").jsonPrimitive.content)
            assertEquals("message/send", secondRequest.get()!!.getValue("method").jsonPrimitive.content)
            assertTrue(firstRequest.get()!!.getValue("params").jsonObject.toString().contains("route to first"))
            assertTrue(secondRequest.get()!!.getValue("params").jsonObject.toString().contains("route to second"))
        } finally {
            first.stop(0)
            second.stop(0)
        }
    }
}
