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
    append(
        "If you need something you cannot get (missing information, a decision, or a tool you do not have), " +
            "say exactly what you need in your reply so the main assistant can follow up with a new task."
    )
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
