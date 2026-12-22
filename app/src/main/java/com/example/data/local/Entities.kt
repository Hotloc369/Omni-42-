package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val timestamp: Long = System.currentTimeMillis(),
    val memorySummary: String = "",
    val summarizedUpToMsgId: Long = 0L
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val chatId: Long,
    val role: String, // "user" or "assistant"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val hasAction: Boolean = false,
    val actionType: String = "",
    val actionTitle: String = "",
    val actionStatusText: String = "",
    val actionSuccess: Boolean = true,
    val actionIconKey: String = "",
    val actionDetail: String = "",
    val attachmentUri: String = "",
    val attachmentType: String = "", // "image", "document"
    val actionsJson: String = ""
)
