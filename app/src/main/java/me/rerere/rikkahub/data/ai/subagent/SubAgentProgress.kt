package me.rerere.rikkahub.data.ai.subagent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.uuid.Uuid

/** 正在跑的一次子代理任务：卡片靠它显示已经过去的时间和走到第几步 */
data class SubAgentRunProgress(
    val agentId: Uuid,
    val startedAt: Long,
    val steps: Int,
)

/**
 * 子代理任务的实时进度。
 *
 * 工具结果只在任务结束时才回到主对话，所以进度单独放在这里：卡片订阅它，
 * 任务跑着的时候就能显示时间和步数，任务结束（成功、失败或取消）时清掉。
 */
class SubAgentProgress {
    private val _runs = MutableStateFlow<Map<Uuid, SubAgentRunProgress>>(emptyMap())
    val runs: StateFlow<Map<Uuid, SubAgentRunProgress>> = _runs.asStateFlow()

    fun start(agentId: Uuid) {
        _runs.update { current ->
            current + (agentId to SubAgentRunProgress(
                agentId = agentId,
                startedAt = Clock.System.now().toEpochMilliseconds(),
                steps = 0,
            ))
        }
    }

    fun step(agentId: Uuid, steps: Int) {
        _runs.update { current ->
            val run = current[agentId] ?: return@update current
            current + (agentId to run.copy(steps = maxOf(run.steps, steps)))
        }
    }

    fun finish(agentId: Uuid) {
        _runs.update { it - agentId }
    }
}
