package me.rerere.rikkahub.ui.pages.setting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentTask
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.SubAgentRepository
import kotlin.uuid.Uuid

/** 一个对话里这个子代理的任务，标题取自对话本身 */
data class SubAgentTaskGroup(
    val conversationId: Uuid,
    val conversationTitle: String,
    val tasks: List<SubAgentTask>,
)

/** 子代理的任务列表，按对话分组 */
class SettingSubAgentTasksVM(
    agentId: String,
    private val subAgentRepository: SubAgentRepository,
    private val conversationRepository: ConversationRepository,
    settingsStore: SettingsStore,
) : ViewModel() {
    private val id: Uuid? = runCatching { Uuid.parse(agentId) }.getOrNull()

    val agent: StateFlow<SubAgent?> = settingsStore.settingsFlow
        .map { settings -> settings.subAgents.find { it.id == id } }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val groups: StateFlow<List<SubAgentTaskGroup>> = if (id == null) {
        MutableStateFlow(emptyList())
    } else {
        subAgentRepository.tasksFlow(id)
            .map { tasks -> groupTasks(tasks) }
            .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    }

    private suspend fun groupTasks(tasks: List<SubAgentTask>): List<SubAgentTaskGroup> =
        tasks.groupBy { it.conversationId }
            .map { (conversationId, conversationTasks) ->
                SubAgentTaskGroup(
                    conversationId = conversationId,
                    conversationTitle = runCatching {
                        conversationRepository.getConversationById(conversationId)?.title.orEmpty()
                    }.getOrDefault(""),
                    tasks = conversationTasks.sortedByDescending { it.startedAt },
                )
            }
            .sortedByDescending { group -> group.tasks.firstOrNull()?.startedAt ?: 0L }

    /** 任务详情里只读展示的完整上下文 */
    suspend fun loadContext(conversationId: Uuid): List<UIMessage> {
        val agentId = id ?: return emptyList()
        return subAgentRepository.getContext(agentId, conversationId)
    }

    fun deleteConversation(conversationId: Uuid) {
        val agentId = id ?: return
        viewModelScope.launch {
            subAgentRepository.deleteConversation(agentId, conversationId)
        }
    }

    fun deleteAll() {
        val agentId = id ?: return
        viewModelScope.launch {
            subAgentRepository.deleteAll(agentId)
        }
    }
}
