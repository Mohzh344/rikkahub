package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import kotlin.uuid.Uuid

/**
 * 子代理配置。
 *
 * 子代理是主助手可以委派任务的「小助手」：有自己的模型、提示词和工具白名单，
 * 跑在同一套生成循环上，但看不到主对话的内容，也拿不到委派工具本身，因此不会递归调用。
 *
 * 定义存在 [me.rerere.rikkahub.data.datastore.Settings.subAgents] 里（DataStore JSON），
 * 运行产生的任务和上下文存在 Room 里，见 [me.rerere.rikkahub.data.db.entity.SubAgentTaskEntity]。
 */
@Serializable
data class SubAgent(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    /** 图标，沿用助手的头像选择器（emoji 或图片） */
    val avatar: Avatar = Avatar.Dummy,
    /** 给主助手看的简短说明，用来判断该不该把任务交给它 */
    val description: String = "",
    /** 子代理使用的模型，为 null 时用全局聊天模型 */
    val modelId: Uuid? = null,
    /** 子代理的系统提示词 */
    val prompt: String = "",
    /** 允许子代理使用的 MCP 服务器 */
    val mcpServers: Set<Uuid> = emptySet(),
    /** 允许子代理使用的内置工具 */
    val localTools: List<LocalToolOption> = emptyList(),
    /** 是否允许子代理使用内置的联网搜索 */
    val enableWebSearch: Boolean = false,
    /** 一次任务的最长运行时间（分钟），null 表示不限制 */
    val timeoutMinutes: Int? = SUB_AGENT_TIMEOUT_MINUTES,
    /** 一次任务最多请求模型的次数，null 表示不限制 */
    val maxSteps: Int? = SUB_AGENT_MAX_STEPS,
    /** 一次任务最多用多少 token（输入+输出），null 表示不限制 */
    val maxTokensPerTask: Int? = null,
    /** 是否在同一个对话里保留与这个子代理的上下文 */
    val keepContext: Boolean = true,
    /** 审批方式：一次任务一次批准（默认）、跟随主助手、或者不打扰 */
    val approvalMode: SubAgentApprovalMode = SubAgentApprovalMode.ONCE,
    /** 关掉的子代理不出现在委派工具里，也不能被调用 */
    val enabled: Boolean = true,
)

/** 子代理一次任务最多请求模型的次数，和主对话的 agent 循环共用同一个上限语义 */
const val SUB_AGENT_MAX_STEPS = 24

/** 子代理一次任务的默认时长上限（分钟），超时按失败返回给主助手 */
const val SUB_AGENT_TIMEOUT_MINUTES = 5

/** 打开「限 token」时填进输入框的默认上限，用户可改 */
const val SUB_AGENT_TOKEN_BUDGET_DEFAULT = 50_000

/** 保留上下文时最多带上的历史字符数，超出后从最早的消息开始丢 */
const val SUB_AGENT_CONTEXT_MAX_CHARS = 24_000
