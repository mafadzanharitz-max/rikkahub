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
