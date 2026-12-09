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
    CANCELLED;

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
    val reply: String = "",
    val error: String? = null,
)
