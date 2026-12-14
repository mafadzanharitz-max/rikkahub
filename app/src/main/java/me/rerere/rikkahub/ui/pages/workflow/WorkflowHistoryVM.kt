package me.rerere.rikkahub.ui.pages.workflow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()
    private val _loadError = MutableStateFlow<String?>(null)
    val loadError = _loadError.asStateFlow()

    private var loadJob: Job? = null
    private var loadGeneration = 0L

    init {
        refresh()
    }

    fun refresh() {
        val selectedRunId = _selectedRun.value?.run?.id
        launchLoad("Unable to load workflow history") {
            _runs.value = dao.getAllRuns()
            if (selectedRunId != null) {
                _selectedRun.value = loadRun(selectedRunId)
            }
        }
    }

    fun selectRun(runId: String) {
        _selectedRun.value = null
        launchLoad("Unable to load workflow result") {
            _selectedRun.value = loadRun(runId)
        }
    }

    fun clearSelection() {
        loadGeneration++
        loadJob?.cancel()
        loadJob = null
        _selectedRun.value = null
        _isLoading.value = false
        _loadError.value = null
    }

    private fun launchLoad(errorMessage: String, block: suspend () -> Unit) {
        val generation = ++loadGeneration
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            _loadError.value = null
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _loadError.value = errorMessage
            } finally {
                if (generation == loadGeneration) {
                    _isLoading.value = false
                }
            }
        }
    }

    private suspend fun loadRun(runId: String): WorkflowRunHistoryEntry? {
        val run = dao.getRun(runId) ?: return null
        val steps = dao.getSteps(runId)
        val attempts = steps.associate { step -> step.id to dao.getAttempts(step.id) }
        return WorkflowRunHistoryEntry(run, steps, attempts, dao.getEvents(runId))
    }
}
