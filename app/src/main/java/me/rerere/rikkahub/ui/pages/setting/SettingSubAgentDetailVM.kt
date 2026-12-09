package me.rerere.rikkahub.ui.pages.setting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.repository.SubAgentRepository
import kotlin.uuid.Uuid

/** 单个子代理的编辑页 */
class SettingSubAgentDetailVM(
    agentId: String,
    private val settingsStore: SettingsStore,
    private val subAgentRepository: SubAgentRepository,
) : ViewModel() {
    private val id: Uuid? = runCatching { Uuid.parse(agentId) }.getOrNull()

    val agent: StateFlow<SubAgent?> = settingsStore.settingsFlow
        .map { settings -> settings.subAgents.find { it.id == id } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = settingsStore.settingsFlow.value.subAgents.find { it.id == id },
        )

    val settings: StateFlow<Settings> = settingsStore.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = settingsStore.settingsFlow.value.takeUnless { it.init }
                ?: Settings(init = true, providers = emptyList()),
        )

    fun update(transform: (SubAgent) -> SubAgent) {
        val agentId = id ?: return
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(
                    subAgents = settings.subAgents.map { agent ->
                        if (agent.id == agentId) transform(agent) else agent
                    }
                )
            }
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val agentId = id ?: return
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(subAgents = settings.subAgents.filter { it.id != agentId })
            }
            subAgentRepository.deleteAll(agentId)
            onDeleted()
        }
    }
}
