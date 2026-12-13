package me.rerere.rikkahub.data.db.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.data.db.AppDatabase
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
            dao.insertAttempt(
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
            )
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
        assertEquals(1, events.size)
        assertEquals("RUN_STATUS_CHANGED", events.single().eventType)
        assertEquals("PLANNED", events.single().fromStatus)
        assertEquals("RUNNING", events.single().toStatus)

        assertTrue(dao.transitionRunStatus("run", "RUNNING", "COMPLETED", 400))
        assertFalse(dao.transitionRunStatus("run", "COMPLETED", "RUNNING", 500))
        assertEquals(2, dao.getEvents("run").size)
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
        assertTrue(dao.getEvents("run").isEmpty())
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
        assertEquals(2, dao.getEvents("run").size)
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
        assertTrue(dao.getEvents("run").isEmpty())
    }
}
