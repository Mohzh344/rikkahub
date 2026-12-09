package me.rerere.rikkahub.data.datastore

import me.rerere.rikkahub.data.model.SubAgent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class SubAgentSettingsTest {
    @Test
    fun `sub agents are empty by default`() {
        assertTrue(Settings().subAgents.isEmpty())
    }

    @Test
    fun `normalization keeps one entry per id`() {
        val agent = SubAgent(name = "Researcher")
        val settings = Settings(subAgents = listOf(agent, agent))

        assertEquals(1, settings.normalized().subAgents.size)
    }

    @Test
    fun `normalization drops mcp servers that no longer exist`() {
        val agent = SubAgent(name = "Researcher", mcpServers = setOf(Uuid.random()))
        val settings = Settings(subAgents = listOf(agent))

        assertTrue(settings.normalized().subAgents.single().mcpServers.isEmpty())
    }

    @Test
    fun `normalization keeps the rest of the sub agent untouched`() {
        val agent = SubAgent(name = "Researcher", prompt = "Be precise.", keepContext = false)
        val settings = Settings(subAgents = listOf(agent))

        val normalized = settings.normalized().subAgents.single()

        assertEquals("Researcher", normalized.name)
        assertEquals("Be precise.", normalized.prompt)
        assertEquals(false, normalized.keepContext)
    }
}
