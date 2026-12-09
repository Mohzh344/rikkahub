package me.rerere.rikkahub.ui.components.message.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiMagic
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.tools.DELEGATE_SUB_AGENT_TOOL
import me.rerere.rikkahub.data.ai.tools.SUB_AGENT_FAILURE_PREFIX
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.ui.modifier.shimmer
import me.rerere.ui.components.FormItem
import org.koin.compose.koinInject

/**
 * 委派给子代理的调用：标题是子代理的名字和状态，展开能看到任务，详情里是完整的任务和回复。
 */
object SubAgentToolUI : ToolUIRenderer {
    override val toolName: String = DELEGATE_SUB_AGENT_TOOL

    override fun icon(context: ToolUIContext): ImageVector = HugeIcons.AiMagic

    @Composable
    override fun title(context: ToolUIContext): String {
        val settingsStore: SettingsStore = koinInject()
        val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle()
        val name = subAgentOf(context, settings)?.name?.ifBlank { null }
            ?: context.arguments.getStringContent("agent_id").orEmpty()
        val status = when {
            context.loading -> R.string.sub_agent_tool_running
            isFailed(context) -> R.string.sub_agent_tool_failed
            else -> R.string.sub_agent_tool_completed
        }
        return stringResource(R.string.sub_agent_tool_title, name) +
            " · " + stringResource(status)
    }

    override fun hasSummary(context: ToolUIContext): Boolean = taskText(context).isNotBlank()

    @Composable
    override fun Summary(context: ToolUIContext) {
        val task = taskText(context)
        if (task.isBlank()) return
        Text(
            text = task,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.shimmer(isLoading = context.loading),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }

    @Composable
    override fun Preview(context: ToolUIContext, onDismissRequest: () -> Unit) {
        val settingsStore: SettingsStore = koinInject()
        val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle()
        val name = subAgentOf(context, settings)?.name?.ifBlank { null }
            ?: context.arguments.getStringContent("agent_id").orEmpty()
        Column(
            modifier = Modifier
                .fillMaxHeight(0.8f)
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.sub_agent_tool_title, name),
                style = MaterialTheme.typography.headlineSmall,
            )
            FormItem(label = { Text(stringResource(R.string.sub_agent_tool_task)) }) {
                Text(text = taskText(context), style = MaterialTheme.typography.bodySmall)
            }
            FormItem(label = { Text(stringResource(R.string.sub_agent_tool_reply)) }) {
                Text(
                    text = replyText(context).ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    private fun subAgentOf(context: ToolUIContext, settings: Settings): SubAgent? {
        val id = context.arguments.getStringContent("agent_id") ?: return null
        return settings.subAgents.find { it.id.toString() == id }
    }

    private fun taskText(context: ToolUIContext): String =
        context.arguments.getStringContent("task").orEmpty()

    private fun replyText(context: ToolUIContext): String =
        context.tool.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }

    private fun isFailed(context: ToolUIContext): Boolean =
        replyText(context).startsWith(SUB_AGENT_FAILURE_PREFIX)
}
