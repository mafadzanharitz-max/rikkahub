package me.rerere.rikkahub.workflow

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import me.rerere.ai.agent.AgentEvent
import me.rerere.ai.agent.AgentFinishReason
import me.rerere.ai.agent.AgentHooks
import me.rerere.ai.agent.AgentRequest
import me.rerere.ai.agent.StepRequest
import me.rerere.ai.agent.runAgent
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.TextGenerationResult
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.ui.ToolApprovalState
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.dao.WorkflowDAO
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.service.ConversationSession
import me.rerere.rikkahub.service.ConversationStore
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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.uuid.Uuid

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class ExecutionSurfaceIntegrationTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: WorkflowDAO

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java,
        ).build()
        dao = database.workflowDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun chatAndWorkflowUseTheSameFailClosedToolApprovalAndPersistResults(): Unit = runBlocking {
        val executionCount = AtomicInteger()
        val tool = approvedWriteTool(executionCount)
        val assistantId = Uuid.random()
        val conversationId = Uuid.random()
        val userMessage = UIMessage.user("write safely")
        val initialAssistant = assistantToolMessage(ToolApprovalState.Auto)
        val hooks = object : AgentHooks {
            override suspend fun prepareStep(messages: List<UIMessage>): StepRequest =
                error("The chat execution fixture must pause after its tool result")

            override suspend fun shouldPause(message: UIMessage): Boolean = true
        }

        val waiting = runAgent(
            AgentRequest(
                provider = unusedProvider,
                providerSetting = ProviderSetting.OpenAI(),
                messages = listOf(userMessage, initialAssistant),
                tools = listOf(tool),
            ),
            hooks,
        ).collectToEvents().filterIsInstance<AgentEvent.Finished>().single()

        assertEquals(AgentFinishReason.AwaitingApproval(setOf("chat-call")), waiting.reason)
        assertEquals(ToolApprovalState.Pending, waiting.message.getTools().single().approvalState)
        assertEquals(0, executionCount.get())

        val approvedMessage = waiting.message.copy(
            parts = waiting.message.parts.map { part ->
                if (part is UIMessagePart.Tool) part.copy(approvalState = ToolApprovalState.Approved) else part
            },
        )
        val completed = runAgent(
            AgentRequest(
                provider = unusedProvider,
                providerSetting = ProviderSetting.OpenAI(),
                messages = listOf(userMessage, approvedMessage),
                tools = listOf(tool),
            ),
            hooks,
        ).collectToEvents().filterIsInstance<AgentEvent.Finished>().single()

        assertEquals(AgentFinishReason.Paused, completed.reason)
        assertEquals("approved-write", completed.message.getTools().single().outputText())
        assertEquals(1, executionCount.get())

        var persistedConversation: Conversation? = null
        val store = object : ConversationStore {
            override suspend fun prepareWrite(): (Conversation) -> Conversation = { it }
            override suspend fun write(previous: Conversation?, current: Conversation) {
                persistedConversation = current
            }
        }
        val initialConversation = Conversation.ofId(conversationId, assistantId = assistantId)
        val session = ConversationSession(conversationId, initialConversation, this, store, {})
        session.initialize(load = { null }, create = { initialConversation })
        session.update {
            it.updateCurrentMessages(listOf(userMessage, completed.message))
        }
        session.finishGeneration()
        val savedChat = checkNotNull(persistedConversation)
        assertEquals("approved-write", savedChat.currentMessages.last().getTools().single().outputText())

        val workflowContext = WorkflowExecutionContext(
            settings = Settings(),
            assistant = Assistant(id = assistantId),
            model = Model(),
            conversationId = conversationId,
        )
        val planner = WorkflowGoalPlanner(
            toolCatalog = WorkflowToolCatalog { listOf(tool) },
            generator = WorkflowGoalPlanGenerator { _, _, _ ->
                """{"name":"Approved write","steps":[{"key":"write","toolName":"approved_write","arguments":{}}]}"""
            },
            newPlanId = { "cross-surface-plan" },
        )
        val registryFactory = WorkflowStepHandlerRegistryFactory {
            object : WorkflowStepHandlerRegistry {
                override fun resolve(type: String): WorkflowStepHandler? {
                    if (type != tool.name) return null
                    return object : WorkflowStepHandler {
                        override val type: String = tool.name
                        override suspend fun execute(
                            input: JsonObject,
                            attemptId: String,
                            approvalDigest: String,
                        ): JsonObject {
                            val arguments = input["arguments"] ?: JsonObject(emptyMap())
                            val parts = executeWorkflowToolWithApproval(
                                tool = tool,
                                arguments = arguments,
                                attemptId = attemptId,
                                approvalDigest = approvalDigest,
                                isAuthorized = dao::isAttemptApprovalAuthorized,
                            )
                            return WorkflowToolOutputAdapter.toStructuredOutput(parts)
                        }
                    }
                }
            }
        }
        val approvalCounter = AtomicInteger()
        val idCounter = AtomicInteger()
        val approvalGate = WorkflowApprovalGate(
            dao = dao,
            decisionProvider = PendingWorkflowApprovalDecisionProvider(),
            now = { 100L + approvalCounter.get() },
            newId = { "workflow-approval-" + approvalCounter.incrementAndGet() },
        )
        val orchestrator = WorkflowOrchestrator(
            dao = dao,
            handlers = registryFactory,
            approvalGate = approvalGate,
            now = { 200L + idCounter.get() },
            newId = { "workflow-id-" + idCounter.incrementAndGet() },
        )
        val engine = WorkflowEngine(planner, orchestrator)

        val runId = engine.start(workflowContext, "write safely")
        val step = dao.getSteps(runId).single()
        val approval = dao.getApprovals(step.id).single()
        assertEquals("WAITING_APPROVAL", dao.getRun(runId)?.status)
        assertEquals(1, executionCount.get())

        assertEquals(
            runId,
            engine.resumeAfterApproval(
                workflowContext,
                approval.id,
                approval.parameterDigest,
                WorkflowApprovalDecision(approved = true, actor = "chief"),
            ),
        )

        val savedRun = dao.getRun(runId)
        val savedStep = dao.getSteps(runId).single()
        val savedAttempt = dao.getAttempts(savedStep.id).single()
        assertEquals("COMPLETED", savedRun?.status)
        assertEquals("SUCCEEDED", savedStep.status)
        assertEquals("SUCCEEDED", savedAttempt.status)
        assertTrue(savedAttempt.outputJson.orEmpty().contains("approved-write"))
        assertTrue(dao.getEvents(runId).any { it.eventType == "APPROVAL_DECIDED" })
        assertEquals(2, executionCount.get())
    }

    @Test
    fun cancellationPropagatesAndChatPersistsTheLastAgentState(): Unit = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val tool = Tool(
            name = "blocking",
            description = "Blocking cancellation fixture",
            execute = {
                entered.complete(Unit)
                awaitCancellation()
            },
        )
        val conversationId = Uuid.random()
        val userMessage = UIMessage.user("start")
        var persisted: Conversation? = null
        val initial = Conversation.ofId(conversationId)
        val session = ConversationSession(
            conversationId,
            initial,
            this,
            object : ConversationStore {
                override suspend fun prepareWrite(): (Conversation) -> Conversation = { it }
                override suspend fun write(previous: Conversation?, current: Conversation) {
                    persisted = current
                }
            },
            {},
        )
        session.initialize(load = { null }, create = { initial })
        val job = launch {
            try {
                runAgent(
                    AgentRequest(
                        provider = unusedProvider,
                        providerSetting = ProviderSetting.OpenAI(),
                        messages = listOf(userMessage, assistantToolMessage(ToolApprovalState.Auto, "blocking-call", "blocking")),
                        tools = listOf(tool),
                    ),
                    object : AgentHooks {
                        override suspend fun prepareStep(messages: List<UIMessage>): StepRequest =
                            error("Cancelled tool must not request another model step")
                    },
                ).collect { event ->
                    if (event is AgentEvent.MessageUpdated) {
                        session.update { it.updateCurrentMessages(listOf(userMessage, event.message)) }
                    }
                }
            } finally {
                withContext(NonCancellable) { session.finishGeneration() }
            }
        }

        entered.await()
        job.cancelAndJoin()
        val saved = checkNotNull(persisted)
        val savedTool = saved.currentMessages.last().getTools().single()
        assertFalse(savedTool.isExecuted)
        assertNotNull(savedTool.startedAt)
        assertEquals(0, savedTool.output.size)
    }

    @Test
    fun workflowCancellationPropagatesAndRecoveryBlocksBlindReplay(): Unit = runBlocking {
        val entered = CompletableDeferred<Unit>()
        var completedSideEffect = false
        val tool = Tool(
            name = "blocking",
            description = "A workflow action that suspends until cancellation",
            execute = {
                entered.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    completedSideEffect = false
                }
            },
        )
        val context = WorkflowExecutionContext(
            settings = Settings(),
            assistant = Assistant(),
            model = Model(),
            conversationId = Uuid.random(),
        )
        val planner = WorkflowGoalPlanner(
            toolCatalog = WorkflowToolCatalog { listOf(tool) },
            generator = WorkflowGoalPlanGenerator { _, _, _ ->
                """{"name":"Cancellation recovery","steps":[{"key":"block","toolName":"blocking","arguments":{}}]}"""
            },
            newPlanId = { "workflow-cancellation-plan" },
        )
        val handler = object : WorkflowStepHandler {
            override val type: String = tool.name

            override suspend fun execute(input: JsonObject): JsonObject =
                error("Workflow execution must retain the attempt-scoped approval context")

            override suspend fun execute(
                input: JsonObject,
                attemptId: String,
                approvalDigest: String,
            ): JsonObject {
                val arguments = input["arguments"] ?: JsonObject(emptyMap())
                val parts = executeWorkflowToolWithApproval(
                    tool = tool,
                    arguments = arguments,
                    attemptId = attemptId,
                    approvalDigest = approvalDigest,
                    isAuthorized = { _, _ -> false },
                )
                return WorkflowToolOutputAdapter.toStructuredOutput(parts)
            }
        }
        val registryFactory = WorkflowStepHandlerRegistryFactory {
            object : WorkflowStepHandlerRegistry {
                override fun resolve(type: String): WorkflowStepHandler? = handler.takeIf { it.type == type }
            }
        }
        val engine = WorkflowEngine(
            planner = planner,
            orchestrator = WorkflowOrchestrator(
                dao = dao,
                handlers = registryFactory,
                approvalGate = WorkflowApprovalGate(dao, PendingWorkflowApprovalDecisionProvider()),
            ),
        )

        val execution = launch { engine.start(context, "Run a cancellable action") }
        entered.await()
        execution.cancelAndJoin()

        val recovered = WorkflowStartupRecoveryRunner(
            dao = dao,
            reconciliationProvider = FailClosedWorkflowReconciliationProvider(UnavailableExternalEvidenceSource()),
            now = { 900L },
        ).run()
        assertEquals(1, recovered)
        val run = dao.getAllRuns().single()
        assertEquals("PAUSED", run.status)
        val step = dao.getSteps(run.id).single()
        val attempt = dao.getAttempts(step.id).single()
        assertTrue(attempt.outcomeUnknown)
        assertFalse(completedSideEffect)
        assertFalse(
            dao.insertAttempt(
                WorkflowStepAttemptEntity(
                    id = "blind-retry",
                    stepExecutionId = step.id,
                    attemptNumber = 2,
                    status = "PENDING",
                    inputJson = step.inputJson,
                    outputJson = null,
                    error = null,
                    outcomeUnknown = false,
                    startedAt = 901L,
                    finishedAt = null,
                ),
            ),
        )
    }

    @Test
    fun scopedR5RegistryRejectsDuplicateToolNames() {
        val first = Tool(
            name = "duplicate_tool",
            description = "First tool",
            execute = { emptyList() },
        )
        val second = Tool(
            name = "duplicate_tool",
            description = "Second tool",
            execute = { emptyList() },
        )

        val failure = runCatching {
            ScopedR5WorkflowStepHandlerRegistry.fromTools(listOf(first, second), dao)
        }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    private fun approvedWriteTool(executionCount: AtomicInteger) = Tool(
        name = "approved_write",
        description = "A tool whose side effect requires explicit approval",
        needsApproval = { true },
        execute = { error("Unapproved legacy execution path must never be called") },
        executeWithApproval = { _, approved ->
            check(approved) { "Tool approval is required before execution" }
            executionCount.incrementAndGet()
            listOf(UIMessagePart.Text("approved-write"))
        },
    )

    private fun assistantToolMessage(
        state: ToolApprovalState,
        callId: String = "chat-call",
        toolName: String = "approved_write",
    ) = UIMessage(
        role = MessageRole.ASSISTANT,
        parts = listOf(UIMessagePart.Tool(callId, toolName, "{}", approvalState = state)),
    )

    private fun UIMessagePart.Tool.outputText(): String =
        output.filterIsInstance<UIMessagePart.Text>().joinToString("\\n") { it.text }

    private companion object {
        val unusedProvider = object : Provider<ProviderSetting> {
            override suspend fun listModels(providerSetting: ProviderSetting): List<Model> = emptyList()

            override suspend fun generateText(
                providerSetting: ProviderSetting,
                messages: List<UIMessage>,
                params: TextGenerationParams,
            ): TextGenerationResult = error("No model request is expected in this fixture")

            override suspend fun streamText(
                providerSetting: ProviderSetting,
                messages: List<UIMessage>,
                params: TextGenerationParams,
            ): Flow<StreamChunk> = flow {
                error("No model request is expected in this fixture")
            }
        }

        suspend fun Flow<AgentEvent>.collectToEvents(): List<AgentEvent> {
            val events = mutableListOf<AgentEvent>()
            collect { events += it }
            return events
        }
    }
}
