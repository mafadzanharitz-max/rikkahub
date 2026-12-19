package me.rerere.rikkahub.data.search

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.fts.MessageFtsManager
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.ui.pages.search.searchNavigationTarget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import kotlin.uuid.Uuid

@RunWith(AndroidJUnit4::class)
class SearchProductionFtsInteropTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var directory: File
    private lateinit var database: AppDatabase
    private lateinit var repository: ConversationRepository

    @Before
    fun setUp() {
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "search-production-fts-").toFile()
        database = AppDatabaseFactory.create(context, File(directory, "search.db").absolutePath)
        repository = ConversationRepository(
            conversationDAO = database.conversationDao(),
            messageNodeDAO = database.messageNodeDao(),
            favoriteDAO = database.favoriteDao(),
            database = database,
            messageFtsManager = MessageFtsManager(database),
        )
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        directory.deleteRecursively()
    }

    @Test
    fun productionFtsRanksResultsAndPropagatesMessageProvenanceThroughNavigation(): Unit = runBlocking {
        val assistantId = Uuid.random()
        val olderId = Uuid.random()
        val newerId = Uuid.random()
        val olderMessage = UIMessage.user("needle appears once")
        val newerMessage = UIMessage.user("needle needle needle repeated")
        val olderNode = MessageNode.of(olderMessage)
        val newerNode = MessageNode.of(newerMessage)
        val older = Conversation(
            id = olderId,
            assistantId = assistantId,
            title = "Older source",
            messageNodes = listOf(olderNode),
        )
        val newer = Conversation(
            id = newerId,
            assistantId = assistantId,
            title = "Newer source",
            messageNodes = listOf(newerNode),
        )
        repository.insertConversation(older)
        repository.insertConversation(newer)

        val ranked = repository.searchMessages("needle", assistantId = assistantId)
        assertEquals(2, ranked.size)
        assertEquals(newerId.toString(), ranked.first().conversationId)
        assertEquals(newerNode.id.toString(), ranked.first().nodeId)
        assertEquals(newerMessage.id.toString(), ranked.first().messageId)
        assertTrue(ranked.first().snippet.isNotBlank())
        val target = searchNavigationTarget(ranked.first())
        assertNotNull(target)
        assertEquals(newerId, target?.conversationId)
        assertEquals(newerNode.id, target?.nodeId)

        val revisedMessage = newerMessage.copy(parts = listOf(UIMessagePart.Text("revised source marker")))
        val revised = newer.copy(messageNodes = listOf(newerNode.copy(messages = listOf(revisedMessage))))
        repository.updateConversation(revised)
        assertEquals(olderId.toString(), repository.searchMessages("needle", assistantId = assistantId).single().conversationId)
        assertFalse(repository.searchMessages("revised", assistantId = assistantId).isEmpty())

        repository.deleteConversation(revised)
        assertEquals(olderId.toString(), repository.searchMessages("needle", assistantId = assistantId).single().conversationId)
        assertTrue(repository.searchMessages("revised", assistantId = assistantId).isEmpty())

        repository.deleteConversation(older)
        assertTrue(repository.searchMessages("needle", assistantId = assistantId).isEmpty())
        assertTrue(repository.searchMessages("revised", assistantId = assistantId).isEmpty())
    }
}
