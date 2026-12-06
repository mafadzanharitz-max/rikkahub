package me.rerere.rikkahub.ui.pages.extensions.knowledge

import android.text.format.Formatter
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.File02
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.ui.components.ai.ExtensionEmptyState
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel

@Composable
fun KnowledgePage(vm: KnowledgeVM = koinViewModel()) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val reembeddingProgress by vm.reembeddingProgress.collectAsStateWithLifecycle()
    val isReembedding by vm.isReembedding.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val deleteSuccessMessage = stringResource(R.string.knowledge_page_delete_success)
    val deleteFailureMessage = stringResource(R.string.knowledge_page_delete_failed)
    val reindexSuccessMessage = stringResource(R.string.knowledge_page_reindex_success)
    val reindexFailureMessage = stringResource(R.string.knowledge_page_reindex_failed)
    var isReconciling by remember { mutableStateOf(false) }
    var reindexingSourceId by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<KnowledgeSourceEntity?>(null) }
    var isDeleting by remember { mutableStateOf(false) }
    var showManualImport by remember { mutableStateOf(false) }
    var manualTitle by remember { mutableStateOf("") }
    var manualContent by remember { mutableStateOf("") }
    var showRemoteImport by remember { mutableStateOf(false) }
    var remoteUrl by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var showActionsMenu by remember { mutableStateOf(false) }
    var showEmbeddingModelsMenu by remember { mutableStateOf(false) }
    val embeddingModels = remember(settings.providers) {
        settings.providers.filterIsInstance<ProviderSetting.OpenAI>()
            .filter { it.enabled }
            .flatMap { provider -> provider.models.filter { it.type == ModelType.EMBEDDING }.map { provider to it } }
    }
    val selectedEmbeddingModel = embeddingModels.firstOrNull { it.second.id == settings.knowledgeEmbeddingModelId }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            isImporting = true
            vm.importDocument(uri) { result ->
                isImporting = false
                coroutineScope.launch { snackbarHostState.showSnackbar(result.exceptionOrNull()?.message ?: "Document indexed") }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.knowledge_page_title)) },
                navigationIcon = { BackButton() },
                actions = {
                    Box {
                        IconButton(onClick = { showActionsMenu = true }) {
                            Icon(HugeIcons.File02, contentDescription = "Knowledge actions")
                        }
                        DropdownMenu(expanded = showActionsMenu, onDismissRequest = { showActionsMenu = false }) {
                            DropdownMenuItem(text = { Text("Import URL / GitHub") }, onClick = {
                                showActionsMenu = false
                                showRemoteImport = true
                            })
                            DropdownMenuItem(text = { Text("Import file") }, onClick = {
                                showActionsMenu = false
                                documentPicker.launch(arrayOf("*/*"))
                            })
                            DropdownMenuItem(text = { Text("Add manually") }, onClick = {
                                showActionsMenu = false
                                showManualImport = true
                            })
                            DropdownMenuItem(text = { Text("Reconcile") }, enabled = !isReconciling, onClick = {
                                showActionsMenu = false
                                isReconciling = true
                                vm.reconcile { ok ->
                                    isReconciling = false
                                    coroutineScope.launch { snackbarHostState.showSnackbar(if (ok) "Knowledge reconciled" else "Knowledge reconciliation failed") }
                                }
                            })
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Knowledge / RAG", style = MaterialTheme.typography.titleMedium)
                        Text("Disable retrieval without deleting indexed sources", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.knowledgeEnabled, onCheckedChange = vm::setKnowledgeEnabled)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Automatic embeddings", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Choose an OpenAI-compatible embedding model to enable semantic retrieval. No remote embedding requests are made until a model is selected; provider usage may be billable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box {
                        TextButton(onClick = { showEmbeddingModelsMenu = true }) {
                            Text(selectedEmbeddingModel?.let { it.first.name + " • " + it.second.displayName } ?: "Disabled — FTS only")
                        }
                        DropdownMenu(expanded = showEmbeddingModelsMenu, onDismissRequest = { showEmbeddingModelsMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Disabled — FTS only") },
                                onClick = { showEmbeddingModelsMenu = false; vm.setKnowledgeEmbeddingModel(null) },
                            )
                            embeddingModels.forEach { (provider, model) ->
                                DropdownMenuItem(
                                    text = { Text(provider.name + " • " + model.displayName) },
                                    onClick = { showEmbeddingModelsMenu = false; vm.setKnowledgeEmbeddingModel(model.id) },
                                )
                            }
                        }
                    }
                    if (embeddingModels.isEmpty()) {
                        Text("Add an embedding-type model to an OpenAI-compatible provider first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            enabled = selectedEmbeddingModel != null && !isReembedding,
                            onClick = {
                                vm.reembedStoredSources { result ->
                                    coroutineScope.launch {
                                        val message = result.fold(
                                            onSuccess = {
                                                "Re-embedding finished: ${it.embeddedChunks}/${it.totalChunks} chunks; ${it.failedSources} failed sources; ${it.skippedSources} skipped"
                                            },
                                            onFailure = { "Re-embedding failed: ${it.message ?: "unknown error"}" },
                                        )
                                        snackbarHostState.showSnackbar(message)
                                    }
                                }
                            },
                        ) { Text(if (isReembedding) "Re-embedding…" else "Re-embed missing / outdated") }
                        if (isReembedding) {
                            TextButton(onClick = vm::cancelReembedding) { Text("Cancel") }
                        }
                    }
                    reembeddingProgress?.let { progress ->
                        Text(
                            "Progress: ${progress.completedChunks}/${progress.totalChunks} chunks • ${progress.processedSources}/${progress.totalSources} sources • ${progress.failedSources} failed • ${progress.skippedSources} skipped",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (sources.isEmpty()) {
                item {
                    ExtensionEmptyState(
                        message = stringResource(R.string.knowledge_page_empty_title),
                        description = stringResource(R.string.knowledge_page_empty_description),
                        icon = HugeIcons.File02,
                    )
                }
            } else {
                item {
                    Text(
                        text = stringResource(R.string.knowledge_page_source_count, sources.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(sources, key = { it.id }) { source ->
                    KnowledgeSourceItem(
                        source = source,
                        isReindexing = reindexingSourceId == source.id,
                        onReindex = {
                            if (reindexingSourceId == null) {
                                reindexingSourceId = source.id
                                vm.reindexSource(source) { indexed ->
                                    reindexingSourceId = null
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (indexed) reindexSuccessMessage else reindexFailureMessage
                                        )
                                    }
                                }
                            }
                        },
                        onDelete = { deleteTarget = source },
                    )
                }
            }
        }
    }

    if (showRemoteImport) {
        AlertDialog(
            onDismissRequest = { if (!isImporting) showRemoteImport = false },
            title = { Text("Import from URL or GitHub") },
            text = {
                OutlinedTextField(value = remoteUrl, onValueChange = { remoteUrl = it },
                    label = { Text("HTTPS URL or GitHub repository") }, singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = !isImporting && remoteUrl.isNotBlank(), onClick = {
                    isImporting = true
                    vm.importRemoteSource(remoteUrl) { result ->
                        isImporting = false
                        if (result.isSuccess) { showRemoteImport = false; remoteUrl = "" }
                        coroutineScope.launch { snackbarHostState.showSnackbar(result.exceptionOrNull()?.message ?: "Remote source indexed") }
                    }
                }) { Text(if (isImporting) "Importing…" else "Import") }
            },
            dismissButton = { TextButton(enabled = !isImporting, onClick = { showRemoteImport = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (showManualImport) {
        AlertDialog(
            onDismissRequest = { if (!isImporting) showManualImport = false },
            title = { Text("Add Knowledge manually") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = manualTitle, onValueChange = { manualTitle = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = manualContent, onValueChange = { manualContent = it }, label = { Text("Text") }, minLines = 5, maxLines = 10)
                }
            },
            confirmButton = {
                TextButton(enabled = !isImporting && manualContent.isNotBlank(), onClick = {
                    isImporting = true
                    vm.importManualText(manualTitle, manualContent) { result ->
                        isImporting = false
                        if (result.isSuccess) {
                            showManualImport = false
                            manualTitle = ""
                            manualContent = ""
                        }
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(result.exceptionOrNull()?.message ?: "Knowledge indexed")
                        }
                    }
                }) { Text(if (isImporting) "Indexing…" else "Import") }
            },
            dismissButton = { TextButton(enabled = !isImporting, onClick = { showManualImport = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    deleteTarget?.let { source ->
        AlertDialog(
            onDismissRequest = { if (!isDeleting) deleteTarget = null },
            title = { Text(stringResource(R.string.knowledge_page_delete_title)) },
            text = { Text(stringResource(R.string.knowledge_page_delete_message, source.displayName)) },
            confirmButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = {
                        isDeleting = true
                        vm.deleteSource(source.id) { deleted ->
                            isDeleting = false
                            if (deleted) {
                                deleteTarget = null
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(deleteSuccessMessage)
                                }
                            } else {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(deleteFailureMessage)
                                }
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = { deleteTarget = null },
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun KnowledgeSourceItem(
    source: KnowledgeSourceEntity,
    isReindexing: Boolean,
    onReindex: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val statusText = when (source.status) {
        KnowledgeRepositoryStatus.INDEXED -> stringResource(R.string.knowledge_page_status_indexed)
        KnowledgeRepositoryStatus.PENDING -> stringResource(R.string.knowledge_page_status_pending)
        KnowledgeRepositoryStatus.FAILED -> stringResource(R.string.knowledge_page_status_failed)
        KnowledgeRepositoryStatus.UNSUPPORTED -> stringResource(R.string.knowledge_page_status_unsupported)
        else -> source.status
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CustomColors.listItemColors.containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = source.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = when (source.status) {
                        KnowledgeRepositoryStatus.INDEXED -> MaterialTheme.colorScheme.primary
                        KnowledgeRepositoryStatus.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = stringResource(
                        when {
                            source.workspaceId != null -> R.string.knowledge_page_workspace_source
                            source.scopeKey.startsWith("conversation:") -> R.string.knowledge_page_chat_source
                            else -> R.string.knowledge_page_global_source
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = Formatter.formatShortFileSize(context, source.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                source.errorMessage?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (
                (source.workspaceId != null || source.scopeKey.startsWith("conversation:") || source.sourceUri.startsWith("manual://") || source.sourceUri.startsWith("content://") || source.sourceUri.startsWith("https://") || source.sourceUri.startsWith("github://")) &&
                source.status != KnowledgeRepositoryStatus.UNSUPPORTED
            ) {
                TextButton(
                    onClick = onReindex,
                    enabled = !isReindexing,
                ) {
                    Text(
                        if (isReindexing) stringResource(R.string.knowledge_page_reindexing)
                        else if (source.status == KnowledgeRepositoryStatus.FAILED) "Retry"
                        else stringResource(R.string.knowledge_page_reindex_action)
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = HugeIcons.Delete01,
                    contentDescription = stringResource(R.string.knowledge_page_delete_action),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private object KnowledgeRepositoryStatus {
    const val INDEXED = "INDEXED"
    const val PENDING = "PENDING"
    const val FAILED = "FAILED"
    const val UNSUPPORTED = "UNSUPPORTED"
}
