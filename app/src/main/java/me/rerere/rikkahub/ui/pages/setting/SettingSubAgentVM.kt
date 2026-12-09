package me.rerere.rikkahub.ui.pages.setting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.repository.SubAgentRepository
import kotlin.uuid.Uuid

/** 子代理列表页：新增和删除 */
class SettingSubAgentVM(
    private val settingsStore: SettingsStore,
    private val subAgentRepository: SubAgentRepository,
) : ViewModel() {
    // 和 SettingVM 一样，初始值直接取内存里的那份，避免第一帧闪一下默认设置
    val settings: StateFlow<Settings> = settingsStore.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = settingsStore.settingsFlow.value.takeUnless { it.init }
                ?: Settings(init = true, providers = emptyList()),
        )

    /** 新建一个空子代理并返回，页面拿到后直接跳到详情页填内容 */
    fun createSubAgent(): SubAgent = createSubAgent(SubAgent())

    /** 用传进来的配置（模板或者空白）新建一个子代理并返回 */
    fun createSubAgent(agent: SubAgent): SubAgent {
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(subAgents = settings.subAgents + agent)
            }
        }
        return agent
    }

    fun deleteSubAgent(id: Uuid) {
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(subAgents = settings.subAgents.filter { it.id != id })
            }
            // 定义删掉后，它的任务和上下文也一起删
            subAgentRepository.deleteAll(id)
        }
    }
}
