package me.rerere.rikkahub.ui.pages.workflow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.db.dao.WorkflowDAO
import me.rerere.rikkahub.data.db.entity.WorkflowEventEntity
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepExecutionEntity

data class WorkflowRunHistoryEntry(
    val run: WorkflowRunEntity,
    val steps: List<WorkflowStepExecutionEntity>,
    val attemptsByStep: Map<String, List<WorkflowStepAttemptEntity>>,
    val events: List<WorkflowEventEntity>,
)

/** Read-only projection of durable workflow state and append-only event history. */
class WorkflowHistoryVM(private val dao: WorkflowDAO) : ViewModel() {
    private val _runs = MutableStateFlow<List<WorkflowRunEntity>>(emptyList())
    val runs = _runs.asStateFlow()
    private val _selectedRun = MutableStateFlow<WorkflowRunHistoryEntry?>(null)
    val selectedRun = _selectedRun.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _runs.value = dao.getAllRuns()
            _selectedRun.value?.run?.id?.let { loadRun(it) }
        }
    }

    fun selectRun(runId: String) {
        viewModelScope.launch { loadRun(runId) }
    }

    fun clearSelection() { _selectedRun.value = null }

    private suspend fun loadRun(runId: String) {
        val run = dao.getRun(runId) ?: return
        val steps = dao.getSteps(runId)
        val attempts = steps.associate { step -> step.id to dao.getAttempts(step.id) }
        _selectedRun.value = WorkflowRunHistoryEntry(run, steps, attempts, dao.getEvents(runId))
    }
}
