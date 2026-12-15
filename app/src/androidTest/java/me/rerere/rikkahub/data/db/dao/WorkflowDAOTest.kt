package me.rerere.rikkahub.data.db.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalEntity
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalStatus
import me.rerere.rikkahub.data.db.entity.WorkflowDefinitionEntity
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepExecutionEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkflowDAOTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: WorkflowDAO

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
        ).openHelperFactory(RequerySQLiteOpenHelperFactory()).build()
        dao = database.workflowDao()
        runBlocking {
            dao.insertDefinition(
                WorkflowDefinitionEntity(
                    workflowId = "workflow",
                    version = 1,
                    name = "Test workflow",
                    description = "",
                    definitionJson = "{}",
                    createdAt = 100,
                )
            )
            dao.insertRun(
                WorkflowRunEntity(
                    id = "run",
                    workflowId = "workflow",
                    definitionVersion = 1,
                    goal = "test",
                    status = "PLANNED",
                    createdAt = 100,
                    updatedAt = 100,
                )
            )
            dao.insertStep(
                WorkflowStepExecutionEntity(
                    id = "step",
                    runId = "run",
                    stepKey = "first",
                    stepIndex = 0,
                    status = "PENDING",
                    inputJson = null,
                    outputJson = null,
                    error = null,
                    createdAt = 100,
                    updatedAt = 100,
                )
            )
            assertTrue(dao.insertAttempt(
                WorkflowStepAttemptEntity(
                    id = "attempt",
                    stepExecutionId = "step",
                    attemptNumber = 1,
                    status = "PENDING",
                    inputJson = null,
                    outputJson = null,
                    error = null,
                    startedAt = 100,
                    finishedAt = null,
                )
            ))
        }
    }

    @After
    fun tearDown() {
        database.close()
    }


    @Test
    fun approvalAuthorizationIsBoundToExactRunningAttemptAndDigest() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 150))
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "PENDING", "RUNNING", 160))
        assertTrue(dao.transitionStepStatus("run", "step", "PENDING", "RUNNING", 170, "attempt"))
        assertFalse(dao.isAttemptApprovalAuthorized("attempt", "digest"))
        dao.insertApproval(WorkflowApprovalEntity(
            id = "auth", runId = "run", stepExecutionId = "step", attemptId = "attempt",
            parameterDigest = "digest", status = WorkflowApprovalStatus.PENDING, requestedAt = 180,
            decidedAt = null, decidedBy = null, decisionPayload = null,
        ))
        assertTrue(dao.decideApproval("auth", "digest", WorkflowApprovalStatus.APPROVED, 190, "chief"))
        assertTrue(dao.isAttemptApprovalAuthorized("attempt", "digest"))
        assertFalse(dao.isAttemptApprovalAuthorized("attempt", "other"))
        assertFalse(dao.isAttemptApprovalAuthorized("other-attempt", "digest"))
    }

    @Test
    fun allRunsAreReturnedNewestFirst(): Unit = runBlocking {
        dao.insertRun(WorkflowRunEntity(
            id = "run-new", workflowId = "workflow", definitionVersion = 1,
            goal = "newest", status = "COMPLETED", createdAt = 200, updatedAt = 250,
        ))
        assertEquals(listOf("run-new", "run"), dao.getAllRuns().map { it.id })
    }

    @Test
    fun runTransitionIsCompareAndSetAndAppendsExactlyOneEvent() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertFalse(dao.transitionRunStatus("run", "PLANNED", "CANCELLED", 300))

        assertEquals("RUNNING", dao.getRun("run")?.status)
        val events = dao.getEvents("run")
        assertEquals(2, events.size)
        assertEquals("RUN_STATUS_CHANGED", events.last().eventType)
        assertEquals("PLANNED", events.last().fromStatus)
        assertEquals("RUNNING", events.last().toStatus)

        assertFalse(dao.transitionRunStatus("run", "RUNNING", "COMPLETED", 400))
        assertTrue(dao.transitionStepStatus("run", "step", "PENDING", "SUCCEEDED", 350))
        assertTrue(dao.transitionRunStatus("run", "RUNNING", "COMPLETED", 400))
        assertFalse(dao.transitionRunStatus("run", "COMPLETED", "RUNNING", 500))
        assertEquals(4, dao.getEvents("run").size)
    }

    @Test
    fun completionRequiresAllChildStepsToBeTerminal() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertFalse(dao.transitionRunStatus("run", "RUNNING", "COMPLETED", 300))
        assertEquals("RUNNING", dao.getRun("run")?.status)
        assertTrue(dao.transitionStepStatus("run", "step", "PENDING", "SUCCEEDED", 400))
        assertTrue(dao.transitionRunStatus("run", "RUNNING", "COMPLETED", 500))
    }

    @Test
    fun failedStepIsNotTerminalWhileRetryMayStillBePossible() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertTrue(dao.transitionStepStatus("run", "step", "PENDING", "FAILED", 300))
        assertFalse(dao.transitionRunStatus("run", "RUNNING", "COMPLETED", 400))
        assertEquals("RUNNING", dao.getRun("run")?.status)
    }

    @Test
    fun unknownOutcomeBlocksNewAttempt() = runBlocking {
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "PENDING", "RUNNING", 200))
        assertTrue(dao.transitionAttemptStatus(
            "run", "step", "attempt", "RUNNING", "FAILED", 300,
            error = "External outcome not confirmed", outcomeUnknown = true, finishedAt = 300,
        ))
        val retry = WorkflowStepAttemptEntity(
            id = "attempt-2", stepExecutionId = "step", attemptNumber = 2, status = "PENDING",
            inputJson = null, outputJson = null, error = null, startedAt = 400, finishedAt = null,
        )
        assertFalse(dao.insertAttempt(retry))
        assertEquals(1, dao.getAttempts("step").size)
    }


    @Test
    fun processDeathRecoveryPausesRunAndPreservesOrderedEvents() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertTrue(dao.transitionStepStatus("run", "step", "PENDING", "RUNNING", 210))
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "PENDING", "RUNNING", 220))

        assertEquals(1, dao.recoverInterruptedRuns(300))
        assertEquals("PAUSED", dao.getRun("run")?.status)
        assertEquals("FAILED", dao.getSteps("run").single().status)
        val attempt = dao.getAttempts("step").single()
        assertEquals("FAILED", attempt.status)
        assertTrue(attempt.outcomeUnknown)
        assertEquals(300L, attempt.finishedAt)

        val events = dao.getEvents("run")
        assertEquals(
            listOf("ATTEMPT_CREATED", "RUN_STATUS_CHANGED", "STEP_STATUS_CHANGED",
                "ATTEMPT_STATUS_CHANGED", "ATTEMPT_INTERRUPTED", "STEP_INTERRUPTED", "RUN_RECOVERED"),
            events.map { it.eventType },
        )
        assertEquals(listOf("ATTEMPT_INTERRUPTED", "STEP_INTERRUPTED", "RUN_RECOVERED"),
            events.takeLast(3).map { it.eventType })
        assertEquals(0, dao.recoverInterruptedRuns(400))
    }

    @Test
    fun reconciliationClearsUnknownOutcomeAndSafelyAllowsNextAttempt() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "PENDING", "RUNNING", 210))
        assertTrue(dao.transitionAttemptStatus(
            "run", "step", "attempt", "RUNNING", "FAILED", 220,
            error = "Outcome unresolved", outcomeUnknown = true, finishedAt = 220,
        ))
        assertFalse(dao.reconcileUnknownAttempt("run", "step", "attempt", "FAILED", 230, 230, " "))
        assertTrue(dao.reconcileUnknownAttempt(
            "run", "step", "attempt", "FAILED", 240, 240,
            """{"source":"authoritative-status-check","result":"not_applied"}""",
            error = "Authoritative evidence confirms side effect was not applied",
        ))
        assertFalse(dao.getAttempts("step").single().outcomeUnknown)
        assertTrue(dao.insertAttempt(WorkflowStepAttemptEntity(
            id = "attempt-2", stepExecutionId = "step", attemptNumber = 2,
            status = "PENDING", inputJson = null, outputJson = null, error = null,
            startedAt = 250, finishedAt = null,
        )))
        val reconciled = dao.getEvents("run").last { it.eventType == "ATTEMPT_RECONCILED" }
        assertEquals("FAILED", reconciled.fromStatus)
        assertEquals("FAILED", reconciled.toStatus)
    }


    @Test
    fun confirmedSuccessfulSideEffectCannotBeRetried() = runBlocking {
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "PENDING", "RUNNING", 200))
        assertTrue(dao.transitionAttemptStatus(
            "run", "step", "attempt", "RUNNING", "SUCCEEDED", 300,
            outputJson = """{"operation":"confirmed-applied"}""", finishedAt = 300,
        ))
        assertFalse(dao.insertAttempt(WorkflowStepAttemptEntity(
            id = "attempt-2", stepExecutionId = "step", attemptNumber = 2,
            status = "PENDING", inputJson = null, outputJson = null, error = null,
            startedAt = 400, finishedAt = null,
        )))
        assertEquals(1, dao.getAttempts("step").size)
    }

    @Test
    fun runPauseResumeUsesOnlyAllowedEdges() = runBlocking {
        assertFalse(dao.transitionRunStatus("run", "PLANNED", "PAUSED", 150))
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertTrue(dao.transitionRunStatus("run", "RUNNING", "PAUSED", 300))
        assertFalse(dao.transitionRunStatus("run", "PAUSED", "COMPLETED", 350))
        assertTrue(dao.transitionRunStatus("run", "PAUSED", "RUNNING", 400))
        assertFalse(dao.transitionRunStatus("run", "RUNNING", "PLANNED", 500))
        val runEvents = dao.getEvents("run").filter { it.eventType == "RUN_STATUS_CHANGED" }
        assertEquals(listOf("RUNNING", "PAUSED", "RUNNING"), runEvents.map { it.toStatus })
    }

    @Test
    fun approvalDecisionRequiresExactDigestAndIsSingleUse() = runBlocking {
        dao.insertApproval(WorkflowApprovalEntity(
            id = "approval", runId = "run", stepExecutionId = "step", attemptId = "attempt",
            parameterDigest = "sha256:expected", status = WorkflowApprovalStatus.PENDING,
            requestedAt = 200, decidedAt = null, decidedBy = null, decisionPayload = null,
        ))
        assertFalse(dao.decideApproval("approval", "sha256:wrong", WorkflowApprovalStatus.APPROVED, 300, "chief"))
        assertTrue(dao.decideApproval("approval", "sha256:expected", WorkflowApprovalStatus.APPROVED, 400, "chief", "{}"))
        assertFalse(dao.decideApproval("approval", "sha256:expected", WorkflowApprovalStatus.REJECTED, 500, "chief"))
        assertEquals(WorkflowApprovalStatus.APPROVED, dao.getApprovals("step").single().status)
        assertEquals("APPROVAL_DECIDED", dao.getEvents("run").last().eventType)
    }

    @Test
    fun failedEventInsertRollsBackStepStatusUpdate() = runBlocking {
        var failed = false
        try {
            dao.transitionStepStatus(
                runId = "run",
                stepExecutionId = "step",
                expectedStatus = "PENDING",
                newStatus = "RUNNING",
                updatedAt = 200,
                attemptId = "missing-attempt",
            )
        } catch (_: Exception) {
            failed = true
        }

        assertTrue("Invalid event foreign key must abort the transaction", failed)
        assertEquals("PENDING", dao.getSteps("run").single().status)
        assertEquals(1, dao.getEvents("run").size)
    }

    @Test
    fun attemptTransitionRecordsUnknownOutcomeAndKeepsTerminalAttemptImmutable() = runBlocking {
        assertTrue(
            dao.transitionAttemptStatus(
                runId = "run",
                stepExecutionId = "step",
                attemptId = "attempt",
                expectedStatus = "PENDING",
                newStatus = "RUNNING",
                updatedAt = 200,
            )
        )
        assertTrue(
            dao.transitionAttemptStatus(
                runId = "run",
                stepExecutionId = "step",
                attemptId = "attempt",
                expectedStatus = "RUNNING",
                newStatus = "FAILED",
                updatedAt = 300,
                error = "External outcome not confirmed",
                outcomeUnknown = true,
                finishedAt = 300,
            )
        )
        assertFalse(
            dao.transitionAttemptStatus(
                runId = "run",
                stepExecutionId = "step",
                attemptId = "attempt",
                expectedStatus = "FAILED",
                newStatus = "RUNNING",
                updatedAt = 400,
            )
        )

        val attempt = dao.getAttempts("step").single()
        assertEquals("FAILED", attempt.status)
        assertTrue(attempt.outcomeUnknown)
        assertEquals(300L, attempt.finishedAt)
        assertEquals(3, dao.getEvents("run").size)
    }


    @Test
    fun atomicApprovalDecisionTransitionsApprovalAttemptStepAndRunTogether() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertTrue(dao.transitionStepStatus("run", "step", "PENDING", "RUNNING", 210, "attempt"))
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "PENDING", "RUNNING", 220))
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "RUNNING", "WAITING_APPROVAL", 230))
        assertTrue(dao.transitionStepStatus("run", "step", "RUNNING", "WAITING_APPROVAL", 240, "attempt"))
        assertTrue(dao.transitionRunStatus("run", "RUNNING", "WAITING_APPROVAL", 250))
        dao.insertApproval(WorkflowApprovalEntity(
            id = "approval-atomic", runId = "run", stepExecutionId = "step", attemptId = "attempt",
            parameterDigest = "digest", status = WorkflowApprovalStatus.PENDING,
            requestedAt = 250, decidedAt = null, decidedBy = null, decisionPayload = null,
        ))

        assertFalse(dao.decideAndTransitionApproval(
            "approval-atomic", "wrong", WorkflowApprovalStatus.APPROVED, 300, "chief",
        ))
        assertEquals("PENDING", dao.getApproval("approval-atomic")?.status)
        assertEquals("WAITING_APPROVAL", dao.getAttempts("step").single().status)
        assertEquals("WAITING_APPROVAL", dao.getSteps("run").single().status)
        assertEquals("WAITING_APPROVAL", dao.getRun("run")?.status)

        assertTrue(dao.decideAndTransitionApproval(
            "approval-atomic", "digest", WorkflowApprovalStatus.APPROVED, 400, "chief",
        ))
        assertEquals(WorkflowApprovalStatus.APPROVED, dao.getApproval("approval-atomic")?.status)
        assertEquals("RUNNING", dao.getAttempts("step").single().status)
        assertEquals("RUNNING", dao.getSteps("run").single().status)
        assertEquals("RUNNING", dao.getRun("run")?.status)
        assertFalse(dao.decideAndTransitionApproval(
            "approval-atomic", "digest", WorkflowApprovalStatus.REJECTED, 500, "chief",
        ))
        assertEquals(
            listOf("APPROVAL_DECIDED", "ATTEMPT_STATUS_CHANGED", "STEP_STATUS_CHANGED", "RUN_STATUS_CHANGED"),
            dao.getEvents("run").takeLast(4).map { it.eventType },
        )
    }

    @Test
    fun resumeAfterApprovalRestoresPriorOutputAndExecutesCursorThenNextStep() = runBlocking {
        val plan = me.rerere.rikkahub.workflow.WorkflowPlan(
            id = "resume-workflow", version = 1, name = "Resume workflow",
            steps = listOf(
                me.rerere.rikkahub.workflow.WorkflowStepSpec(
                    "pre", 0, "record", """{"step":"pre"}""",
                ),
                me.rerere.rikkahub.workflow.WorkflowStepSpec(
                    "first", 1, "record", """{"step":"first"}""", requiresApproval = true,
                ),
                me.rerere.rikkahub.workflow.WorkflowStepSpec(
                    "second", 2, "record", """{"step":"second"}""",
                    condition = me.rerere.rikkahub.workflow.WorkflowCondition("pre", "ready", "true"),
                ),
            ),
        )
        dao.insertDefinition(WorkflowDefinitionEntity(
            workflowId = plan.id, version = 1, name = plan.name, description = "",
            definitionJson = me.rerere.rikkahub.workflow.WorkflowPlanSnapshotCodec.encode(plan),
            createdAt = 100,
        ))
        dao.insertRun(WorkflowRunEntity(
            id = "resume-run", workflowId = plan.id, definitionVersion = 1, goal = "resume",
            status = "PLANNED", createdAt = 100, updatedAt = 100,
        ))
        val pre = WorkflowStepExecutionEntity(
            id = "resume-step-pre", runId = "resume-run", stepKey = "pre", stepIndex = 0,
            status = "PENDING", inputJson = """{"step":"pre"}""", outputJson = null,
            error = null, createdAt = 100, updatedAt = 100,
        )
        val first = WorkflowStepExecutionEntity(
            id = "resume-step-1", runId = "resume-run", stepKey = "first", stepIndex = 1,
            status = "PENDING", inputJson = """{"step":"first"}""", outputJson = null,
            error = null, createdAt = 100, updatedAt = 100,
        )
        val second = WorkflowStepExecutionEntity(
            id = "resume-step-2", runId = "resume-run", stepKey = "second", stepIndex = 2,
            status = "PENDING", inputJson = """{"step":"second"}""", outputJson = null,
            error = null, createdAt = 100, updatedAt = 100,
        )
        dao.insertStep(pre)
        dao.insertStep(first)
        dao.insertStep(second)
        assertTrue(dao.transitionRunStatus("resume-run", "PLANNED", "RUNNING", 110))

        assertTrue(dao.insertAttempt(WorkflowStepAttemptEntity(
            id = "pre-attempt", stepExecutionId = pre.id, attemptNumber = 1,
            status = "PENDING", inputJson = pre.inputJson, outputJson = null, error = null,
            startedAt = 120, finishedAt = null,
        )))
        assertTrue(dao.transitionAttemptStatus("resume-run", pre.id, "pre-attempt", "PENDING", "RUNNING", 130))
        assertTrue(dao.transitionStepStatus("resume-run", pre.id, "PENDING", "RUNNING", 140, "pre-attempt"))
        assertTrue(dao.transitionAttemptStatus(
            "resume-run", pre.id, "pre-attempt", "RUNNING", "SUCCEEDED", 150,
            outputJson = """{"ready":true}""", finishedAt = 150,
        ))
        assertTrue(dao.transitionStepStatus("resume-run", pre.id, "RUNNING", "SUCCEEDED", 160, "pre-attempt"))

        assertTrue(dao.insertAttempt(WorkflowStepAttemptEntity(
            id = "resume-attempt", stepExecutionId = first.id, attemptNumber = 1,
            status = "PENDING", inputJson = first.inputJson, outputJson = null, error = null,
            startedAt = 170, finishedAt = null,
        )))
        assertTrue(dao.transitionAttemptStatus(
            "resume-run", first.id, "resume-attempt", "PENDING", "RUNNING", 180,
        ))
        assertTrue(dao.transitionStepStatus("resume-run", first.id, "PENDING", "RUNNING", 190, "resume-attempt"))
        assertTrue(dao.transitionAttemptStatus(
            "resume-run", first.id, "resume-attempt", "RUNNING", "WAITING_APPROVAL", 200,
        ))
        assertTrue(dao.transitionStepStatus(
            "resume-run", first.id, "RUNNING", "WAITING_APPROVAL", 210, "resume-attempt",
        ))
        assertTrue(dao.transitionRunStatus("resume-run", "RUNNING", "WAITING_APPROVAL", 220))
        dao.insertApproval(WorkflowApprovalEntity(
            id = "resume-approval", runId = "resume-run", stepExecutionId = first.id,
            attemptId = "resume-attempt", parameterDigest = "resume-digest",
            status = WorkflowApprovalStatus.PENDING, requestedAt = 220,
            decidedAt = null, decidedBy = null, decisionPayload = null,
        ))

        val executed = mutableListOf<String>()
        val handler = object : me.rerere.rikkahub.workflow.WorkflowStepHandler {
            override val type = "record"
            override suspend fun execute(input: kotlinx.serialization.json.JsonObject): kotlinx.serialization.json.JsonObject {
                executed += input.getValue("step").toString().trim('"')
                return kotlinx.serialization.json.JsonObject(mapOf(
                    "ready" to kotlinx.serialization.json.JsonPrimitive(true),
                    "ok" to kotlinx.serialization.json.JsonPrimitive(true),
                    "result" to kotlinx.serialization.json.JsonPrimitive("done"),
                ))
            }
        }
        val orchestrator = me.rerere.rikkahub.workflow.WorkflowOrchestrator(
            dao,
            object : me.rerere.rikkahub.workflow.WorkflowStepHandlerRegistry {
                override fun resolve(type: String) = handler.takeIf { it.type == type }
            },
            me.rerere.rikkahub.workflow.WorkflowApprovalGate(
                dao, me.rerere.rikkahub.workflow.PendingWorkflowApprovalDecisionProvider(),
            ),
            now = { 300L },
            newId = { "resume-attempt-2" },
        )

        assertEquals(
            "resume-run",
            orchestrator.resumeAfterApproval(
                "resume-approval", "resume-digest",
                me.rerere.rikkahub.workflow.WorkflowApprovalDecision(true, "chief"),
            ),
        )
        assertEquals(listOf("first", "second"), executed)
        assertEquals("COMPLETED", dao.getRun("resume-run")?.status)
        assertEquals(listOf("SUCCEEDED", "SUCCEEDED", "SUCCEEDED"), dao.getSteps("resume-run").map { it.status })
        assertEquals("SUCCEEDED", dao.getAttempts(first.id).single().status)
        assertEquals("SUCCEEDED", dao.getAttempts(second.id).single().status)
        assertEquals("""{"ready":true}""", dao.getAttempts(pre.id).single().outputJson)
    }

    @Test
    fun rejectedApprovalCancelsCursorAndRunWithoutExecutingHandler() = runBlocking {
        assertTrue(dao.transitionRunStatus("run", "PLANNED", "RUNNING", 200))
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "PENDING", "RUNNING", 210))
        assertTrue(dao.transitionStepStatus("run", "step", "PENDING", "RUNNING", 220, "attempt"))
        assertTrue(dao.transitionAttemptStatus("run", "step", "attempt", "RUNNING", "WAITING_APPROVAL", 230))
        assertTrue(dao.transitionStepStatus("run", "step", "RUNNING", "WAITING_APPROVAL", 240, "attempt"))
        assertTrue(dao.transitionRunStatus("run", "RUNNING", "WAITING_APPROVAL", 250))
        dao.insertApproval(WorkflowApprovalEntity(
            id = "approval-rejected", runId = "run", stepExecutionId = "step", attemptId = "attempt",
            parameterDigest = "reject-digest", status = WorkflowApprovalStatus.PENDING,
            requestedAt = 250, decidedAt = null, decidedBy = null, decisionPayload = null,
        ))
        assertTrue(dao.decideAndTransitionApproval(
            "approval-rejected", "reject-digest", WorkflowApprovalStatus.REJECTED, 300, "chief",
        ))
        assertEquals(WorkflowApprovalStatus.REJECTED, dao.getApproval("approval-rejected")?.status)
        assertEquals("CANCELLED", dao.getAttempts("step").single().status)
        assertEquals("CANCELLED", dao.getSteps("run").single().status)
        assertEquals("CANCELLED", dao.getRun("run")?.status)
    }

    @Test
    fun invalidStatusAndInvalidAttemptCompletionAreRejectedWithoutEvents() = runBlocking {
        assertFalse(dao.transitionRunStatus("run", "PLANNED", "UNKNOWN", 200))
        assertFalse(
            dao.transitionAttemptStatus(
                runId = "run",
                stepExecutionId = "step",
                attemptId = "attempt",
                expectedStatus = "PENDING",
                newStatus = "SUCCEEDED",
                updatedAt = 200,
                finishedAt = null,
            )
        )
        assertEquals("PLANNED", dao.getRun("run")?.status)
        assertEquals("PENDING", dao.getAttempts("step").single().status)
        assertEquals(1, dao.getEvents("run").size)
    }
}
