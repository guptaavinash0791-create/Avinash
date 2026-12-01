package com.example.types

import java.util.UUID

enum class MemoryType(val label: String, val description: String) {
    USER_PREFERENCE("User Preference", "Tone, language, and response style preferences"),
    PERSONALIZATION("Personalization", "UI theme, assistant style, and personal identity"),
    IMPORTANT_CONTEXT("Important Context", "Non-sensitive key facts you asked Mikasa to remember"),
    STUDY_CONTEXT("Study Context", "Subjects, exams, weak topics, and revision progress"),
    CODING_CONTEXT("Coding Context", "Preferred languages, projects, and coding habits"),
    ROUTINE("Routine", "Daily habits and study/work schedules"),
    CUSTOM_COMMAND("Custom Command", "Personalized shortcut phrases and triggers");

    companion object {
        fun fromStoredName(rawName: String): MemoryType {
            return when (rawName.uppercase()) {
                "IMPORTANT_INFO", "CONVERSATION_CONTEXT" -> IMPORTANT_CONTEXT
                else -> entries.firstOrNull { it.name.equals(rawName, ignoreCase = true) }
                    ?: IMPORTANT_CONTEXT
            }
        }
    }
}

data class MemoryItem(
    val id: String = UUID.randomUUID().toString(),
    val type: MemoryType,
    val content: String,
    val preferenceKey: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
    val isPinned: Boolean = false
)

data class MemoryConsentProposal(
    val id: String = UUID.randomUUID().toString(),
    val type: MemoryType,
    val content: String,
    val preferenceKey: String? = null,
    val promptMessage: String
)

sealed interface MemorySaveResult {
    data class Saved(val item: MemoryItem, val replacedPrevious: Boolean = false) : MemorySaveResult
    data object Duplicate : MemorySaveResult
    data object SensitiveBlocked : MemorySaveResult
    data object Paused : MemorySaveResult
    data class Failed(val message: String) : MemorySaveResult
}
