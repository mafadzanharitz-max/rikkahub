package me.rerere.rikkahub.data.db.migrations

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.test.runTest
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.utils.JsonInstant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.uuid.Uuid

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class Migration_11_12_RoomTest {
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
    fun preservesLegacyNodeIdsAndSelectedBranch() = runTest {
        val conversationId = Uuid.random().toString()
        val nodeId = Uuid.parse("11111111-1111-4111-8111-111111111111")
        val nodesJson = JsonInstant.encodeToString(
            listOf(
                MessageNode(
                    id = nodeId,
                    messages = listOf(
                        UIMessage(role = MessageRole.USER, parts = listOf(UIMessagePart.Text("Question"))),
                        UIMessage(role = MessageRole.ASSISTANT, parts = listOf(UIMessagePart.Text("Answer"))),
                    ),
                    selectIndex = 1,
                )
            )
        )
        insertConversation(conversationId, nodesJson)

        Migration_11_12.migrate(database.openHelper.writableDatabase)

        val stored = database.messageNodeDao().getNodesOfConversation(conversationId).single()
        assertEquals(nodeId.toString(), stored.id)
        assertEquals(1, stored.selectIndex)
        val messages = JsonInstant.decodeFromString<List<UIMessage>>(stored.messages)
        assertEquals("Answer", (messages[1].parts.single() as UIMessagePart.Text).text)
        assertEquals("[]", legacyNodes(conversationId))
    }

    @Test
    fun rejectsMalformedTopLevelJsonWithoutClearingSource() = runTest {
        val conversationId = Uuid.random().toString()
        val raw = "{malformed"
        insertConversation(conversationId, raw)

        assertThrows(IllegalStateException::class.java) {
            Migration_11_12.migrate(database.openHelper.writableDatabase)
        }

        assertEquals(raw, legacyNodes(conversationId))
        assertTrue(database.messageNodeDao().getNodesOfConversation(conversationId).isEmpty())
    }

    @Test
    fun rejectsMalformedNodeEntriesWithoutClearingSource() = runTest {
        val conversationId = Uuid.random().toString()
        val raw = """[null]"""
        insertConversation(conversationId, raw)

        assertThrows(IllegalStateException::class.java) {
            Migration_11_12.migrate(database.openHelper.writableDatabase)
        }

        assertEquals(raw, legacyNodes(conversationId))
        assertTrue(database.messageNodeDao().getNodesOfConversation(conversationId).isEmpty())
    }

    @Test
    fun rejectsNodesWithoutMessagesArrayWithoutClearingSource() = runTest {
        val conversationId = Uuid.random().toString()
        val raw = """[{"id":"11111111-1111-4111-8111-111111111111"}]"""
        insertConversation(conversationId, raw)

        assertThrows(IllegalStateException::class.java) {
            Migration_11_12.migrate(database.openHelper.writableDatabase)
        }

        assertEquals(raw, legacyNodes(conversationId))
        assertTrue(database.messageNodeDao().getNodesOfConversation(conversationId).isEmpty())
    }

    @Test
    fun readsLargeLegacyPayloadInBoundedChunks() = runTest {
        val conversationId = Uuid.random().toString()
        val nodeId = Uuid.parse("22222222-2222-4222-8222-222222222222")
        val largeText = ("🙂x").repeat(600_000)
        val nodesJson = JsonInstant.encodeToString(
            listOf(
                MessageNode(
                    id = nodeId,
                    messages = listOf(
                        UIMessage(role = MessageRole.USER, parts = listOf(UIMessagePart.Text(largeText))),
                    ),
                )
            )
        )
        insertConversation(conversationId, nodesJson)

        Migration_11_12.migrate(database.openHelper.writableDatabase)

        val stored = database.openHelper.readableDatabase.query(
            "SELECT id FROM message_node WHERE conversation_id = ?",
            arrayOf(conversationId),
        ).use { cursor ->
            check(cursor.moveToFirst())
            cursor.getString(0)
        }
        assertEquals(nodeId.toString(), stored)
        val messagesJson = readNodeMessages(stored)
        val messages = JsonInstant.decodeFromString<List<UIMessage>>(messagesJson)
        assertEquals(largeText, (messages.single().parts.single() as UIMessagePart.Text).text)
        assertEquals("[]", legacyNodes(conversationId))
    }

    private suspend fun insertConversation(id: String, nodes: String) {
        database.conversationDao().insert(
            ConversationEntity(
                id = id,
                assistantId = Uuid.random().toString(),
                title = "Migration test",
                nodes = nodes,
                createAt = 1L,
                updateAt = 1L,
                chatSuggestions = "[]",
                isPinned = false,
            )
        )
    }

    private fun readNodeMessages(nodeId: String): String {
        val db = database.openHelper.readableDatabase
        val length = db.query(
            "SELECT length(messages) FROM message_node WHERE id = ?",
            arrayOf(nodeId),
        ).use { cursor ->
            check(cursor.moveToFirst() && !cursor.isNull(0))
            cursor.getLong(0)
        }

        val result = StringBuilder()
        var start = 1L
        while (start <= length) {
            val chunkLength = minOf(16 * 1024L, length - start + 1).toInt()
            val chunk = db.query(
                "SELECT substr(messages, ?, ?) FROM message_node WHERE id = ?",
                arrayOf<Any?>(start.toInt(), chunkLength, nodeId),
            ).use { cursor ->
                check(cursor.moveToFirst())
                cursor.getString(0) ?: error("Migrated messages payload is null")
            }
            check(chunk.isNotEmpty())
            result.append(chunk)
            start += chunkLength
        }
        return result.toString()
    }

    private fun legacyNodes(id: String): String =
        database.openHelper.readableDatabase.query(
            "SELECT nodes FROM conversationentity WHERE id = ?",
            arrayOf(id),
        ).use { cursor ->
            check(cursor.moveToFirst())
            cursor.getString(0)
        }
}
