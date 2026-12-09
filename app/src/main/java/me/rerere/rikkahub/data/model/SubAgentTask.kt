package me.rerere.rikkahub.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

/** 子代理任务的运行状态，落库时存枚举名 */
@Serializable
enum class SubAgentTaskStatus {
    @SerialName("running")
    RUNNING,

    @SerialName("completed")
    COMPLETED,

    @SerialName("failed")
    FAILED,

    /** 主对话被取消或任务被中断 */
    @SerialName("cancelled")
    CANCELLED,

    /** 用完了这次任务的 token 上限，带着已经做完的部分停下 */
    @SerialName("token_limit")
    TOKEN_LIMIT;

    companion object {
        fun fromName(name: String): SubAgentTaskStatus =
            entries.find { it.name == name } ?: FAILED
    }
}

/** 一次子代理任务，界面上按对话分组展示 */
data class SubAgentTask(
    val id: Uuid,
    val subAgentId: Uuid,
    val conversationId: Uuid,
    val task: String,
    val status: SubAgentTaskStatus,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val stepCount: Int = 0,
    /** 输入 token，提供方没返回用量时是 0，看 [usageReported] 分辨 */
    val promptTokens: Int = 0,
    /** 输出 token */
    val completionTokens: Int = 0,
    /** 命中缓存的输入 token */
    val cachedTokens: Int = 0,
    /** 提供方有没有返回 token 用量；false 时界面显示「不可用」而不是 0 */
    val usageReported: Boolean = false,
    val reply: String = "",
    val error: String? = null,
) {
    /** 这次任务一共用掉的 token；没拿到用量时是 0 */
    val totalTokens: Int get() = promptTokens + completionTokens
}
