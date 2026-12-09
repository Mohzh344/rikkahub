package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.subagent.SubAgentApprovalBridge
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

/**
 * 子代理在主对话里发起的审批：一次只画一个请求，批了或拒了才轮到下一个。
 *
 * 请求挂在 [SubAgentApprovalBridge] 上，任务那边正等着这个决定。
 */
@Composable
fun SubAgentApprovalCard(
    conversationId: Uuid,
    modifier: Modifier = Modifier,
) {
    val bridge: SubAgentApprovalBridge = koinInject()
    val pending by bridge.pending.collectAsStateWithLifecycle()
    val request = pending.values
        .filter { it.conversationId == conversationId }
        .minByOrNull { it.id } ?: return
    var note by remember(request.id) { mutableStateOf("") }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.sub_agent_approval_title, request.agentName),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(text = request.action, style = MaterialTheme.typography.bodyMedium)
            if (request.reason.isNotBlank()) {
                Text(
                    text = request.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.sub_agent_approval_note)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { bridge.decide(request.id, approved = false, note = note) }) {
                    Text(stringResource(R.string.sub_agent_approval_reject))
                }
                Button(onClick = { bridge.decide(request.id, approved = true, note = note) }) {
                    Text(stringResource(R.string.sub_agent_approval_accept))
                }
            }
        }
    }
}
