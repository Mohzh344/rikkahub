package me.rerere.rikkahub.data.ai.subagent

import me.rerere.rikkahub.data.model.SubAgent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 三段式报告的解析，以及模型不按格式写时的兜底 */
class SubAgentReportTest {

    @Test
    fun `parses the three sections`() {
        val reply = """
            ## Summary
            Read the file and found two bugs.
            ## Result
            Line 12: null check missing.
            Line 40: off by one.
            ## Notes
            Needs a decision on the retry policy.
        """.trimIndent()

        val report = parseSubAgentReport(reply)

        assertEquals("Read the file and found two bugs.", report?.summary)
        assertEquals("Line 12: null check missing.\nLine 40: off by one.", report?.result)
        assertEquals("Needs a decision on the retry policy.", report?.notes)
    }

    @Test
    fun `notes are optional`() {
        val reply = "## Summary\ndone\n## Result\nthe answer"

        val report = parseSubAgentReport(reply)

        assertEquals("done", report?.summary)
        assertEquals("the answer", report?.result)
        assertEquals("", report?.notes)
    }

    @Test
    fun `a reply without headings is not a report`() {
        assertNull(parseSubAgentReport("I looked at the file and everything is fine."))
    }

    @Test
    fun `sections in the wrong order are not a report`() {
        val reply = "## Result\nthe answer\n## Summary\ndone"
        assertNull(parseSubAgentReport(reply))
    }

    @Test
    fun `an empty reply is not a report`() {
        assertNull(parseSubAgentReport("   "))
    }

    @Test
    fun `headings may use any level and case`() {
        val reply = "# summary\nshort\n### RESULT\nbody"
        val report = parseSubAgentReport(reply)
        assertEquals("short", report?.summary)
        assertEquals("body", report?.result)
    }

    @Test
    fun `the report instructions are part of the system prompt`() {
        val agent = SubAgent(name = "Researcher", prompt = "Be precise.")
        val prompt = buildSubAgentSystemPrompt(agent)
        assertTrue(prompt.contains("## Summary"))
        assertTrue(prompt.contains("## Result"))
        assertTrue(prompt.contains("## Notes"))
    }
}
