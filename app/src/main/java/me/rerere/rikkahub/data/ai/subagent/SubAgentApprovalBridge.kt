package me.rerere.rikkahub.data.ai.subagent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

/** 子代理发起的、正等用户在主对话里回话的审批请求 */
data class SubAgentApprovalRequest(
    val id: String,
    val conversationId: Uuid,
    val agentId: Uuid,
    val agentName: String,
    val action: String,
    val reason: String,
)

/** 用户对一次子代理审批的决定 */
data class SubAgentApprovalDecision(
    val approved: Boolean,
    val note: String = "",
)

/**
 * 子代理和主对话之间的审批桥。
 *
 * 子代理跑在自己的循环里，用户只看得见主对话；所以子代理要问的时候把请求挂在这里，
 * 主对话的聊天页把它画成卡片，用户点同意或拒绝后这里放开子代理那一步。
 * 调用方的协程被取消（用户点了停止）时，请求自动从列表里消失。
 */
class SubAgentApprovalBridge {
    private val _pending = MutableStateFlow<Map<String, SubAgentApprovalRequest>>(emptyMap())
    val pending: StateFlow<Map<String, SubAgentApprovalRequest>> = _pending.asStateFlow()
    private val waiters = ConcurrentHashMap<String, CompletableDeferred<SubAgentApprovalDecision>>()

    suspend fun request(request: SubAgentApprovalRequest): SubAgentApprovalDecision {
        val deferred = CompletableDeferred<SubAgentApprovalDecision>()
        waiters[request.id] = deferred
        _pending.update { it + (request.id to request) }
        try {
            return deferred.await()
        } finally {
            waiters.remove(request.id)
            _pending.update { it - request.id }
        }
    }

    fun decide(requestId: String, approved: Boolean, note: String = "") {
        val deferred = waiters[requestId] ?: return
        _pending.update { it - requestId }
        deferred.complete(SubAgentApprovalDecision(approved = approved, note = note))
    }

    fun pendingOf(conversationId: Uuid): List<SubAgentApprovalRequest> =
        _pending.value.values.filter { it.conversationId == conversationId }
}
