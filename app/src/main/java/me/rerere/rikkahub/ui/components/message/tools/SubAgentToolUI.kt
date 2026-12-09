package me.rerere.rikkahub.ui.components.message.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiMagic
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.subagent.SubAgentProgress
import me.rerere.rikkahub.data.ai.tools.DELEGATE_SUB_AGENT_TOOL
import me.rerere.rikkahub.data.ai.subagent.parseSubAgentReport
import me.rerere.rikkahub.data.ai.tools.SUB_AGENT_FAILURE_PREFIX
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentTask
import me.rerere.rikkahub.data.repository.SubAgentRepository
import me.rerere.rikkahub.ui.pages.setting.titleRes
import me.rerere.rikkahub.ui.modifier.shimmer
import me.rerere.ui.components.FormItem
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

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

    /**
     * 卡片先显示摘要，剩下的（结果和备注）默认折起来，点一下展开。
     * 模型没按三段式写的时候整段回复当结果，摘要退回显示任务文本，不报错。
     */
    @Composable
    override fun Summary(context: ToolUIContext) {
        val report = parseSubAgentReport(replyText(context))
        val headline = report?.summary?.takeIf { it.isNotBlank() } ?: taskText(context)
        if (headline.isBlank() && report == null) return
        var expanded by remember(report) { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (context.loading) {
                RunningLine(context)
            }
            if (headline.isNotBlank()) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.shimmer(isLoading = context.loading),
                    maxLines = if (expanded) 12 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (report != null && (report.result.isNotBlank() || report.notes.isNotBlank())) {
                Row(
                    modifier = Modifier.clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(
                            if (expanded) R.string.sub_agent_report_show_less else R.string.sub_agent_report_show_more
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (expanded) {
                    if (report.result.isNotBlank()) {
                        ReportSection(
                            title = stringResource(R.string.sub_agent_report_result),
                            body = report.result,
                        )
                    }
                    if (report.notes.isNotBlank()) {
                        ReportSection(
                            title = stringResource(R.string.sub_agent_report_notes),
                            body = report.notes,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ReportSection(title: String, body: String) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }

    /** 跑着的时候显示已经过去的时间和当前步数；结束、失败或取消后这一行就消失 */
    @Composable
    private fun RunningLine(context: ToolUIContext) {
        val progressRegistry: SubAgentProgress = koinInject()
        val runs by progressRegistry.runs.collectAsStateWithLifecycle()
        val agentId = context.arguments.getStringContent("agent_id")
            ?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        val run = agentId?.let { runs[it] }
        val startedAt = run?.startedAt
        val elapsed by produceState(0L, startedAt) {
            while (true) {
                value = startedAt?.let { (System.currentTimeMillis() - it) / 1000 } ?: 0L
                delay(1000)
            }
        }
        Text(
            text = stringResource(
                R.string.sub_agent_tool_progress,
                formatElapsed(elapsed),
                run?.steps ?: 0,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        val tokens = run?.tokens ?: 0
        if (tokens > 0) {
            Text(
                text = stringResource(R.string.sub_agent_tool_progress_tokens, tokens),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    private fun formatElapsed(seconds: Long): String {
        val minutes = seconds / 60
        val rest = seconds % 60
        return "%d:%02d".format(minutes, rest)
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
            val agent = subAgentOf(context, settings)
            if (agent != null) {
                // 工具名要在这里先取好：joinToString 的 lambda 不是 @Composable，里面不能读字符串资源
                val toolsText = if (agent.localTools.isEmpty()) {
                    stringResource(R.string.sub_agent_detail_no_tools)
                } else {
                    agent.localTools.map { stringResource(it.titleRes()) }.joinToString(", ")
                }
                FormItem(label = { Text(stringResource(R.string.sub_agent_tool_allowed_tools)) }) {
                    Text(
                        text = toolsText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                FormItem(label = { Text(stringResource(R.string.sub_agent_tool_allowed_mcp)) }) {
                    Text(
                        text = agent.mcpServers.size.toString(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            FormItem(label = { Text(stringResource(R.string.sub_agent_tool_task)) }) {
                Text(text = taskText(context), style = MaterialTheme.typography.bodySmall)
            }
            val report = parseSubAgentReport(replyText(context))
            FormItem(label = { Text(stringResource(R.string.sub_agent_report_summary)) }) {
                Text(
                    text = report?.summary?.takeIf { it.isNotBlank() } ?: "—",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            FormItem(label = { Text(stringResource(R.string.sub_agent_report_result)) }) {
                Text(
                    text = (report?.result?.takeIf { it.isNotBlank() } ?: replyText(context)).ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (report?.notes?.isNotBlank() == true) {
                FormItem(label = { Text(stringResource(R.string.sub_agent_report_notes)) }) {
                    Text(
                        text = report?.notes.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val repository: SubAgentRepository = koinInject()
            val conversationId = context.conversationId
            val agentId = context.arguments.getStringContent("agent_id")
                ?.let { runCatching { Uuid.parse(it) }.getOrNull() }
            val task by produceState<SubAgentTask?>(null, agentId, conversationId) {
                value = if (agentId != null && conversationId != null) {
                    runCatching {
                        repository.tasksOfConversation(agentId, conversationId).lastOrNull()
                    }.getOrNull()
                } else {
                    null
                }
            }
            val currentTask = task
            FormItem(label = { Text(stringResource(R.string.sub_agent_tool_tokens)) }) {
                Text(
                    text = when {
                        currentTask == null -> "—"
                        currentTask.usageReported -> stringResource(
                            R.string.sub_agent_task_tokens,
                            currentTask.totalTokens,
                            currentTask.promptTokens,
                            currentTask.completionTokens,
                        )

                        else -> stringResource(R.string.sub_agent_task_tokens_unavailable)
                    },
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
