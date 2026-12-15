package me.rerere.rikkahub.data.search

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.ai.tools.createSearchTools
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.fts.ConversationMessageIndexer
import me.rerere.rikkahub.data.db.fts.MessageSearchResult
import me.rerere.rikkahub.data.db.fts.MessageSearchSort
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.ui.components.message.openSearchCitation
import me.rerere.rikkahub.ui.pages.search.searchNavigationTarget
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.search.SearchService
import me.rerere.search.SearchServiceOptions
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.uuid.Uuid

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class SearchFlowIntegrationTest {
    private lateinit var database: AppDatabase
    private lateinit var indexer: RecordingMessageIndexer
    private lateinit var repository: ConversationRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java,
        ).build()
        indexer = RecordingMessageIndexer()
        repository = ConversationRepository(
            conversationDAO = database.conversationDao(),
            messageNodeDAO = database.messageNodeDao(),
            favoriteDAO = database.favoriteDao(),
            database = database,
            messageFtsManager = indexer,
        )
    }

    @After
    fun tearDown() {
        database.close()
        SearchService.init(OkHttpClient())
    }

    @Test
    fun localConversationAndMessageSearchTrackInsertUpdateDeleteAndNavigation(): Unit = runBlocking {
        val assistantId = Uuid.parse("22222222-2222-4222-8222-222222222222")
        val conversationId = Uuid.parse("11111111-1111-4111-8111-111111111111")
        val message = UIMessage.user("Find the C++ needle")
        val node = MessageNode.of(message)
        val conversation = Conversation(
            id = conversationId,
            assistantId = assistantId,
            title = "Build 100%_\\literal report",
            messageNodes = listOf(node),
        )

        repository.insertConversation(conversation)

        val initial = repository.searchMessages("needle", assistantId = assistantId).single()
        assertEquals(conversationId.toString(), initial.conversationId)
        assertEquals(node.id.toString(), initial.nodeId)
        assertEquals(message.id.toString(), initial.messageId)
        assertEquals(listOf(conversationId), repository.searchConversations("100%_\\literal").first().map { it.id })
        assertTrue(repository.searchMessages("   ", assistantId = assistantId).isEmpty())

        val target = searchNavigationTarget(initial)
        assertNotNull(target)
        assertEquals(conversationId, target?.conversationId)
        assertEquals(node.id, target?.nodeId)

        val updatedMessage = message.copy(parts = UIMessage.user("Updated C++ target").parts)
        val updatedNode = node.copy(messages = listOf(updatedMessage))
        val updatedConversation = conversation.copy(
            title = "Updated 100%_\\literal report",
            messageNodes = listOf(updatedNode),
        )
        repository.updateConversation(updatedConversation)

        assertTrue(repository.searchMessages("needle", assistantId = assistantId).isEmpty())
        val updated = repository.searchMessages("target", assistantId = assistantId).single()
        assertEquals(message.id.toString(), updated.messageId)
        assertEquals(node.id.toString(), updated.nodeId)
        assertEquals(listOf(conversationId), repository.searchConversations("100%_\\literal").first().map { it.id })

        repository.updateConversation(updatedConversation.copy(messageNodes = emptyList()))
        assertTrue(repository.searchMessages("target", assistantId = assistantId).isEmpty())

        repository.deleteConversation(updatedConversation.copy(messageNodes = emptyList()))
        assertTrue(repository.searchConversations("Updated 100%_\\literal").first().isEmpty())
    }

    @Test
    fun externalSearchToolOutputCitationClickResolvesOnlyValidTargetUrl(): Unit = runBlocking {
        SearchService.init(
            OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("fixture")
                    .body(
                        """{"results":[{"id":"provider-1","title":"Fixture result","url":"https://example.test/article","text":"fixture search evidence"}]}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }.build()
        )
        val settings = Settings(
            searchServices = listOf(SearchServiceOptions.ExaOptions(apiKey = "test-key")),
            searchServiceSelected = 0,
        )
        val tool = createSearchTools(settings).single { it.name == "search_web" }
        val output = tool.execute(buildJsonObject { put("query", "fixture query") })
            .filterIsInstance<me.rerere.ai.ui.UIMessagePart.Text>()
            .single()
            .text
        val outputJson = me.rerere.rikkahub.utils.JsonInstant.parseToJsonElement(output).jsonObject
        val item = outputJson["items"]!!.jsonArray.single().jsonObject
        val citationId = item["id"]!!.jsonPrimitive.content
        val expectedUrl = item["url"]!!.jsonPrimitive.content
        val opened = mutableListOf<String>()

        assertTrue(openSearchCitation(listOf(output), citationId) { opened += it })
        assertEquals(listOf(expectedUrl), opened)
        assertFalse(openSearchCitation(listOf("""{"items":[{"id":"bad123","url":"javascript:alert(1)"}]}"""), "bad123") { opened += it })
        assertEquals(listOf(expectedUrl), opened)
    }

    private class RecordingMessageIndexer : ConversationMessageIndexer {
        private val indexed = linkedMapOf<String, List<IndexedRow>>()

        override suspend fun indexConversation(conversation: Conversation) {
            indexed[conversation.id.toString()] = conversation.messageNodes.flatMap { node ->
                node.messages.mapNotNull { message ->
                    val text = message.parts.filterIsInstance<me.rerere.ai.ui.UIMessagePart.Text>()
                        .joinToString("\n") { it.text }
                    text.takeIf { it.isNotBlank() }?.let {
                        IndexedRow(
                            result = MessageSearchResult(
                                nodeId = node.id.toString(),
                                messageId = message.id.toString(),
                                conversationId = conversation.id.toString(),
                                title = conversation.title,
                                updateAt = conversation.updateAt,
                                snippet = it,
                            ),
                            text = it,
                            assistantId = conversation.assistantId.toString(),
                        )
                    }
                }
            }
        }

        override suspend fun deleteConversation(conversationId: String) {
            indexed.remove(conversationId)
        }

        override suspend fun deleteAll() {
            indexed.clear()
        }

        override suspend fun search(
            keyword: String,
            sort: MessageSearchSort,
            assistantIds: Collection<String>?,
        ): List<MessageSearchResult> {
            val query = keyword.trim()
            if (query.isBlank() || assistantIds?.isEmpty() == true) return emptyList()
            return indexed.values.flatten()
                .filter { row ->
                    row.text.contains(query, ignoreCase = true) &&
                        (assistantIds == null || row.assistantId in assistantIds)
                }
                .map { it.result }
        }
    }

    private data class IndexedRow(
        val result: MessageSearchResult,
        val text: String,
        val assistantId: String,
    )
}
