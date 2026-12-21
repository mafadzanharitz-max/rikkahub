package me.rerere.rikkahub.workflow

import androidx.room.Room
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import me.rerere.ai.core.TokenUsage
import me.rerere.ai.provider.AccountCredentialProvider
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.TextGenerationResult
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.StreamChunk
import me.rerere.rikkahub.data.ai.UsageRecorder
import me.rerere.rikkahub.data.ai.UsageSource
import me.rerere.rikkahub.data.ai.a2a.A2aAgentCard
import me.rerere.rikkahub.data.ai.a2a.A2aCapabilities
import me.rerere.rikkahub.data.ai.a2a.A2aClient
import me.rerere.rikkahub.data.ai.a2a.A2aSkill
import me.rerere.rikkahub.data.ai.a2a.createA2aTool
import okhttp3.OkHttpClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.awaitCancellation
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.dao.WorkflowDAO
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalStatus
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.model.Assistant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.util.concurrent.atomic.AtomicInteger
import kotlin.uuid.Uuid

private typealias WorkflowTestStep = suspend (JsonObject) -> JsonObject

@RunWith(AndroidJUnit4::class)
class WorkflowEngineE2ETest {
    private lateinit var database: AppDatabase
    private lateinit var dao: WorkflowDAO

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
        ).openHelperFactory(RequerySQLiteOpenHelperFactory()).build()
        dao = database.workflowDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun goalPlannerOrchestratorApprovalAndResumeCompletePersistedWorkflow() = runBlocking {
        val calls = mutableListOf<String>()
        val (app, engine) = createEngine(threeStepPlan) { input ->
            val step = input.getValue("step").jsonPrimitive.content
            calls += step
            buildJsonObject { put("ok", true); put("result", step) }
        }
        try {
            val context = executionContext()
            val runId = engine.start(context, "Prepare, review and publish a note")
            val steps = dao.getSteps(runId)
            assertEquals("WAITING_APPROVAL", dao.getRun(runId)?.status)
            assertEquals(listOf("SUCCEEDED", "WAITING_APPROVAL", "PENDING"), steps.map { it.status })
            assertEquals(listOf("prepare"), calls)

            val approval = dao.getApprovals(steps[1].id).single()
            val digest = workflowParameterDigest(steps[1].inputJson!!)
            assertEquals(
                runId,
                engine.resumeAfterApproval(
                    context, approval.id, digest, WorkflowApprovalDecision(true, "chief"),
                ),
            )
            assertEquals("COMPLETED", dao.getRun(runId)?.status)
            assertEquals(listOf("SUCCEEDED", "SUCCEEDED", "SUCCEEDED"), dao.getSteps(runId).map { it.status })
            assertEquals(listOf("prepare", "review", "publish"), calls)
            assertTrue(dao.getEvents(runId).any { it.eventType == "APPROVAL_DECIDED" })
        } finally {
            app.close()
        }
    }

    @Test
    fun rejectedApprovalCancelsCurrentAndRemainingStepsAtomically() = runBlocking {
        val (app, engine) = createEngine(threeStepPlan) { input ->
            buildJsonObject { put("ok", true); put("result", input.getValue("step").jsonPrimitive.content) }
        }
        try {
            val context = executionContext()
            val runId = engine.start(context, "Prepare, review and publish a note")
            val review = dao.getSteps(runId)[1]
            val approval = dao.getApprovals(review.id).single()
            assertEquals(
                runId,
                engine.resumeAfterApproval(
                    context, approval.id, workflowParameterDigest(review.inputJson!!),
                    WorkflowApprovalDecision(false, "chief"),
                ),
            )
            assertEquals("CANCELLED", dao.getRun(runId)?.status)
            assertEquals(listOf("SUCCEEDED", "CANCELLED", "CANCELLED"), dao.getSteps(runId).map { it.status })
            assertEquals(WorkflowApprovalStatus.REJECTED, dao.getApproval(approval.id)?.status)
        } finally {
            app.close()
        }
    }

    @Test
    fun failedStepIsPersistedAndDependentStepDoesNotExecute() = runBlocking {
        val calls = mutableListOf<String>()
        val (app, engine) = createEngine(failurePlan) { input ->
            val step = input.getValue("step").jsonPrimitive.content
            calls += step
            if (step == "fail") error("expected test failure")
            buildJsonObject { put("ok", true) }
        }
        try {
            val runId = engine.start(executionContext(), "Run a step that fails")
            assertEquals("FAILED", dao.getRun(runId)?.status)
            assertEquals(listOf("FAILED", "PENDING"), dao.getSteps(runId).map { it.status })
            assertEquals(listOf("fail"), calls)
            assertEquals("FAILED", dao.getAttempts(dao.getSteps(runId).first().id).single().status)
        } finally {
            app.close()
        }
    }

    @Test
    fun interruptedStepRecoveryBlocksBlindRetryAndAllowsSafeCancellation() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val (app, engine) = createEngine(singleStepPlan) {
            entered.complete(Unit)
            awaitCancellation()
        }
        try {
            val context = executionContext()
            val runId = "id-1"
            val execution = launch { engine.start(context, "Perform an external action") }
            entered.await()
            execution.cancelAndJoin()

            val recovery = WorkflowStartupRecoveryRunner(
                dao = dao,
                reconciliationProvider = FailClosedWorkflowReconciliationProvider(UnavailableExternalEvidenceSource()),
                now = { 900L },
            )
            assertEquals(1, recovery.run())
            assertEquals("PAUSED", dao.getRun(runId)?.status)
            val step = dao.getSteps(runId).single()
            val attempt = dao.getAttempts(step.id).single()
            assertTrue(attempt.outcomeUnknown)
            assertFalse(dao.insertAttempt(
                WorkflowStepAttemptEntity(
                    id = "retry-attempt", stepExecutionId = step.id, attemptNumber = 2,
                    status = "PENDING", inputJson = step.inputJson, outputJson = null,
                    error = null, outcomeUnknown = false, startedAt = 901L, finishedAt = null,
                )
            ))
            assertTrue(engine.cancel(runId))
            assertEquals("CANCELLED", dao.getRun(runId)?.status)
            assertTrue(dao.getEvents(runId).any { it.eventType == "RUN_RECOVERED" })
        } finally {
            app.close()
        }
    }

    @Test
    fun waitingApprovalCanBeCancelledWithoutResumingToolExecution() = runBlocking {
        val calls = mutableListOf<String>()
        val (app, engine) = createEngine(threeStepPlan) { input ->
            calls += input.getValue("step").jsonPrimitive.content
            buildJsonObject { put("ok", true) }
        }
        try {
            val runId = engine.start(executionContext(), "Prepare, review and publish")
            assertTrue(engine.cancel(runId))
            assertEquals("CANCELLED", dao.getRun(runId)?.status)
            assertEquals(listOf("SUCCEEDED", "CANCELLED", "CANCELLED"), dao.getSteps(runId).map { it.status })
            assertEquals(listOf("prepare"), calls)
            assertTrue(dao.getEvents(runId).any { it.eventType == "APPROVAL_DECIDED" })
        } finally {
            app.close()
        }
    }


    @Test
    fun productionProviderPlanningUsageScopedApprovalAndA2aAdapterPersistEndToEnd(): Unit = runBlocking {
        var plannedToolName = ""
        val model = Model(modelId = "workflow-planner", displayName = "Workflow Planner")
        val providerSetting = ProviderSetting.OpenAI(models = listOf(model))
        val configuredContext = executionContext().copy(
            settings = Settings(providers = listOf(providerSetting)),
            model = model,
        )
        val providerManager = ProviderManager(
            OkHttpClient(),
            InstrumentationRegistry.getInstrumentation().targetContext,
            AccountCredentialProvider { _, _ -> error("API-key provider must not request OAuth credentials") },
        )
        providerManager.registerProvider("openai", object : Provider<ProviderSetting.OpenAI> {
            override suspend fun listModels(providerSetting: ProviderSetting.OpenAI): List<Model> = listOf(model)
            override suspend fun generateText(
                providerSetting: ProviderSetting.OpenAI,
                messages: List<UIMessage>,
                params: TextGenerationParams,
            ): TextGenerationResult = TextGenerationResult(
                id = "workflow-plan-response",
                model = params.model.modelId,
                message = UIMessage.assistant(
                    """{"name":"A2A production workflow","steps":[{"key":"delegate","toolName":"$plannedToolName","arguments":{"message":"run delegated task"}}]}"""
                ),
                usage = TokenUsage(promptTokens = 31, completionTokens = 12),
            )
            override suspend fun streamText(
                providerSetting: ProviderSetting.OpenAI,
                messages: List<UIMessage>,
                params: TextGenerationParams,
            ): Flow<StreamChunk> = flow { error("Workflow planner must use generateText") }
        })

        val server = ServerSocket(0)
        server.soTimeout = 10_000
        val responseFailure = CompletableDeferred<Throwable?>()
        val serverThread = thread(start = true, name = "workflow-a2a-mock-server") {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 10_000
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(':').trim().toInt()
                        }
                    }
                    val body = CharArray(contentLength)
                    var offset = 0
                    while (offset < contentLength) {
                        val count = reader.read(body, offset, contentLength - offset)
                        if (count < 0) break
                        offset += count
                    }
                    check(offset == contentLength) { "Mock A2A server received an incomplete request" }
                    val request = Json.parseToJsonElement(String(body)).jsonObject
                    val id = request["id"]?.jsonPrimitive?.content ?: error("Missing JSON-RPC id")
                    val payload = """{"jsonrpc":"2.0","id":"$id","result":{"status":"completed","agent":"workflow-a2a","task":"run delegated task"}}"""
                    val bytes = payload.toByteArray(Charsets.UTF_8)
                    val headers = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                    socket.getOutputStream().apply {
                        write(headers.toByteArray(Charsets.UTF_8))
                        write(bytes)
                        flush()
                    }
                }
                responseFailure.complete(null)
            } catch (error: Throwable) {
                responseFailure.complete(error)
            }
        }

        try {
            val endpoint = "http://127.0.0.1:${server.localPort}/a2a"
            val card = A2aAgentCard(
                name = "Workflow Agent",
                url = endpoint,
                capabilities = A2aCapabilities(),
                skills = listOf(A2aSkill("delegate", "Delegate", "Execute a delegated task")),
            )
            val rawA2aTool = createA2aTool(card, card.skills.single(), A2aClient(OkHttpClient()))
            plannedToolName = rawA2aTool.name
            val approvedA2aTool = rawA2aTool.copy(
                needsApproval = { true },
                execute = { error("Approval-gated A2A tool must not use the legacy execution path") },
                executeWithApproval = { arguments, approved ->
                    check(approved) { "A2A execution requires explicit approval" }
                    rawA2aTool.execute(arguments)
                },
            )
            val tools = listOf(approvedA2aTool)
            val usageRecorder = UsageRecorder(database.usageRecordDao(), this)
            val planner = WorkflowGoalPlanner(
                toolCatalog = WorkflowToolCatalog { tools },
                generator = ProviderWorkflowGoalPlanGenerator(providerManager, usageRecorder),
                newPlanId = { "r8-production-adapter-plan" },
            )
            val registryFactory = WorkflowStepHandlerRegistryFactory {
                ScopedR5WorkflowStepHandlerRegistry.fromTools(tools, dao)
            }
            val orchestrator = WorkflowOrchestrator(
                dao = dao,
                handlers = registryFactory,
                approvalGate = WorkflowApprovalGate(dao, PendingWorkflowApprovalDecisionProvider()),
            )
            val engine = WorkflowEngine(planner, orchestrator)

            val runId = engine.start(configuredContext, "Delegate a task to the A2A agent")
            val waitingStep = dao.getSteps(runId).single()
            assertEquals("WAITING_APPROVAL", dao.getRun(runId)?.status)
            assertEquals("WAITING_APPROVAL", waitingStep.status)
            assertEquals(WorkflowApprovalStatus.PENDING, dao.getApprovals(waitingStep.id).single().status)
            val approval = dao.getApprovals(waitingStep.id).single()
            assertEquals(
                runId,
                engine.resumeAfterApproval(
                    configuredContext,
                    approval.id,
                    workflowParameterDigest(waitingStep.inputJson!!),
                    WorkflowApprovalDecision(true, "chief"),
                ),
            )
            yield()
            val completedStep = dao.getSteps(runId).single()
            val attempt = dao.getAttempts(completedStep.id).single()
            val usage = database.usageRecordDao().getTotalsBySource(0).single { it.source == UsageSource.CHAT.name }
            assertEquals("COMPLETED", dao.getRun(runId)?.status)
            assertEquals("SUCCEEDED", completedStep.status)
            assertEquals("SUCCEEDED", attempt.status)
            assertTrue(attempt.outputJson.orEmpty().contains("workflow-a2a"))
            assertEquals(31L, usage.promptTokens)
            assertEquals(12L, usage.completionTokens)
            assertEquals(1, dao.getEvents(runId).count { it.eventType == "APPROVAL_DECIDED" })
            assertEquals(null, responseFailure.await())
        } finally {
            server.close()
            serverThread.join(2_000)
        }
    }

    private fun createEngine(
        planJson: String,
        behavior: WorkflowTestStep,
    ): Pair<KoinApplication, WorkflowEngine> {
        val idCounter = AtomicInteger()
        val approvalCounter = AtomicInteger()
        val tools = listOf(
            Tool(
                name = "record",
                description = "Record a test workflow step",
                needsApproval = { arguments ->
                    arguments.jsonObject["step"]?.jsonPrimitive?.content == "review"
                },
                execute = { listOf(UIMessagePart.Text("recorded")) },
            ),
        )
        val handler = object : WorkflowStepHandler {
            override val type: String = "record"
            override suspend fun execute(input: JsonObject): JsonObject {
                val arguments = input["arguments"] as? JsonObject
                    ?: error("Workflow test handler requires the production tool input envelope")
                return behavior(arguments)
            }
        }
        val registry = object : WorkflowStepHandlerRegistry {
            override fun resolve(type: String): WorkflowStepHandler? = handler.takeIf { it.type == type }
        }
        val testModule = module {
            single<WorkflowDAO> { dao }
            single<WorkflowToolCatalog> { WorkflowToolCatalog { _ -> tools } }
            single<WorkflowGoalPlanGenerator> { WorkflowGoalPlanGenerator { _, _, _ -> planJson } }
            single<WorkflowGoalPlanner> {
                WorkflowGoalPlanner(
                    toolCatalog = get<WorkflowToolCatalog>(),
                    generator = get<WorkflowGoalPlanGenerator>(),
                    newPlanId = { "test-plan" },
                )
            }
            single<WorkflowStepHandlerRegistryFactory> {
                WorkflowStepHandlerRegistryFactory { _ -> registry }
            }
            single<WorkflowApprovalDecisionProvider> { PendingWorkflowApprovalDecisionProvider() }
            single<WorkflowApprovalGate> {
                WorkflowApprovalGate(
                    dao = get<WorkflowDAO>(),
                    decisionProvider = get<WorkflowApprovalDecisionProvider>(),
                    now = { 500L },
                    newId = { "approval-" + approvalCounter.incrementAndGet() },
                )
            }
            single<WorkflowOrchestrator> {
                WorkflowOrchestrator(
                    dao = get<WorkflowDAO>(),
                    handlers = get<WorkflowStepHandlerRegistryFactory>(),
                    approvalGate = get<WorkflowApprovalGate>(),
                    now = { 600L + idCounter.get() },
                    newId = { "id-" + idCounter.incrementAndGet() },
                )
            }
            single<WorkflowEngine> {
                WorkflowEngine(
                    planner = get<WorkflowGoalPlanner>(),
                    orchestrator = get<WorkflowOrchestrator>(),
                )
            }
        }
        val app = koinApplication { modules(testModule) }
        return app to app.koin.get<WorkflowEngine>()
    }

    private fun executionContext() = WorkflowExecutionContext(
        settings = Settings(),
        assistant = Assistant(),
        model = Model(),
        conversationId = Uuid.random(),
    )

    private companion object {
        const val threeStepPlan = """{"name":"Test goal","steps":[
            {"key":"prepare","toolName":"record","arguments":{"step":"prepare"}},
            {"key":"review","toolName":"record","arguments":{"step":"review"},"dependsOn":["prepare"]},
            {"key":"publish","toolName":"record","arguments":{"step":"publish"},"dependsOn":["review"]}
        ]}"""
        const val failurePlan = """{"name":"Failure goal","steps":[
            {"key":"fail","toolName":"record","arguments":{"step":"fail"}},
            {"key":"after","toolName":"record","arguments":{"step":"after"},"dependsOn":["fail"]}
        ]}"""
        const val singleStepPlan = """{"name":"External goal","steps":[
            {"key":"external","toolName":"record","arguments":{"step":"external"}}
        ]}"""
    }
}
