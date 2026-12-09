package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonNull
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.ApprovalMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalToolsTest {
    private fun tool(name: String, needsApproval: Boolean) = Tool(
        name = name,
        description = "",
        needsApproval = { needsApproval },
        execute = { listOf(UIMessagePart.Text("ok")) },
    )

    @Test
    fun `always keeps every tool approval as it was`() {
        val tools = listOf(tool("shell", true), tool("read_file", false))

        val result = applyApprovalMode(tools, ApprovalMode.ALWAYS)

        assertEquals(tools, result)
        assertTrue(result.first().needsApproval(JsonNull))
    }

    @Test
    fun `never clears every approval`() {
        val tools = listOf(tool("shell", true), tool("write_file", true))

        val result = applyApprovalMode(tools, ApprovalMode.NEVER)

        assertEquals(2, result.size)
        assertTrue(result.none { it.needsApproval(JsonNull) })
    }

    @Test
    fun `smart clears approvals and adds the request tool`() {
        val tools = listOf(tool("shell", true), tool("read_file", false))

        val result = applyApprovalMode(tools, ApprovalMode.SMART)

        assertEquals(3, result.size)
        assertTrue(result.last().name == REQUEST_APPROVAL_TOOL)
        assertTrue(result.dropLast(1).none { it.needsApproval(JsonNull) })
    }

    @Test
    fun `the request tool always needs approval`() {
        assertTrue(createRequestApprovalTool().needsApproval(JsonNull))
    }

    @Test
    fun `the smart prompt tells the model to ask first`() {
        val prompt = buildSmartApprovalPrompt()

        assertTrue(prompt.contains(REQUEST_APPROVAL_TOOL))
        assertFalse(prompt.isBlank())
    }
}
