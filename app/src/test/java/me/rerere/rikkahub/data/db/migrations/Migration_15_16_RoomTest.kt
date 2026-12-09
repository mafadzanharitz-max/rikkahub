package me.rerere.rikkahub.data.db.migrations

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import me.rerere.rikkahub.data.db.entity.MessageNodeEntity
import me.rerere.rikkahub.utils.JsonInstant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class Migration_15_16_RoomTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java,
        ).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    @Suppress("DEPRECATION")
    fun preservesUnreadableRowsWhenToolNodesAreMerged() = runTest {
        val conversationId = "11111111-1111-4111-8111-111111111111"
        val assistantId = "22222222-2222-4222-8222-222222222222"
        database.conversationDao().insert(
            ConversationEntity(
                id = conversationId,
                assistantId = assistantId,
                title = "Migration test",
                nodes = "[]",
                createAt = 1L,
                updateAt = 1L,
                chatSuggestions = "[]",
                isPinned = false,
            ),
        )

        val assistantBeforeRaw = node(
            id = "assistant-before-raw",
            conversationId = conversationId,
            nodeIndex = 0,
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.ToolCall("call-before", "tool", "{}"),
                UIMessagePart.ToolCall("call-cross-boundary", "tool", "{}"),
            ),
        )
        val toolBeforeRaw = node(
            id = "tool-before-raw",
            conversationId = conversationId,
            nodeIndex = 1,
            role = MessageRole.TOOL,
            part = UIMessagePart.ToolResult(
                "call-before",
                "tool",
                JsonPrimitive("result-before"),
                JsonPrimitive("{}"),
            ),
        )
        val unreadable = MessageNodeEntity(
            id = "unreadable-node",
            conversationId = conversationId,
            nodeIndex = 2,
            messages = """[{"role":"FUTURE_ROLE","parts":[]}]""",
            selectIndex = 3,
        )
        val assistantAfterRaw = node(
            id = "assistant-after-raw",
            conversationId = conversationId,
            nodeIndex = 3,
            role = MessageRole.ASSISTANT,
            part = UIMessagePart.ToolCall("call-after", "tool", "{}"),
        )
        val toolAfterRaw = node(
            id = "tool-after-raw",
            conversationId = conversationId,
            nodeIndex = 4,
            role = MessageRole.TOOL,
            parts = listOf(
                UIMessagePart.ToolResult(
                    "call-after",
                    "tool",
                    JsonPrimitive("result-after"),
                    JsonPrimitive("{}"),
                ),
                UIMessagePart.ToolResult(
                    "call-cross-boundary",
                    "tool",
                    JsonPrimitive("result-cross-boundary"),
                    JsonPrimitive("{}"),
                ),
            ),
        )

        database.messageNodeDao().insertAll(
            listOf(assistantBeforeRaw, toolBeforeRaw, unreadable, assistantAfterRaw, toolAfterRaw),
        )

        Migration_15_16.migrate(database.openHelper.writableDatabase)

        val stored = database.messageNodeDao().getNodesOfConversation(conversationId)
        assertEquals(
            listOf("assistant-before-raw", "unreadable-node", "assistant-after-raw", "tool-after-raw"),
            stored.map { it.id },
        )
        assertEquals(listOf(0, 1, 2, 3), stored.map { it.nodeIndex })

        val storedUnreadable = stored[1]
        assertEquals(unreadable.messages, storedUnreadable.messages)
        assertEquals(unreadable.selectIndex, storedUnreadable.selectIndex)

        val firstTools = JsonInstant.decodeFromString<List<UIMessage>>(stored[0].messages)
            .single().parts.filterIsInstance<UIMessagePart.Tool>().associateBy { it.toolCallId }
        assertTrue(firstTools.getValue("call-before").isExecuted)
        assertTrue(!firstTools.getValue("call-cross-boundary").isExecuted)

        val secondTool = JsonInstant.decodeFromString<List<UIMessage>>(stored[2].messages)
            .single().parts.filterIsInstance<UIMessagePart.Tool>().single()
        assertTrue(secondTool.isExecuted)

        val retainedCrossBoundaryResult = JsonInstant.decodeFromString<List<UIMessage>>(stored[3].messages)
            .single()
        assertEquals(MessageRole.TOOL, retainedCrossBoundaryResult.role)
        assertEquals(
            "call-cross-boundary",
            retainedCrossBoundaryResult.parts.filterIsInstance<UIMessagePart.ToolResult>().single().toolCallId
        )
    }

    private fun node(
        id: String,
        conversationId: String,
        nodeIndex: Int,
        role: MessageRole,
        part: UIMessagePart,
    ) = node(id, conversationId, nodeIndex, role, listOf(part))

    private fun node(
        id: String,
        conversationId: String,
        nodeIndex: Int,
        role: MessageRole,
        parts: List<UIMessagePart>,
    ) = MessageNodeEntity(
        id = id,
        conversationId = conversationId,
        nodeIndex = nodeIndex,
        messages = JsonInstant.encodeToString(
            listOf(UIMessage(role = role, parts = parts)),
        ),
        selectIndex = 0,
    )
}
