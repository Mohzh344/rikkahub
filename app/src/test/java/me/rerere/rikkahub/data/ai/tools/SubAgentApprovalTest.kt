package me.rerere.rikkahub.data.ai.tools

import me.rerere.rikkahub.data.ai.subagent.SubAgentApprovalRegistry
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentApprovalMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class SubAgentApprovalTest {
    private val conversation = Uuid.random()

    @Test
    fun `one approval per task asks until the conversation is approved`() {
        val registry = SubAgentApprovalRegistry()
        val agent = SubAgent(name = "Researcher", approvalMode = SubAgentApprovalMode.ONCE)

        assertTrue(needsDelegationApproval(agent, conversation, registry))

        registry.approveForConversation(conversation, agent.id)

        assertFalse(needsDelegationApproval(agent, conversation, registry))
    }

    @Test
    fun `approval in one conversation does not leak into another`() {
        val registry = SubAgentApprovalRegistry()
        val agent = SubAgent(name = "Researcher", approvalMode = SubAgentApprovalMode.ONCE)
        registry.approveForConversation(conversation, agent.id)

        assertTrue(needsDelegationApproval(agent, Uuid.random(), registry))
    }

    @Test
    fun `follow and never never ask at the delegation`() {
        val registry = SubAgentApprovalRegistry()

        assertFalse(
            needsDelegationApproval(
                SubAgent(name = "a", approvalMode = SubAgentApprovalMode.FOLLOW),
                conversation,
                registry,
            )
        )
        assertFalse(
            needsDelegationApproval(
                SubAgent(name = "b", approvalMode = SubAgentApprovalMode.NEVER),
                conversation,
                registry,
            )
        )
    }

    @Test
    fun `an unknown sub agent does not ask`() {
        assertFalse(needsDelegationApproval(null, conversation, SubAgentApprovalRegistry()))
    }

    @Test
    fun `clearing a conversation forgets its approvals`() {
        val registry = SubAgentApprovalRegistry()
        val agent = SubAgent(name = "Researcher", approvalMode = SubAgentApprovalMode.ONCE)
        registry.approveForConversation(conversation, agent.id)

        registry.clearConversation(conversation)

        assertTrue(needsDelegationApproval(agent, conversation, registry))
    }
}
