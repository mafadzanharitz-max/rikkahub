package me.rerere.rikkahub.ui.pages.workflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun WorkflowHistoryPage(vm: WorkflowHistoryVM = koinViewModel()) {
    val runs by vm.runs.collectAsStateWithLifecycle()
    val selectedRun by vm.selectedRun.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val loadError by vm.loadError.collectAsStateWithLifecycle()
    WorkflowHistoryContent(
        runs = runs,
        selectedRun = selectedRun,
        onSelectRun = vm::selectRun,
        onClearSelection = vm::clearSelection,
        onRefresh = vm::refresh,
        isLoading = isLoading,
        loadError = loadError,
    )
}

@Composable
internal fun WorkflowHistoryContent(
    runs: List<WorkflowRunEntity>,
    selectedRun: WorkflowRunHistoryEntry?,
    onSelectRun: (String) -> Unit,
    onClearSelection: () -> Unit,
    onRefresh: () -> Unit,
    isLoading: Boolean = false,
    loadError: String? = null,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selectedRun == null) "Workflow history" else "Workflow result") },
                navigationIcon = { BackButton() },
                actions = { TextButton(onClick = onRefresh) { Text("Refresh") } },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp) + padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                loadError != null -> {
                    item {
                        Text(loadError, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 24.dp))
                        TextButton(onClick = onRefresh) { Text("Retry") }
                    }
                }
                isLoading -> {
                    item {
                        Text(
                            "Loading workflow history",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
                selectedRun == null -> {
                    item {
                        if (runs.isEmpty()) {
                            Text("No workflow runs yet", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 24.dp))
                        } else {
                            CardGroup(title = { Text("Recent runs") }) {
                                runs.forEach { run ->
                                    item(
                                        onClick = { onSelectRun(run.id) },
                                        leadingContent = { WorkflowStatusMark(run.status) },
                                        headlineContent = {
                                            Text(run.goal, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMediumEmphasized)
                                        },
                                        supportingContent = { Text(run.status + " · " + formatWorkflowTime(run.updatedAt)) },
                                        trailingContent = { Text("›") },
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    item {
                        TextButton(onClick = onClearSelection) { Text("All workflow runs") }
                        CardGroup(title = { Text("Result") }) {
                            item(
                                headlineContent = { Text(selectedRun.run.goal, style = MaterialTheme.typography.titleMediumEmphasized) },
                                supportingContent = { Text(selectedRun.run.status + " · " + formatWorkflowTime(selectedRun.run.updatedAt)) },
                            )
                        }
                    }
                    item {
                        CardGroup(title = { Text("Steps") }) {
                            selectedRun.steps.forEach { step ->
                                val attempts = selectedRun.attemptsByStep[step.id].orEmpty()
                                item(
                                    leadingContent = { WorkflowStatusMark(step.status) },
                                    headlineContent = { Text((step.stepIndex + 1).toString() + ". " + step.stepKey, style = MaterialTheme.typography.titleSmallEmphasized) },
                                    supportingContent = {
                                        val latestAttempt = attempts.lastOrNull()
                                        val detail = latestAttempt?.error ?: latestAttempt?.outputJson ?: step.error
                                        Text(listOfNotNull(step.status, detail?.take(180)).joinToString(" · "), maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    },
                                    trailingContent = { Text(attempts.size.toString() + "×") },
                                )
                            }
                        }
                    }
                    item {
                        CardGroup(title = { Text("Event history") }) {
                            if (selectedRun.events.isEmpty()) {
                                item(headlineContent = { Text("No events recorded") })
                            } else {
                                selectedRun.events.forEach { event ->
                                    item(
                                        headlineContent = { Text(event.eventType, style = MaterialTheme.typography.titleSmallEmphasized) },
                                        supportingContent = {
                                            val transition = listOfNotNull(event.fromStatus, event.toStatus).joinToString(" → ")
                                            Text(
                                                listOfNotNull(transition.takeIf { it.isNotBlank() }, formatWorkflowTime(event.createdAt), event.payloadJson?.take(120)).joinToString(" · "),
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowStatusMark(status: String) {
    val color = when (status) {
        "COMPLETED", "SUCCEEDED", "APPROVED" -> MaterialTheme.colorScheme.tertiaryContainer
        "FAILED", "REJECTED" -> MaterialTheme.colorScheme.errorContainer
        "RUNNING", "WAITING_APPROVAL", "PAUSED" -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(color = color, contentColor = MaterialTheme.colorScheme.onSurface, shape = MaterialShapes.Cookie9Sided.toShape()) {
        Text(status.take(1), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

private fun formatWorkflowTime(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))
