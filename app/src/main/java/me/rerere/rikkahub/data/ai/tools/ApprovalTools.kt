package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.ApprovalMode

const val REQUEST_APPROVAL_TOOL = "request_approval"

/**
 * 智能审批模式下的「先问再做」工具。
 *
 * 它自己永远需要批准：模型调用它，生成就停下来，用户在卡片上点「同意」或「拒绝」并可以写一句备注。
 * 同意后这个工具执行、把结果交回模型；拒绝时框架直接给模型一条「用户拒绝了」的结果，模型继续往下走。
 */
fun createRequestApprovalTool(): Tool = Tool(
    name = REQUEST_APPROVAL_TOOL,
    description = """
        Ask the user to approve one action before you take it.
        Call it before the action, never after. Put the exact action in `action` and one short sentence
        saying why it is needed in `reason`. The user can approve, reject, or reject with a note.
    """.trimIndent(),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put("description", "The action you are about to take, in one line")
                })
                put("reason", buildJsonObject {
                    put("type", "string")
                    put("description", "Why this action needs the user's approval")
                })
            },
            required = listOf("action", "reason"),
        )
    },
    needsApproval = { true },
    execute = {
        listOf(UIMessagePart.Text("The user approved this action. Carry it out now."))
    },
)

/**
 * 按助手的审批方式处理工具列表。
 *
 * - [ApprovalMode.ALWAYS]：原样返回，每个工具自己决定要不要批准。
 * - [ApprovalMode.NEVER]：全部改成直接执行。
 * - [ApprovalMode.SMART]：全部改成直接执行，另外加上 [REQUEST_APPROVAL_TOOL]，由模型判断什么时候该问。
 */
fun applyApprovalMode(tools: List<Tool>, mode: ApprovalMode): List<Tool> = when (mode) {
    ApprovalMode.ALWAYS -> tools
    ApprovalMode.NEVER -> tools.map { it.copy(needsApproval = { false }) }
    ApprovalMode.SMART -> tools.map { it.copy(needsApproval = { false }) } + createRequestApprovalTool()
}

/** 智能审批模式下写进 system prompt 的说明：什么时候必须问，什么时候不要问 */
fun buildSmartApprovalPrompt(): String = """
    ## Approvals
    Call the `$REQUEST_APPROVAL_TOOL` tool and wait for the answer before any action the user did not
    explicitly ask for, or that cannot be undone:
    - deleting, overwriting or moving data the user did not ask you to touch, and anything irreversible;
    - sending a message, publishing content, or contacting someone on the user's behalf;
    - spending money, or using a metered or expensive resource;
    - changing sensitive settings;
    - anything that goes beyond what the user asked for in this conversation.

    Do not ask for reading, listing, searching, navigating (`cd`, `ls`) or other plain inspection, and do not
    ask again for an action the user already approved in this turn. If the user rejects a request, do not
    repeat it; report the rejection and continue with what you can do.
""".trimIndent()
