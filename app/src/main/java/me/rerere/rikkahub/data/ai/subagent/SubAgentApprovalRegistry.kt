package me.rerere.rikkahub.data.ai.subagent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.uuid.Uuid

/**
 * 记住用户在哪些对话里放过了哪些子代理（「同意，本对话别再问」）。
 *
 * 只存在内存里：重启后重新问一次是安全的默认，宁可多问一次也不要悄悄放行。
 */
class SubAgentApprovalRegistry {
    private val approved = MutableStateFlow<Set<String>>(emptySet())

    private fun key(conversationId: Uuid, agentId: Uuid) = "$conversationId|$agentId"

    fun isApprovedForConversation(conversationId: Uuid, agentId: Uuid): Boolean =
        key(conversationId, agentId) in approved.value

    fun approveForConversation(conversationId: Uuid, agentId: Uuid) {
        approved.value = approved.value + key(conversationId, agentId)
    }

    fun clearConversation(conversationId: Uuid) {
        val prefix = "$conversationId|"
        approved.value = approved.value.filterNot { it.startsWith(prefix) }.toSet()
    }
}
