package me.rerere.rikkahub.data.ai.subagent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.uuid.Uuid

/** 正在跑的一次子代理任务：卡片靠它显示已经过去的时间、走到第几步、用掉多少 token */
data class SubAgentRunProgress(
    val agentId: Uuid,
    val startedAt: Long,
    val steps: Int,
    /** 到目前为止累计的 token；提供方没返回用量时一直是 0 */
    val tokens: Int = 0,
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

    fun usage(agentId: Uuid, tokens: Int) {
        _runs.update { current ->
            val run = current[agentId] ?: return@update current
            current + (agentId to run.copy(tokens = tokens))
        }
    }

    fun finish(agentId: Uuid) {
        _runs.update { it - agentId }
    }
}
