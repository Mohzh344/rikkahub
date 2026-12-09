package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.SubAgentTask
import me.rerere.rikkahub.data.model.SubAgentTaskStatus
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.uuid.Uuid

/** 子代理的任务记录：按对话分组，点开看只读的完整上下文 */
@Composable
fun SettingSubAgentTasksPage(id: String) {
    val vm: SettingSubAgentTasksVM = koinViewModel(parameters = { parametersOf(id) })
    val groups by vm.groups.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val layoutDirection = LocalLayoutDirection.current
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var contextGroup by remember { mutableStateOf<SubAgentTaskGroup?>(null) }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.sub_agent_tasks_title)) },
                navigationIcon = { BackButton() },
                actions = {
                    if (groups.isNotEmpty()) {
                        IconButton(onClick = { showDeleteAllDialog = true }) {
                            Icon(HugeIcons.Delete01, null)
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                top = innerPadding.calculateTopPadding() + 16.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
        ) {
            if (groups.isNotEmpty()) {
                item(key = "usage-summary") {
                    UsageSummary(groups = groups)
                }
            }
            groups.forEach { group ->
                item(key = "conversation-${group.conversationId}") {
                    ConversationHeader(
                        group = group,
                        onOpen = { contextGroup = group },
                        onDelete = { vm.deleteConversation(group.conversationId) },
                    )
                }
                items(group.tasks, key = { it.id }) { task ->
                    TaskItem(task = task)
                }
            }
            if (groups.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.sub_agent_tasks_empty))
                    }
                }
            }
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text(stringResource(R.string.sub_agent_tasks_delete_all_confirm_title)) },
            text = { Text(stringResource(R.string.sub_agent_tasks_delete_all_confirm_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllDialog = false
                        vm.deleteAll()
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    contextGroup?.let { group ->
        SubAgentContextDialog(
            group = group,
            load = { conversationId -> vm.loadContext(conversationId) },
            onDismiss = { contextGroup = null },
        )
    }
}

/** 这个子代理一共用了多少 token，按天拆开；一次都没拿到用量时说清楚是「不可用」 */
@Composable
private fun UsageSummary(groups: List<SubAgentTaskGroup>) {
    val tasks = groups.flatMap { it.tasks }
    val reported = tasks.filter { it.usageReported }
    Card(
        colors = CardDefaults.cardColors(containerColor = CustomColors.listItemColors.containerColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.sub_agent_tasks_usage_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = if (reported.isEmpty()) {
                    stringResource(R.string.sub_agent_task_tokens_unavailable)
                } else {
                    stringResource(R.string.sub_agent_tasks_usage_total, reported.sumOf { it.totalTokens })
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            reported
                .groupBy { formatDay(it.startedAt) }
                .toList()
                .sortedByDescending { (_, dayTasks) -> dayTasks.maxOf { it.startedAt } }
                .take(7)
                .forEach { (day, dayTasks) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = day,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = dayTasks.sumOf { it.totalTokens }.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
        }
    }
}

@Composable
private fun ConversationHeader(
    group: SubAgentTaskGroup,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = group.conversationTitle.ifBlank { stringResource(R.string.sub_agent_tasks_untitled_conversation) },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )
        TextButton(onClick = onOpen) {
            Text(stringResource(R.string.sub_agent_task_view_context))
        }
        IconButton(onClick = onDelete) {
            Icon(HugeIcons.Delete01, null)
        }
    }
}

@Composable
private fun TaskItem(task: SubAgentTask) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CustomColors.listItemColors.containerColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatTime(task.startedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(task.status.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    color = when (task.status) {
                        SubAgentTaskStatus.FAILED -> MaterialTheme.colorScheme.error
                        SubAgentTaskStatus.RUNNING -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                text = task.task,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.reply.isNotBlank()) {
                Text(
                    text = task.reply,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            task.error?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (task.stepCount > 0) {
                Text(
                    text = stringResource(R.string.sub_agent_task_steps, task.stepCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (task.usageReported) {
                    stringResource(
                        R.string.sub_agent_task_tokens,
                        task.totalTokens,
                        task.promptTokens,
                        task.completionTokens,
                    )
                } else {
                    stringResource(R.string.sub_agent_task_tokens_unavailable)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 只读展示子代理在某个对话里的全部上下文：任务、思考、工具调用和回复 */
@Composable
private fun SubAgentContextDialog(
    group: SubAgentTaskGroup,
    load: suspend (Uuid) -> List<UIMessage>,
    onDismiss: () -> Unit,
) {
    var messages by remember { mutableStateOf<List<UIMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(group.conversationId) {
        messages = load(group.conversationId)
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = group.conversationTitle.ifBlank {
                    stringResource(R.string.sub_agent_tasks_untitled_conversation)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loading) {
                    Text(stringResource(R.string.sub_agent_tasks_loading))
                } else if (messages.isEmpty()) {
                    Text(stringResource(R.string.sub_agent_tasks_no_context))
                } else {
                    messages.forEach { message -> ContextMessage(message) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ContextMessage(message: UIMessage) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = message.role.name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        message.parts.forEach { part ->
            when (part) {
                is UIMessagePart.Text -> Text(
                    text = part.text,
                    style = MaterialTheme.typography.bodySmall,
                )

                is UIMessagePart.Reasoning -> Text(
                    text = part.reasoning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                is UIMessagePart.Tool -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = part.toolName,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (part.input.isNotBlank()) {
                        Text(
                            text = part.input.take(600),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    part.output.filterIsInstance<UIMessagePart.Text>().forEach { output ->
                        Text(
                            text = output.text.take(1500),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                else -> Unit
            }
        }
    }
}

private fun SubAgentTaskStatus.labelRes(): Int = when (this) {
    SubAgentTaskStatus.RUNNING -> R.string.sub_agent_task_status_running
    SubAgentTaskStatus.COMPLETED -> R.string.sub_agent_task_status_completed
    SubAgentTaskStatus.FAILED -> R.string.sub_agent_task_status_failed
    SubAgentTaskStatus.CANCELLED -> R.string.sub_agent_task_status_cancelled
    SubAgentTaskStatus.TOKEN_LIMIT -> R.string.sub_agent_task_status_token_limit
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))

private fun formatDay(millis: Long): String =
    SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))
