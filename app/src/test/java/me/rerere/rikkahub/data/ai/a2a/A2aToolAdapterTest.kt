package me.rerere.rikkahub.data.ai.a2a

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class A2aToolAdapterTest {
    @Test
    fun `adapter returns remote result and names are stable and distinct`(): Unit = runBlocking {
        var capturedAuthorization: String? = null
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            capturedAuthorization = chain.request().header("Authorization")
            val buffer = Buffer()
            chain.request().body?.writeTo(buffer)
            val id = Json.parseToJsonElement(buffer.readUtf8()).jsonObject.getValue("id").jsonPrimitive.content
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("ok")
                .body("""{"jsonrpc":"2.0","id":"$id","result":{"status":"completed","artifacts":[{"name":"report"}]}}"""
                    .toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val card = A2aAgentCard(
            name = "Agent",
            url = "https://agent.example/rpc",
            capabilities = A2aCapabilities(),
            skills = listOf(A2aSkill("research", "Research", "Research topics")),
        )
        val tool = createA2aTool(card, card.skills.single(), A2aClient(http), mapOf("Authorization" to "Bearer test-token"))
        val output = tool.execute(buildJsonObject { put("message", "find sources") })
        assertTrue((output.single() as me.rerere.ai.ui.UIMessagePart.Text).text.contains("artifacts"))
        assertEquals(a2aToolName(card.url, "research"), tool.name)
        assertNotEquals(a2aToolName(card.url, "research"), a2aToolName(card.url, "summarize"))
        assertTrue(tool.name.matches(Regex("[A-Za-z][A-Za-z0-9_-]*")))
        assertEquals("Bearer test-token", capturedAuthorization)
    }
}
