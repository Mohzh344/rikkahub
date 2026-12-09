package me.rerere.rikkahub.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 助手的工具审批方式。
 *
 * 默认 [ALWAYS]：老数据里没有这个字段时保持原来的行为（每个工具调用都要批准），
 * 新建的助手用 [SMART]，需要用户点头的时候模型自己调 `request_approval`。
 */
@Serializable
enum class ApprovalMode {
    /** 全部直接执行，不打扰用户 */
    @SerialName("never")
    NEVER,

    /** 默认直接执行；删除、覆盖、发送、花钱、改敏感设置这类动作由模型先调 request_approval */
    @SerialName("smart")
    SMART,

    /** 每个工具调用都要用户批准（原有行为） */
    @SerialName("always")
    ALWAYS,
}
