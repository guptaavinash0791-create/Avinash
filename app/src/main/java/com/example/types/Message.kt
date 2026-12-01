package com.example.types

import java.util.UUID

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

enum class MessageStatus {
    SENDING,
    STREAMING,
    SENT,
    ERROR
}

data class Message(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val status: MessageStatus = MessageStatus.SENT,
    val detectedIntent: CommandIntent? = null,
    val isCommandFallback: Boolean = false,
    val errorType: AIErrorType? = null,
    val modelUsed: String? = null,
    val permissionDomainName: String? = null,
    val attachmentUri: String? = null,
    val attachmentLabel: String? = null
)
