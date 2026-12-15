package me.rerere.rikkahub.data.repository

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.test.runTest
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import me.rerere.rikkahub.data.db.entity.MessageNodeEntity
import me.rerere.rikkahub.data.db.fts.ConversationMessageIndexer
import me.rerere.rikkahub.data.db.fts.MessageSearchResult
import me.rerere.rikkahub.data.db.fts.MessageSearchSort
import me.rerere.rikkahub.data.model.Conversation
import org.junit.After
import org.junit.Assert.assertEquals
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
class ConversationRepositoryRoomTest {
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
    fun updateConversationPreservesUnreadableNodeRawRow() = runTest {
        val conversationId = Uuid.parse("11111111-1111-4111-8111-111111111111")
        val assistantId = Uuid.parse("22222222-2222-4222-8222-222222222222")
        val conversationEntity = ConversationEntity(
            id = conversationId.toString(),
            assistantId = assistantId.toString(),
            title = "Before",
            nodes = "[]",
            createAt = 1L,
            updateAt = 1L,
            chatSuggestions = "[]",
            isPinned = false,
        )
        val unreadableNode = MessageNodeEntity(
            id = "33333333-3333-4333-8333-333333333333",
            conversationId = conversationId.toString(),
            nodeIndex = 4,
            messages = "{not-valid-json",
            selectIndex = 2,
        )
        database.conversationDao().insert(conversationEntity)
        database.messageNodeDao().insert(unreadableNode)

        repository().updateConversation(
            repository().conversationEntityToConversation(conversationEntity, emptyList())
                .copy(title = "After"),
        )

        val storedConversation = database.conversationDao().getConversationById(conversationId.toString())
        val storedNode = database.messageNodeDao().getNodesOfConversation(conversationId.toString()).single()
        assertEquals("After", storedConversation?.title)
        assertEquals(unreadableNode.id, storedNode.id)
        assertEquals(unreadableNode.messages, storedNode.messages)
        assertEquals(unreadableNode.selectIndex, storedNode.selectIndex)
        assertEquals(0, storedNode.nodeIndex)
    }

    @Test
    fun failedNodeReplacementRollsBackConversationMetadata() = runTest {
        val conversationId = Uuid.parse("44444444-4444-4444-8444-444444444444")
        val assistantId = Uuid.parse("55555555-5555-4555-8555-555555555555")
        val conversationEntity = ConversationEntity(
            id = conversationId.toString(),
            assistantId = assistantId.toString(),
            title = "Before",
            nodes = "[]",
            createAt = 1L,
            updateAt = 1L,
            chatSuggestions = "[]",
            isPinned = false,
        )
        val unreadableNode = MessageNodeEntity(
            id = "66666666-6666-4666-8666-666666666666",
            conversationId = conversationId.toString(),
            nodeIndex = 0,
            messages = "{not-valid-json",
            selectIndex = 0,
        )
        database.conversationDao().insert(conversationEntity)
        database.messageNodeDao().insert(unreadableNode)
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_message_node_delete BEFORE DELETE ON message_node " +
                "BEGIN SELECT RAISE(ABORT, 'forced test failure'); END",
        )

        val updatedConversation = repository()
            .conversationEntityToConversation(conversationEntity, emptyList())
            .copy(title = "Must roll back")
        val result = runCatching { repository().updateConversation(updatedConversation) }

        assertTrue(result.isFailure)
        assertEquals(
            "Before",
            database.conversationDao().getConversationById(conversationId.toString())?.title,
        )
        assertEquals(
            unreadableNode,
            database.messageNodeDao().getNodesOfConversation(conversationId.toString()).single(),
        )
    }

    private fun repository() = ConversationRepository(
        conversationDAO = database.conversationDao(),
        messageNodeDAO = database.messageNodeDao(),
        favoriteDAO = database.favoriteDao(),
        database = database,
        messageFtsManager = NoOpConversationMessageIndexer,
    )

    private object NoOpConversationMessageIndexer : ConversationMessageIndexer {
        override suspend fun indexConversation(conversation: Conversation) = Unit

        override suspend fun deleteConversation(conversationId: String) = Unit

        override suspend fun deleteAll() = Unit

        override suspend fun search(
            keyword: String,
            sort: MessageSearchSort,
            assistantIds: Collection<String>?,
        ): List<MessageSearchResult> = emptyList()
    }
}
