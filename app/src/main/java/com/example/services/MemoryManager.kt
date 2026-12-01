package com.example.services

import com.example.types.CommandIntent
import com.example.types.MemoryItem
import com.example.types.MemoryType

/**
 * Selects only the most relevant memories for a given turn so unrelated facts
 * never bloat Gemini's prompt context.
 */
class MemoryManager {

    fun retrieveRelevantMemories(
        allMemories: List<MemoryItem>,
        userMessage: String,
        intent: CommandIntent = CommandIntent.GENERAL_CHAT,
        limit: Int = 6
    ): List<MemoryItem> {
        if (allMemories.isEmpty()) return emptyList()

        val tokens = userMessage.lowercase()
            .split(Regex("""[^a-zA-Z0-9\u0900-\u097F]+"""))
            .filter { it.length >= 3 }
            .toSet()

        val scored = allMemories.map { item ->
            var score = 0

            // Always bias user preferences & personalization lightly so tone/language stays consistent
            if (item.type == MemoryType.USER_PREFERENCE || item.type == MemoryType.PERSONALIZATION) {
                score += 5
            }
            if (item.isPinned) {
                score += 2
            }

            // Intent-category alignment
            when (intent) {
                CommandIntent.CODING_HELP, CommandIntent.START_CODING_MODE -> {
                    if (item.type == MemoryType.CODING_CONTEXT) score += 8
                }
                CommandIntent.STUDY_HELP, CommandIntent.START_STUDY_MODE -> {
                    if (item.type == MemoryType.STUDY_CONTEXT) score += 8
                }
                CommandIntent.CREATE_ROUTINE, CommandIntent.CREATE_REMINDER,
                CommandIntent.SHOW_TODAY_PLAN, CommandIntent.SHOW_TOMORROW_PLAN -> {
                    if (item.type == MemoryType.ROUTINE || item.type == MemoryType.STUDY_CONTEXT) score += 7
                }
                else -> Unit
            }

            // Keyword overlap
            val contentLower = item.content.lowercase()
            val overlap = tokens.count { token -> contentLower.contains(token) }
            score += overlap * 4

            item to score
        }

        return scored
            .filter { (_, score) -> score > 0 }
            .sortedWith(compareByDescending<Pair<MemoryItem, Int>> { it.second }.thenByDescending { it.first.updatedAtMillis })
            .take(limit)
            .map { it.first }
    }

    fun formatForPrompt(relevantMemories: List<MemoryItem>): String {
        if (relevantMemories.isEmpty()) return ""
        return relevantMemories.joinToString("\n") { "- [${it.type.label}] ${it.content}" }
    }
}
