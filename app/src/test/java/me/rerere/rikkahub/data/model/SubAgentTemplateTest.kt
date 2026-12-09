package me.rerere.rikkahub.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 内置模板的结构：四个、各不相同、建议值在合理范围 */
class SubAgentTemplateTest {

    @Test
    fun `four built-in templates`() {
        assertEquals(4, SubAgentTemplate.entries.size)
    }

    @Test
    fun `templates do not share texts`() {
        val templates = SubAgentTemplate.entries
        assertEquals(templates.size, templates.map { it.nameRes }.distinct().size)
        assertEquals(templates.size, templates.map { it.descriptionRes }.distinct().size)
        assertEquals(templates.size, templates.map { it.promptRes }.distinct().size)
    }

    @Test
    fun `suggested limits are sane`() {
        SubAgentTemplate.entries.forEach { template ->
            assertTrue(template.timeoutMinutes > 0)
            assertTrue(template.timeoutMinutes <= 60)
            assertTrue(template.maxSteps > 0)
            assertTrue(template.maxSteps <= SUB_AGENT_MAX_STEPS)
        }
    }

    @Test
    fun `every template has an icon`() {
        SubAgentTemplate.entries.forEach { template ->
            val avatar = template.avatar
            assertTrue(avatar is Avatar.Emoji)
            assertTrue((avatar as Avatar.Emoji).content.isNotBlank())
        }
    }
}
