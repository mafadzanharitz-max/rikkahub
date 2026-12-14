package me.rerere.rikkahub.workflow

import androidx.room.Room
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
            assertEquals(listOf("prepare", "review"), calls)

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
            assertEquals(listOf("prepare", "review"), calls)
            assertTrue(dao.getEvents(runId).any { it.eventType == "APPROVAL_DECIDED" })
        } finally {
            app.close()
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
