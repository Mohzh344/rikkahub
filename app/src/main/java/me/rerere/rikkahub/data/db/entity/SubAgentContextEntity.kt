package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * 子代理在某个对话里的上下文，键是（对话，子代理）。
 *
 * [messages] 是 JSON 序列化的 `List<UIMessage>`：子代理自己那一侧的任务和回复，
 * 不含主对话的内容。对话被删除时随外键一起删掉。
 */
@Entity(
    tableName = "sub_agent_context",
    primaryKeys = ["sub_agent_id", "conversation_id"],
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversation_id")]
)
data class SubAgentContextEntity(
    @ColumnInfo("sub_agent_id")
    val subAgentId: String,
    @ColumnInfo("conversation_id")
    val conversationId: String,
    @ColumnInfo("messages")
    val messages: String,
    @ColumnInfo("updated_at")
    val updatedAt: Long,
)
