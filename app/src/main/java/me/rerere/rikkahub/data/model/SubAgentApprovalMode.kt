package me.rerere.rikkahub.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 子代理的审批方式。
 *
 * 默认 [ONCE]：主助手是「每个都问」时，一次任务只问一次，问完就让它整段跑完；
 * 主助手本身是智能或不问的模式时，[ONCE] 不生效（那种情况下不该打扰用户）。
 */
@Serializable
enum class SubAgentApprovalMode {
    /** 一次任务一次批准：卡片上写着任务和它能用的工具，批完这一段就全跑 */
    @SerialName("once")
    ONCE,

    /** 跟随主助手的审批方式 */
    @SerialName("follow")
    FOLLOW,

    /** 不打扰：直接执行，连任务卡片都不出现 */
    @SerialName("never")
    NEVER,
}
