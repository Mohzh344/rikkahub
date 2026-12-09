package me.rerere.rikkahub.data.ai.subagent

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.model.SUB_AGENT_CONTEXT_MAX_CHARS
import me.rerere.rikkahub.data.model.SubAgent

/**
 * 子代理的系统提示词：用户写的 prompt 在前，后面固定补上「你是被委派的」这段说明。
 *
 * 说明是必须的：子代理看不到主对话，也不知道自己是在替另一个助手干活，写清楚它才知道
 * 拿不到的东西要写在回复里，而不是编一个答案。
 */
internal fun buildSubAgentSystemPrompt(agent: SubAgent): String = buildString {
    if (agent.prompt.isNotBlank()) {
        appendLine(agent.prompt.trim())
        appendLine()
    }
    append("You are a sub-agent named \"")
    append(agent.name.ifBlank { "sub-agent" })
    append('"')
    if (agent.description.isNotBlank()) {
        append(" (")
        append(agent.description.trim())
        append(')')
    }
    appendLine(".")
    appendLine(
        "The main assistant hands you one task at a time and reads your reply; you cannot talk to the user directly " +
            "and you cannot see the main conversation."
    )
    appendLine("Do the task with the tools you have and reply with the result.")
    appendLine(
        "If you need something you cannot get (missing information, a decision, or a tool you do not have), " +
            "say exactly what you need in your reply so the main assistant can follow up with a new task."
    )
    appendLine()
    append(SUB_AGENT_REPORT_INSTRUCTIONS)
}

/** 固定的三段式报告格式，主对话的卡片先显示摘要，其余折叠 */
const val SUB_AGENT_REPORT_INSTRUCTIONS = """
    ## Report format
    Reply with exactly these three sections, in this order and with these headings:
    ## Summary
    One or two sentences saying what you did and how it ended.
    ## Result
    The actual answer or the work you produced.
    ## Notes
    Problems, open questions or anything that needs follow-up. Write "None" when there is nothing.
""".trimIndent()

/** 一次子代理任务拆开后的三段 */
data class SubAgentReport(
    val summary: String,
    val result: String,
    val notes: String,
)

private val SUMMARY_HEADING = Regex("(?m)^#{1,6}\\s*Summary\\s*$", RegexOption.IGNORE_CASE)
private val RESULT_HEADING = Regex("(?m)^#{1,6}\\s*Result\\s*$", RegexOption.IGNORE_CASE)
private val NOTES_HEADING = Regex("(?m)^#{1,6}\\s*Notes\\s*$", RegexOption.IGNORE_CASE)

/**
 * 把回复按三段式拆开；模型没按格式写（缺标题或顺序不对）时返回 null，调用方就当整段是结果，不报错。
 */
internal fun parseSubAgentReport(reply: String): SubAgentReport? {
    val text = reply.trim()
    if (text.isEmpty()) return null
    val summaryMatch = SUMMARY_HEADING.find(text) ?: return null
    val resultMatch = RESULT_HEADING.find(text, summaryMatch.range.last + 1) ?: return null
    val notesMatch = NOTES_HEADING.find(text, resultMatch.range.last + 1)
    val summary = text.substring(summaryMatch.range.last + 1, resultMatch.range.first).trim()
    val result = if (notesMatch == null) {
        text.substring(resultMatch.range.last + 1).trim()
    } else {
        text.substring(resultMatch.range.last + 1, notesMatch.range.first).trim()
    }
    val notes = notesMatch?.let { text.substring(it.range.last + 1).trim() }.orEmpty()
    if (summary.isEmpty() && result.isEmpty()) return null
    return SubAgentReport(summary = summary, result = result, notes = notes)
}

/**
 * 把保存的上下文裁到 [maxChars] 以内：从最新的消息往前保留，丢掉更早的。
 *
 * 裁剪后必须以用户消息开头，否则模型会把一段孤立的助手回复当成对话开头。
 */
internal fun trimSubAgentContext(
    messages: List<UIMessage>,
    maxChars: Int = SUB_AGENT_CONTEXT_MAX_CHARS,
): List<UIMessage> {
    if (messages.isEmpty()) return messages
    val kept = ArrayDeque<UIMessage>()
    var total = 0
    for (message in messages.asReversed()) {
        val chars = message.toText().length
        // 最新的一条无论如何都留下，哪怕它自己就超过了预算
        if (kept.isNotEmpty() && total + chars > maxChars) break
        total += chars
        kept.addFirst(message)
    }
    while (kept.isNotEmpty() && kept.first().role != MessageRole.USER) {
        kept.removeFirst()
    }
    return kept.toList()
}
