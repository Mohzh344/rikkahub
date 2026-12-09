package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.subagent.SubAgentApprovalRegistry
import me.rerere.rikkahub.data.ai.subagent.SubAgentRunner
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.ApprovalMode
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentApprovalMode
import me.rerere.rikkahub.data.model.SubAgentTaskStatus
import me.rerere.rikkahub.utils.JsonInstantPretty
import kotlin.uuid.Uuid

const val LIST_SUB_AGENTS_TOOL = "list_sub_agents"
const val DELEGATE_SUB_AGENT_TOOL = "delegate_to_sub_agent"

/**
 * 子代理失败时工具输出的固定前缀。
 *
 * 工具只能返回文本，没有别的渠道告诉界面这次调用失败了；聊天里的卡片靠这个前缀把状态显示成「失败」。
 */
const val SUB_AGENT_FAILURE_PREFIX = "[sub-agent failed] "

/** 回到主助手的回复最多这么长，剩下的留在任务页里 */
const val SUB_AGENT_REPLY_MAX_CHARS = 4_000

/**
 * 委派工具：一个用来查有哪些子代理，一个用来把任务交给其中某个。
 *
 * 只有打开「子代理」开关的助手才会拿到这两个工具；子代理自己拿不到，所以不会互相调用。
 */
fun createSubAgentTools(
    settings: Settings,
    conversationId: Uuid,
    runner: SubAgentRunner,
    approvalRegistry: SubAgentApprovalRegistry,
    mainApprovalMode: ApprovalMode,
): List<Tool> {
    val listTool = Tool(
        name = LIST_SUB_AGENTS_TOOL,
        description = """
            List the sub-agents you can hand work to. Each one has its own model, prompt and tools,
            so it may be better than you at a narrow job. Returns id, name and description of every enabled sub-agent.
        """.trimIndent(),
        execute = {
            val enabled = settings.subAgents.filter { it.enabled }
            val text = if (enabled.isEmpty()) {
                "No sub-agents are enabled."
            } else {
                val payload = buildJsonArray {
                    enabled.forEach { agent ->
                        add(
                            buildJsonObject {
                                put("id", agent.id.toString())
                                put("name", agent.name)
                                put("description", agent.description)
                            }
                        )
                    }
                }
                JsonInstantPretty.encodeToString(payload)
            }
            listOf(UIMessagePart.Text(text))
        },
    )

    val delegateTool = Tool(
        name = DELEGATE_SUB_AGENT_TOOL,
        description = """
            Hand one task to a sub-agent and get its reply back.
            Call `$LIST_SUB_AGENTS_TOOL` first to get the id. Put everything the sub-agent needs in `task`:
            it cannot see this conversation. Several sub-agents can be called in the same turn; calls to the
            same sub-agent in one conversation run one after another, not in parallel.
        """.trimIndent(),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("agent_id", buildJsonObject {
                        put("type", "string")
                        put("description", "Id of the sub-agent, from $LIST_SUB_AGENTS_TOOL")
                    })
                    put("task", buildJsonObject {
                        put("type", "string")
                        put("description", "The task for the sub-agent, including any context it needs")
                    })
                },
                required = listOf("agent_id", "task"),
            )
        },
        needsApproval = { input ->
            val agentId = input.jsonObject["agent_id"]
                ?.jsonPrimitive?.contentOrNull
                ?.let { runCatching { Uuid.parse(it) }.getOrNull() }
            val agent = agentId?.let { id -> settings.subAgents.find { it.id == id } }
            needsDelegationApproval(agent, conversationId, approvalRegistry)
        },
        execute = { input ->
            listOf(UIMessagePart.Text(delegateToSubAgent(runner, conversationId, mainApprovalMode, input.jsonObject)))
        },
    )

    return listOf(listTool, delegateTool)
}

/** 执行一次委派，失败也返回文本：工具调用出错不能把整轮生成打断 */
private suspend fun delegateToSubAgent(
    runner: SubAgentRunner,
    conversationId: Uuid,
    mainApprovalMode: ApprovalMode,
    input: JsonObject,
): String {
    val agentIdText = input["agent_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val parsedId = runCatching { Uuid.parse(agentIdText) }.getOrNull()
    if (parsedId == null) {
        return "${SUB_AGENT_FAILURE_PREFIX}\"$agentIdText\" is not a valid sub-agent id."
    }
    val task = input["task"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val result = runner.delegate(parsedId, conversationId, task, mainApprovalMode)
    if (!result.isSuccess && result.status != SubAgentTaskStatus.TOKEN_LIMIT) {
        return SUB_AGENT_FAILURE_PREFIX + (result.error ?: "The sub-agent did not return a result.")
    }
    val body = if (result.reply.length <= SUB_AGENT_REPLY_MAX_CHARS) {
        result.reply
    } else {
        result.reply.take(SUB_AGENT_REPLY_MAX_CHARS) +
            "\n\n[truncated: the full reply is in the sub-agent tasks screen]"
    }
    // 到了 token 上限：把做出来的部分交给主助手，再说明为什么停在这里
    return if (result.status == SubAgentTaskStatus.TOKEN_LIMIT) {
        (body.ifBlank { "[the sub-agent stopped before writing a reply]" }) +
            "\n\n[" + (result.error ?: "The sub-agent reached its token budget.") + "]"
    } else {
        body
    }
}

/**
 * 委派这一次要不要先问用户。
 *
 * 只有「一次任务一次批准」的子代理才问，而且只在用户还没在这个对话里放过它的时候问；
 * 「跟随主助手」和「不打扰」都不在这里问 —— 主助手的模式已经在工具列表上生效了。
 * 认不出是哪个子代理时不问：那种调用本来就会失败，没必要先打扰用户。
 */
fun needsDelegationApproval(
    agent: SubAgent?,
    conversationId: Uuid,
    approvalRegistry: SubAgentApprovalRegistry,
): Boolean {
    if (agent == null) return false
    return when (agent.approvalMode) {
        SubAgentApprovalMode.ONCE -> !approvalRegistry.isApprovedForConversation(conversationId, agent.id)
        SubAgentApprovalMode.FOLLOW, SubAgentApprovalMode.NEVER -> false
    }
}
