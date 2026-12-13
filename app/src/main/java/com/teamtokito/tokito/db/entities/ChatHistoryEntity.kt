package com.teamtokito.tokito.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_history")
data class ChatHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val role: String = "user", // user, assistant
    val message: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val intent: String = "", // optional detected intent
    val threadId: String = DEFAULT_THREAD_ID,
    val threadTitle: String = "",
    val actionLabel: String? = null,
    val routedModelBadge: String? = null,
    val failed: Boolean = false,
    val promptTokens: Int = 0,
    val contextMaxTokens: Int = 0,
    val attachmentLabel: String? = null
) {
    companion object {
        const val DEFAULT_THREAD_ID = "default-thread"
    }
}
