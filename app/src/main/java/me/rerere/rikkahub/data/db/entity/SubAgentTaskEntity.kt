package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一次子代理任务的记录。
 *
 * 只记任务本身和最终结果，子代理的完整上下文（思考步骤、工具调用）存在
 * [SubAgentContextEntity] 里，按（对话，子代理）一对一行。
 */
@Entity(
    tableName = "sub_agent_task",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("sub_agent_id", "started_at"),
        Index("conversation_id"),
    ]
)
data class SubAgentTaskEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo("sub_agent_id")
    val subAgentId: String,
    @ColumnInfo("conversation_id")
    val conversationId: String,
    /** 主助手交给子代理的任务文本 */
    @ColumnInfo("task")
    val task: String,
    /** [me.rerere.rikkahub.data.model.SubAgentTaskStatus] 的名字 */
    @ColumnInfo("status")
    val status: String,
    @ColumnInfo("started_at")
    val startedAt: Long,
    @ColumnInfo("finished_at")
    val finishedAt: Long? = null,
    @ColumnInfo("step_count")
    val stepCount: Int = 0,
    /** 输入 token，提供方没返回用量时是 0 */
    @ColumnInfo("prompt_tokens", defaultValue = "0")
    val promptTokens: Int = 0,
    /** 输出 token */
    @ColumnInfo("completion_tokens", defaultValue = "0")
    val completionTokens: Int = 0,
    /** 命中缓存的输入 token */
    @ColumnInfo("cached_tokens", defaultValue = "0")
    val cachedTokens: Int = 0,
    /** 提供方有没有返回 token 用量 */
    @ColumnInfo("usage_reported", defaultValue = "0")
    val usageReported: Boolean = false,
    /** 子代理最后一条回复的正文 */
    @ColumnInfo("reply")
    val reply: String = "",
    /** 失败时的原因，成功为 null */
    @ColumnInfo("error")
    val error: String? = null,
)
