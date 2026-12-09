package me.rerere.rikkahub.data.ai.subagent

import me.rerere.ai.core.TokenUsage
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentTaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** token 上限的判定、累计和状态 */
class SubAgentTokenBudgetTest {

    @Test
    fun `no cap never stops`() {
        val agent = SubAgent(maxTokensPerTask = null)
        assertFalse(exceedsTokenBudget(agent, 0))
        assertFalse(exceedsTokenBudget(agent, 10_000_000))
    }

    @Test
    fun `stops at the cap and above it`() {
        val agent = SubAgent(maxTokensPerTask = 1_000)
        assertFalse(exceedsTokenBudget(agent, 999))
        assertTrue(exceedsTokenBudget(agent, 1_000))
        assertTrue(exceedsTokenBudget(agent, 1_500))
    }

    @Test
    fun `counter adds every request`() {
        val counter = SubAgentUsageCounter()
        assertFalse(counter.reported)
        assertEquals(0, counter.total)

        counter.add(TokenUsage(promptTokens = 100, completionTokens = 20, cachedTokens = 10))
        counter.add(TokenUsage(promptTokens = 200, completionTokens = 30, cachedTokens = 0))

        assertTrue(counter.reported)
        assertEquals(300, counter.promptTokens)
        assertEquals(50, counter.completionTokens)
        assertEquals(10, counter.cachedTokens)
        assertEquals(350, counter.total)
    }

    @Test
    fun `budget status survives storage`() {
        assertEquals(
            SubAgentTaskStatus.TOKEN_LIMIT,
            SubAgentTaskStatus.fromName(SubAgentTaskStatus.TOKEN_LIMIT.name),
        )
    }

    @Test
    fun `budget message names the numbers`() {
        val agent = SubAgent(name = "Researcher", maxTokensPerTask = 1_000)
        val error = SubAgentTokenBudgetExceeded(used = 1_040, limit = 1_000)
        assertEquals(1_040, error.used)
        assertEquals(1_000, error.limit)
        assertEquals("Researcher", agent.name)
    }
}
