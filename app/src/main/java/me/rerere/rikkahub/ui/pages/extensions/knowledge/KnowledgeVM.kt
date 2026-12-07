package me.rerere.rikkahub.ui.pages.extensions.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import me.rerere.rikkahub.data.repository.KnowledgeLifecycleCoordinator
import me.rerere.rikkahub.data.repository.KnowledgeRepository
import me.rerere.rikkahub.data.repository.KnowledgeIngestionService
import me.rerere.rikkahub.data.datastore.SettingsStore
import android.net.Uri

class KnowledgeVM(
    private val repository: KnowledgeRepository,
    private val lifecycleCoordinator: KnowledgeLifecycleCoordinator,
    private val ingestionService: KnowledgeIngestionService,
    private val settingsStore: SettingsStore,
) : ViewModel() {
    private var reembeddingJob: Job? = null
    private val _reembeddingProgress = MutableStateFlow<me.rerere.rikkahub.data.repository.KnowledgeReembeddingProgress?>(null)
    val reembeddingProgress = _reembeddingProgress.asStateFlow()
    private val _isReembedding = MutableStateFlow(false)
    val isReembedding = _isReembedding.asStateFlow()

    val settings = settingsStore.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        me.rerere.rikkahub.data.datastore.Settings.dummy(),
    )

    fun setKnowledgeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.update { it.copy(knowledgeEnabled = enabled) } }
    }

    fun setKnowledgeEmbeddingModel(modelId: kotlin.uuid.Uuid?) {
        viewModelScope.launch { settingsStore.update { it.copy(knowledgeEmbeddingModelId = modelId) } }
    }

    fun importRemoteSource(url: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = try { Result.success(ingestionService.importRemoteSource(url)).map { Unit } }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) { Result.failure(error) }
            onResult(result)
        }
    }

    fun importDocument(uri: Uri, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = try { Result.success(ingestionService.importDocument(uri)).map { Unit } } catch (error: CancellationException) { throw error } catch (error: Exception) { Result.failure(error) }
            onResult(result)
        }
    }

    fun importManualText(title: String, content: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = try { Result.success(ingestionService.importManualText(title, content)).map { Unit } }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) { Result.failure(error) }
            onResult(result)
        }
    }

    val sources = repository.observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun reindexSource(source: KnowledgeSourceEntity, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val indexed = try {
                lifecycleCoordinator.reindexSource(source)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            onResult(indexed)
        }
    }

    fun reembedStoredSources(onResult: (Result<me.rerere.rikkahub.data.repository.KnowledgeReembeddingResult>) -> Unit) {
        if (reembeddingJob?.isActive == true) return
        _isReembedding.value = true
        _reembeddingProgress.value = null
        reembeddingJob = viewModelScope.launch {
            try {
                val result = ingestionService.reembedStoredSources { progress ->
                    _reembeddingProgress.value = progress
                }
                onResult(Result.success(result))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onResult(Result.failure(error))
            } finally {
                _isReembedding.value = false
                reembeddingJob = null
            }
        }
    }

    fun cancelReembedding() {
        reembeddingJob?.cancel()
    }

    fun deleteSource(sourceId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val source = repository.getSource(sourceId)
            val deleted = try {
                repository.deleteSource(sourceId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (deleted && source != null) {
                ingestionService.deleteManualSourceFile(source)
                ingestionService.releaseImportedDocumentPermission(source)
            }
            onResult(deleted)
        }
    }

    fun reconcile(onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = try { lifecycleCoordinator.reconcile(); true } catch (error: CancellationException) { throw error } catch (_: Exception) { false }
            onResult(result)
        }
    }
}
