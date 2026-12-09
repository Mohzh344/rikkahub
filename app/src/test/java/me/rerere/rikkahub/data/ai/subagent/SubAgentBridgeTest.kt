package me.rerere.rikkahub.data.ai.subagent

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.ApprovalMode
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentApprovalMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class SubAgentBridgeTest {
    private val conversation = Uuid.random()

    private fun tool(name: String) = Tool(
        name = name,
        description = "",
        execute = { listOf(UIMessagePart.Text("ran $name")) },
    )

    @Test
    fun `one approval and never keep the tools as they are`() {
        val bridge = SubAgentApprovalBridge()
        listOf(SubAgentApprovalMode.ONCE, SubAgentApprovalMode.NEVER).forEach { mode ->
            val tools = applySubAgentApproval(
                tools = listOf(tool("workspace_shell")),
                agent = SubAgent(name = "a", approvalMode = mode),
                conversationId = conversation,
                mainApprovalMode = ApprovalMode.ALWAYS,
                bridge = bridge,
            )
            assertEquals(1, tools.size)
            assertFalse(tools.single().needsApproval(JsonNull))
        }
    }

    @Test
    fun `follow with a never assistant runs the tools directly`() {
        val tools = applySubAgentApproval(
            tools = listOf(tool("workspace_shell")),
            agent = SubAgent(name = "a", approvalMode = SubAgentApprovalMode.FOLLOW),
            conversationId = conversation,
            mainApprovalMode = ApprovalMode.NEVER,
            bridge = SubAgentApprovalBridge(),
        )

        assertEquals(1, tools.size)
    }

    @Test
    fun `follow with a smart assistant gets the request tool`() {
        val tools = applySubAgentApproval(
            tools = listOf(tool("workspace_shell")),
            agent = SubAgent(name = "a", approvalMode = SubAgentApprovalMode.FOLLOW),
            conversationId = conversation,
            mainApprovalMode = ApprovalMode.SMART,
            bridge = SubAgentApprovalBridge(),
        )

        assertEquals(2, tools.size)
        assertTrue(tools.any { it.name == "request_approval" })
    }

    @Test
    fun `follow with a classic assistant asks before every tool`() = runTest {
        val bridge = SubAgentApprovalBridge()
        val tools = applySubAgentApproval(
            tools = listOf(tool("workspace_shell")),
            agent = SubAgent(name = "Researcher", approvalMode = SubAgentApprovalMode.FOLLOW),
            conversationId = conversation,
            mainApprovalMode = ApprovalMode.ALWAYS,
            bridge = bridge,
        )
        val shell = tools.single()

        val job = launch {
            val output = shell.execute(JsonNull)
            assertEquals("ran workspace_shell", (output.single() as UIMessagePart.Text).text)
        }
        // 请求挂上来之后才放行，模拟用户在主对话里点了同意
        while (bridge.pendingOf(conversation).isEmpty()) {
            kotlinx.coroutines.yield()
        }
        val request = bridge.pendingOf(conversation).single()
        assertEquals("Researcher", request.agentName)
        assertEquals("workspace_shell", request.action)
        bridge.decide(request.id, approved = true)
        job.join()
    }

    @Test
    fun `a rejected request gives the model a clear denial`() = runTest {
        val bridge = SubAgentApprovalBridge()
        val tools = applySubAgentApproval(
            tools = listOf(tool("workspace_shell")),
            agent = SubAgent(name = "Researcher", approvalMode = SubAgentApprovalMode.FOLLOW),
            conversationId = conversation,
            mainApprovalMode = ApprovalMode.ALWAYS,
            bridge = bridge,
        )

        val job = launch {
            val output = tools.single().execute(JsonNull)
            assertTrue((output.single() as UIMessagePart.Text).text.startsWith("[denied by user]"))
        }
        while (bridge.pendingOf(conversation).isEmpty()) {
            kotlinx.coroutines.yield()
        }
        bridge.decide(bridge.pendingOf(conversation).single().id, approved = false, note = "not now")
        job.join()
    }
}
