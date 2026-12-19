package me.rerere.rikkahub.ui.pages.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.DEFAULT_ASSISTANTS
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.memoryId

class AssistantVM(
    private val settingsStore: SettingsStore,
    private val memoryRepository: MemoryRepository,
) : ViewModel() {
    val settings: StateFlow<Settings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings.dummy())

    fun updateSettings(fn: (Settings) -> Settings) {
        viewModelScope.launch {
            settingsStore.update(fn)
        }
    }

    fun addAssistant(assistant: Assistant) {
        viewModelScope.launch {
            settingsStore.update { it.copy(assistants = it.assistants.plus(assistant)) }
        }
    }

    fun restoreMissingDefaultAssistants() {
        viewModelScope.launch {
            settingsStore.update { settings ->
                val missing = DEFAULT_ASSISTANTS.filterNot { default -> settings.assistants.any { it.id == default.id } }
                if (missing.isEmpty()) settings else settings.copy(assistants = missing + settings.assistants)
            }
        }
    }

    fun resetDefaultAssistant(assistant: Assistant) {
        val defaultAssistant = DEFAULT_ASSISTANTS.firstOrNull { it.id == assistant.id } ?: return
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(
                    assistants = if (settings.assistants.any { it.id == defaultAssistant.id }) {
                        settings.assistants.map { if (it.id == defaultAssistant.id) defaultAssistant else it }
                    } else {
                        settings.assistants + defaultAssistant
                    }
                )
            }
        }
    }

    fun removeAssistant(assistant: Assistant) {
        viewModelScope.launch {
            settingsStore.update { settings ->
                if (settings.assistants.size <= 1) {
                    settings
                } else {
                    val remaining = settings.assistants.filterNot { it.id == assistant.id }
                    settings.copy(
                        assistants = remaining,
                        assistantId = if (settings.assistantId == assistant.id) remaining.first().id else settings.assistantId,
                    )
                }
            }
        }
    }

    fun copyAssistant(assistant: Assistant, copyMemories: Boolean = false) {
        viewModelScope.launch {
            val copiedAssistant = assistant.copy(
                id = kotlin.uuid.Uuid.random(),
                name = "${assistant.name} (Clone)",
                avatar = if(assistant.avatar is Avatar.Image) Avatar.Dummy else assistant.avatar,
            )
            settingsStore.update { it.copy(assistants = it.assistants.plus(copiedAssistant)) }
            if (copyMemories) {
                memoryRepository.copyFiles(
                    fromAssistantId = assistant.id.toString(),
                    toAssistantId = copiedAssistant.id.toString(),
                )
            }
        }
    }

    fun getMemories(assistant: Assistant) = memoryRepository.getFilesFlow(assistant.memoryId)
}
