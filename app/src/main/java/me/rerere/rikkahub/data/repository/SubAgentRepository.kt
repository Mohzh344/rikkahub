package me.rerere.rikkahub.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.db.dao.SubAgentDAO
import me.rerere.rikkahub.data.db.entity.SubAgentContextEntity
import me.rerere.rikkahub.data.db.entity.SubAgentTaskEntity
import me.rerere.rikkahub.data.model.SubAgentTask
import me.rerere.rikkahub.data.model.SubAgentTaskStatus
import me.rerere.rikkahub.utils.JsonInstant
import kotlin.time.Clock
import kotlin.uuid.Uuid

/**
 * 子代理的任务记录和上下文。
 *
 * 任务和上下文都按对话隔离：同一个子代理在不同对话里的上下文互不可见，
 * 对话被删除时数据库里的行随外键一起删掉；子代理本身被删除时由调用方调 [deleteAll]。
 */
class SubAgentRepository(
    private val dao: SubAgentDAO,
) {
    /** 某个子代理的任务，新的在前 */
    fun tasksFlow(subAgentId: Uuid): Flow<List<SubAgentTask>> =
        dao.tasksFlow(subAgentId.toString()).map { tasks -> tasks.mapNotNull { it.toModel() } }

    suspend fun tasksOfConversation(subAgentId: Uuid, conversationId: Uuid): List<SubAgentTask> =
        dao.tasksOfConversation(subAgentId.toString(), conversationId.toString()).mapNotNull { it.toModel() }

    /** 记录一次任务的开始，返回任务 ID */
    suspend fun startTask(
        subAgentId: Uuid,
        conversationId: Uuid,
        task: String,
        startedAt: Long = Clock.System.now().toEpochMilliseconds(),
    ): Uuid {
        val id = Uuid.random()
        dao.insertTask(
            SubAgentTaskEntity(
                id = id.toString(),
                subAgentId = subAgentId.toString(),
                conversationId = conversationId.toString(),
                task = task,
                status = SubAgentTaskStatus.RUNNING.name,
                startedAt = startedAt,
            )
        )
        return id
    }

    suspend fun finishTask(
        taskId: Uuid,
        status: SubAgentTaskStatus,
        stepCount: Int,
        reply: String,
        error: String?,
        promptTokens: Int = 0,
        completionTokens: Int = 0,
        cachedTokens: Int = 0,
        usageReported: Boolean = false,
        finishedAt: Long = Clock.System.now().toEpochMilliseconds(),
    ) {
        dao.finishTask(
            id = taskId.toString(),
            status = status.name,
            finishedAt = finishedAt,
            stepCount = stepCount,
            promptTokens = promptTokens,
            completionTokens = completionTokens,
            cachedTokens = cachedTokens,
            usageReported = usageReported,
            reply = reply,
            error = error,
        )
    }

    /** 子代理在这个对话里攒下的上下文；没有或读不出来时返回空列表 */
    suspend fun getContext(subAgentId: Uuid, conversationId: Uuid): List<UIMessage> {
        val entity = dao.getContext(subAgentId.toString(), conversationId.toString()) ?: return emptyList()
        return runCatching {
            JsonInstant.decodeFromString<List<UIMessage>>(entity.messages)
        }.getOrDefault(emptyList())
    }

    suspend fun saveContext(subAgentId: Uuid, conversationId: Uuid, messages: List<UIMessage>) {
        dao.upsertContext(
            SubAgentContextEntity(
                subAgentId = subAgentId.toString(),
                conversationId = conversationId.toString(),
                messages = JsonInstant.encodeToString(messages),
                updatedAt = Clock.System.now().toEpochMilliseconds(),
            )
        )
    }

    /** 删除某个对话里这个子代理的上下文和任务 */
    suspend fun deleteConversation(subAgentId: Uuid, conversationId: Uuid) {
        dao.deleteContext(subAgentId.toString(), conversationId.toString())
        dao.deleteTasksOfConversation(subAgentId.toString(), conversationId.toString())
    }

    /** 子代理被删除时清掉它的全部记录 */
    suspend fun deleteAll(subAgentId: Uuid) {
        dao.deleteContextsOfSubAgent(subAgentId.toString())
        dao.deleteTasksOfSubAgent(subAgentId.toString())
    }
}

private fun SubAgentTaskEntity.toModel(): SubAgentTask? {
    val taskId = runCatching { Uuid.parse(id) }.getOrNull() ?: return null
    val agentId = runCatching { Uuid.parse(subAgentId) }.getOrNull() ?: return null
    val conversation = runCatching { Uuid.parse(conversationId) }.getOrNull() ?: return null
    return SubAgentTask(
        id = taskId,
        subAgentId = agentId,
        conversationId = conversation,
        task = task,
        status = SubAgentTaskStatus.fromName(status),
        startedAt = startedAt,
        finishedAt = finishedAt,
        stepCount = stepCount,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        cachedTokens = cachedTokens,
        usageReported = usageReported,
        reply = reply,
        error = error,
    )
}
