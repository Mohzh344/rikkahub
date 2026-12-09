package me.rerere.rikkahub.ui.pages.setting

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.ai.mcp.McpServerConfig
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import me.rerere.rikkahub.data.model.SUB_AGENT_MAX_STEPS
import me.rerere.rikkahub.data.model.SUB_AGENT_TIMEOUT_MINUTES
import me.rerere.rikkahub.data.model.SUB_AGENT_TOKEN_BUDGET_DEFAULT
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentApprovalMode
import me.rerere.rikkahub.ui.components.ai.ModelField
import me.rerere.rikkahub.ui.components.ai.ModelListSheet
import me.rerere.rikkahub.ui.components.ai.rememberModelListState
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/** 单个子代理的编辑页 */
@Composable
fun SettingSubAgentDetailPage(id: String) {
    val vm: SettingSubAgentDetailVM = koinViewModel(parameters = { parametersOf(id) })
    val agent by vm.agent.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showDeleteDialog by remember { mutableStateOf(false) }
    val current = agent
    val title = current?.name?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.sub_agent_page_unnamed)

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = { BackButton() },
                actions = {
                    IconButton(
                        onClick = {
                            navController.navigate(Screen.SettingSubAgentTasks(agentId = id))
                        }
                    ) {
                        Icon(HugeIcons.Clock01, null)
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        if (current == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.sub_agent_detail_not_found))
            }
        } else {
            SubAgentDetailContent(
                innerPadding = innerPadding,
                agent = current,
                providers = settings.providers,
                mcpServers = settings.mcpServers,
                onUpdate = { updated -> vm.update { updated } },
                onOpenTasks = { navController.navigate(Screen.SettingSubAgentTasks(agentId = id)) },
                onDelete = { showDeleteDialog = true },
            )
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.sub_agent_detail_delete_confirm_title)) },
            text = { Text(stringResource(R.string.sub_agent_detail_delete_confirm_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        vm.delete {
                            navController.popBackStack()
                        }
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SubAgentDetailContent(
    innerPadding: PaddingValues,
    agent: SubAgent,
    providers: List<ProviderSetting>,
    mcpServers: List<McpServerConfig>,
    onUpdate: (SubAgent) -> Unit,
    onOpenTasks: () -> Unit,
    onDelete: () -> Unit,
) {
    val modelListState = rememberModelListState(
        modelId = agent.modelId,
        providers = providers,
        type = ModelType.CHAT,
    )
    ModelListSheet(
        state = modelListState,
        onSelect = { model -> onUpdate(agent.copy(modelId = model.id)) },
    )
    val enabledMcpServers = mcpServers.filter { it.commonOptions.enable }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            UIAvatar(
                name = agent.name.ifBlank { stringResource(R.string.sub_agent_page_unnamed) },
                value = agent.avatar,
                modifier = Modifier.size(104.dp),
                onUpdate = { avatar -> onUpdate(agent.copy(avatar = avatar)) },
            )
        }

        CardGroup {
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_name)) },
            ) {
                OutlinedTextField(
                    value = agent.name,
                    onValueChange = { onUpdate(agent.copy(name = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_description)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_description_desc)) },
            ) {
                OutlinedTextField(
                    value = agent.description,
                    onValueChange = { onUpdate(agent.copy(description = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                )
            }
            switchItem(
                checked = agent.enabled,
                onCheckedChange = { onUpdate(agent.copy(enabled = it)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_enabled_desc)) },
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_enabled)) },
            )
        }

        CardGroup {
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_model)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_model_desc)) },
            ) {
                ModelField(
                    model = modelListState.currentModel,
                    onClick = { modelListState.open() },
                )
            }
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_prompt)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_prompt_desc)) },
            ) {
                OutlinedTextField(
                    value = agent.prompt,
                    onValueChange = { onUpdate(agent.copy(prompt = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 6,
                    maxLines = 12,
                    placeholder = { Text(stringResource(R.string.sub_agent_detail_prompt_placeholder)) },
                )
            }
        }

        CardGroup(title = { Text(stringResource(R.string.sub_agent_detail_tools)) }) {
            switchItem(
                checked = agent.enableWebSearch,
                onCheckedChange = { onUpdate(agent.copy(enableWebSearch = it)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_web_search_desc)) },
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_web_search)) },
            )
            LOCAL_TOOL_OPTIONS.forEach { option ->
                val checked = agent.localTools.contains(option)
                switchItem(
                    checked = checked,
                    onCheckedChange = { enabled ->
                        val tools = if (enabled) {
                            agent.localTools + option
                        } else {
                            agent.localTools - option
                        }
                        onUpdate(agent.copy(localTools = tools))
                    },
                    headlineContent = { Text(stringResource(option.titleRes())) },
                )
            }
        }

        CardGroup(title = { Text(stringResource(R.string.sub_agent_detail_mcp_servers)) }) {
            if (enabledMcpServers.isEmpty()) {
                item(headlineContent = { Text(stringResource(R.string.sub_agent_detail_no_mcp)) })
            } else {
                enabledMcpServers.forEach { server ->
                    val checked = server.id in agent.mcpServers
                    switchItem(
                        checked = checked,
                        onCheckedChange = { enabled ->
                            val servers = if (enabled) {
                                agent.mcpServers + server.id
                            } else {
                                agent.mcpServers - server.id
                            }
                            onUpdate(agent.copy(mcpServers = servers))
                        },
                        headlineContent = { Text(server.commonOptions.name.ifBlank { "MCP" }) },
                    )
                }
            }
        }

        CardGroup(title = { Text(stringResource(R.string.sub_agent_detail_approval)) }) {
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_approval_desc)) },
            ) {
                ApprovalModeRow(
                    label = stringResource(R.string.sub_agent_detail_approval_once),
                    description = stringResource(R.string.sub_agent_detail_approval_once_desc),
                    selected = agent.approvalMode == SubAgentApprovalMode.ONCE,
                    onClick = { onUpdate(agent.copy(approvalMode = SubAgentApprovalMode.ONCE)) },
                )
                ApprovalModeRow(
                    label = stringResource(R.string.sub_agent_detail_approval_follow),
                    description = stringResource(R.string.sub_agent_detail_approval_follow_desc),
                    selected = agent.approvalMode == SubAgentApprovalMode.FOLLOW,
                    onClick = { onUpdate(agent.copy(approvalMode = SubAgentApprovalMode.FOLLOW)) },
                )
                ApprovalModeRow(
                    label = stringResource(R.string.sub_agent_detail_approval_never),
                    description = stringResource(R.string.sub_agent_detail_approval_never_desc),
                    selected = agent.approvalMode == SubAgentApprovalMode.NEVER,
                    onClick = { onUpdate(agent.copy(approvalMode = SubAgentApprovalMode.NEVER)) },
                )
            }
        }

        CardGroup(title = { Text(stringResource(R.string.sub_agent_detail_limits)) }) {
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_timeout)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_timeout_desc)) },
            ) {
                NumberLimitField(
                    value = agent.timeoutMinutes,
                    fallback = SUB_AGENT_TIMEOUT_MINUTES,
                    onValueChange = { onUpdate(agent.copy(timeoutMinutes = it)) },
                )
            }
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_max_steps)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_max_steps_desc)) },
            ) {
                NumberLimitField(
                    value = agent.maxSteps,
                    fallback = SUB_AGENT_MAX_STEPS,
                    onValueChange = { onUpdate(agent.copy(maxSteps = it)) },
                )
            }
            formItem(
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_token_budget)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_token_budget_desc)) },
            ) {
                NumberLimitField(
                    value = agent.maxTokensPerTask,
                    fallback = SUB_AGENT_TOKEN_BUDGET_DEFAULT,
                    maxDigits = 7,
                    onValueChange = { onUpdate(agent.copy(maxTokensPerTask = it)) },
                )
            }
        }

        CardGroup(title = { Text(stringResource(R.string.sub_agent_detail_context)) }) {
            switchItem(
                checked = agent.keepContext,
                onCheckedChange = { onUpdate(agent.copy(keepContext = it)) },
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_keep_context_desc)) },
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_keep_context)) },
            )
        }

        CardGroup {
            item(
                onClick = onOpenTasks,
                supportingContent = { Text(stringResource(R.string.sub_agent_detail_tasks_desc)) },
                headlineContent = { Text(stringResource(R.string.sub_agent_detail_tasks)) },
            )
        }

        CardGroup {
            item(
                onClick = onDelete,
                headlineContent = {
                    Text(
                        text = stringResource(R.string.sub_agent_detail_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
            )
        }
    }
}

/** 可以给子代理开的全部内置工具 */
private val LOCAL_TOOL_OPTIONS = listOf(
    LocalToolOption.JavascriptEngine,
    LocalToolOption.TimeInfo,
    LocalToolOption.Clipboard,
    LocalToolOption.Tts,
    LocalToolOption.AskUser,
    LocalToolOption.ScreenTime,
    LocalToolOption.Calendar,
    LocalToolOption.ChartDisplay,
    LocalToolOption.PhoneUse,
)

@StringRes
internal fun LocalToolOption.titleRes(): Int = when (this) {
    LocalToolOption.JavascriptEngine -> R.string.assistant_page_local_tools_javascript_engine_title
    LocalToolOption.TimeInfo -> R.string.assistant_page_local_tools_time_info_title
    LocalToolOption.Clipboard -> R.string.assistant_page_local_tools_clipboard_title
    LocalToolOption.Tts -> R.string.assistant_page_local_tools_tts_title
    LocalToolOption.AskUser -> R.string.assistant_page_local_tools_ask_user_title
    LocalToolOption.ScreenTime -> R.string.assistant_page_local_tools_screen_time_title
    LocalToolOption.Calendar -> R.string.assistant_page_local_tools_calendar_title
    LocalToolOption.ChartDisplay -> R.string.assistant_page_local_tools_chart_display_title
    LocalToolOption.PhoneUse -> R.string.assistant_page_local_tools_phone_use_title
}

/**
 * 数字上限：勾上「不限」就是 null，输入框留空或写成 0 时回到默认值。
 * 关掉「不限」会用输入框里最后那个有效值，没写过就用默认值。
 */
@Composable
private fun NumberLimitField(
    value: Int?,
    fallback: Int,
    maxDigits: Int = 4,
    onValueChange: (Int?) -> Unit,
) {
    val unlimited = value == null
    var text by remember(value) { mutableStateOf((value ?: fallback).toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                val digits = input.filter { it.isDigit() }.take(maxDigits)
                text = digits
                val parsed = digits.toIntOrNull()
                if (parsed != null && parsed > 0) onValueChange(parsed)
            },
            enabled = !unlimited,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(
                checked = unlimited,
                onCheckedChange = { checked ->
                    if (checked) {
                        onValueChange(null)
                    } else {
                        onValueChange(text.toIntOrNull()?.takeIf { it > 0 } ?: fallback)
                    }
                },
            )
            Text(
                text = stringResource(R.string.sub_agent_detail_unlimited),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** 子代理审批方式的一行 */
@Composable
private fun ApprovalModeRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
