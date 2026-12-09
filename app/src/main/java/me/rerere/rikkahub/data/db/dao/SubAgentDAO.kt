package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import me.rerere.rikkahub.data.db.entity.SubAgentContextEntity
import me.rerere.rikkahub.data.db.entity.SubAgentTaskEntity

@Dao
interface SubAgentDAO {
    // ---- 任务 ----

    @Query("SELECT * FROM sub_agent_task WHERE sub_agent_id = :subAgentId ORDER BY started_at DESC")
    fun tasksFlow(subAgentId: String): Flow<List<SubAgentTaskEntity>>

    @Query("SELECT * FROM sub_agent_task WHERE sub_agent_id = :subAgentId ORDER BY started_at DESC")
    suspend fun tasks(subAgentId: String): List<SubAgentTaskEntity>

    @Query(
        "SELECT * FROM sub_agent_task WHERE sub_agent_id = :subAgentId AND conversation_id = :conversationId " +
            "ORDER BY started_at ASC"
    )
    suspend fun tasksOfConversation(subAgentId: String, conversationId: String): List<SubAgentTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: SubAgentTaskEntity)

    @Query(
        "UPDATE sub_agent_task SET status = :status, finished_at = :finishedAt, step_count = :stepCount, " +
            "prompt_tokens = :promptTokens, completion_tokens = :completionTokens, cached_tokens = :cachedTokens, " +
            "usage_reported = :usageReported, reply = :reply, error = :error WHERE id = :id"
    )
    suspend fun finishTask(
        id: String,
        status: String,
        finishedAt: Long,
        stepCount: Int,
        promptTokens: Int,
        completionTokens: Int,
        cachedTokens: Int,
        usageReported: Boolean,
        reply: String,
        error: String?,
    )

    @Query("DELETE FROM sub_agent_task WHERE sub_agent_id = :subAgentId AND conversation_id = :conversationId")
    suspend fun deleteTasksOfConversation(subAgentId: String, conversationId: String)

    @Query("DELETE FROM sub_agent_task WHERE sub_agent_id = :subAgentId")
    suspend fun deleteTasksOfSubAgent(subAgentId: String)

    // ---- 上下文 ----

    @Query("SELECT * FROM sub_agent_context WHERE sub_agent_id = :subAgentId AND conversation_id = :conversationId")
    suspend fun getContext(subAgentId: String, conversationId: String): SubAgentContextEntity?

    @Query("SELECT * FROM sub_agent_context WHERE sub_agent_id = :subAgentId ORDER BY updated_at DESC")
    fun contextsFlow(subAgentId: String): Flow<List<SubAgentContextEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContext(context: SubAgentContextEntity)

    @Query("DELETE FROM sub_agent_context WHERE sub_agent_id = :subAgentId AND conversation_id = :conversationId")
    suspend fun deleteContext(subAgentId: String, conversationId: String)

    @Query("DELETE FROM sub_agent_context WHERE sub_agent_id = :subAgentId")
    suspend fun deleteContextsOfSubAgent(subAgentId: String)
}
