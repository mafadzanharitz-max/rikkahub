package me.rerere.rikkahub.ui.pages.extensions.knowledge

import kotlinx.coroutines.CancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.repository.KnowledgeRepository

class KnowledgeVM(
    private val repository: KnowledgeRepository,
) : ViewModel() {
    val sources = repository.observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteSource(sourceId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val deleted = try {
                repository.deleteSource(sourceId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            onResult(deleted)
        }
    }
}
