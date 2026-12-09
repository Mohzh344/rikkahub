package me.rerere.rikkahub.data.ai.subagent

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.model.SubAgent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubAgentPromptingTest {
    @Test
    fun `trim keeps every message when it fits the budget`() {
        val messages = listOf(
            UIMessage.user("first task"),
            UIMessage.assistant("first answer"),
        )

        val trimmed = trimSubAgentContext(messages, maxChars = 1000)

        assertEquals(messages, trimmed)
    }

    @Test
    fun `trim drops the oldest messages first`() {
        val messages = listOf(
            UIMessage.user("a".repeat(40)),
            UIMessage.assistant("b".repeat(40)),
            UIMessage.user("c".repeat(40)),
            UIMessage.assistant("d".repeat(40)),
        )

        val trimmed = trimSubAgentContext(messages, maxChars = 90)

        assertEquals(listOf(messages[2], messages[3]), trimmed)
    }

    @Test
    fun `trim always starts with a user message`() {
        val messages = listOf(
            UIMessage.assistant("orphan answer"),
            UIMessage.user("a task"),
            UIMessage.assistant("an answer"),
        )

        val trimmed = trimSubAgentContext(messages, maxChars = 30)

        assertEquals(MessageRole.USER, trimmed.first().role)
        assertEquals(2, trimmed.size)
    }

    @Test
    fun `trim of an empty context stays empty`() {
        assertTrue(trimSubAgentContext(emptyList()).isEmpty())
    }

    @Test
    fun `system prompt carries the agent prompt and the delegation note`() {
        val agent = SubAgent(
            name = "Researcher",
            description = "finds papers",
            prompt = "Be precise.",
        )

        val prompt = buildSubAgentSystemPrompt(agent)

        assertTrue(prompt.contains("Be precise."))
        assertTrue(prompt.contains("Researcher"))
        assertTrue(prompt.contains("finds papers"))
        assertTrue(prompt.contains("sub-agent"))
    }

    @Test
    fun `system prompt works without a user prompt`() {
        val prompt = buildSubAgentSystemPrompt(SubAgent(name = "Writer"))

        assertTrue(prompt.contains("Writer"))
        assertTrue(prompt.contains("sub-agent"))
    }
}
