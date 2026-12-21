package me.rerere.rikkahub.ui.pages.search

import android.app.Application
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelStore
import androidx.navigation3.runtime.NavKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.cancel
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.fts.MessageFtsManager
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.Navigator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.file.Files
import kotlin.uuid.Uuid

@RunWith(AndroidJUnit4::class)
class SearchPageComposeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var directory: File
    private lateinit var database: AppDatabase
    private lateinit var appScope: AppScope
    private lateinit var viewModelStore: ViewModelStore

    @After
    fun tearDown() {
        if (::viewModelStore.isInitialized) viewModelStore.clear()
        if (::appScope.isInitialized) appScope.cancel()
        if (::database.isInitialized) database.close()
        if (::directory.isInitialized) directory.deleteRecursively()
    }

    @Test
    fun productionFtsResultClickNavigatesToExactConversationAndNode(): Unit = runBlocking {
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "search-page-compose-").toFile()
        database = AppDatabaseFactory.create(context, File(directory, "search.db").absolutePath)
        appScope = AppScope()
        viewModelStore = ViewModelStore()

        val repository = ConversationRepository(
            conversationDAO = database.conversationDao(),
            messageNodeDAO = database.messageNodeDao(),
            favoriteDAO = database.favoriteDao(),
            database = database,
            messageFtsManager = MessageFtsManager(database),
        )
        val assistantId = Uuid.parse("22222222-2222-4222-8222-222222222222")
        val conversationId = Uuid.parse("11111111-1111-4111-8111-111111111111")
        val message = UIMessage.user("Production FTS needle with exact provenance")
        val node = MessageNode.of(message)
        repository.insertConversation(
            Conversation(
                id = conversationId,
                assistantId = assistantId,
                title = "Production FTS source",
                messageNodes = listOf(node),
            )
        )

        val settingsStore = SettingsStore(context.applicationContext as Application, appScope)
        val vm = SearchVM(
            context = context.applicationContext as Application,
            conversationRepo = repository,
            settingsStore = settingsStore,
        )
        viewModelStore.put("search-page-compose-test", vm)
        vm.onScopeChange(MessageSearchScope.ALL_ASSISTANTS)
        vm.onQueryChange("needle")

        composeRule.waitUntil(timeoutMillis = 10_000) { vm.results.isNotEmpty() }
        assertEquals(1, vm.results.size)
        assertEquals(conversationId.toString(), vm.results.single().conversationId)
        assertEquals(node.id.toString(), vm.results.single().nodeId)
        assertEquals(message.id.toString(), vm.results.single().messageId)

        val backStack = mutableListOf<NavKey>(Screen.MessageSearch)
        composeRule.setContent {
            MaterialExpressiveTheme {
                CompositionLocalProvider(LocalNavController provides Navigator(backStack)) {
                    SearchPage(vm)
                }
            }
        }
        composeRule.onNodeWithText("Production FTS source").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(1, backStack.size)
            assertEquals(
                Screen.Chat(id = conversationId.toString(), nodeId = node.id.toString()),
                backStack.single(),
            )
        }
        assertTrue(vm.results.single().snippet.contains("needle", ignoreCase = true))
    }
}
