package com.example.services

import android.content.Context
import com.example.types.CommandIntent
import com.example.types.MemoryConsentProposal
import com.example.types.MemoryItem
import com.example.types.MemorySaveResult
import com.example.types.MemoryType
import com.example.utils.Helpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Modular Smart Memory Service coordinating MemoryStore, MemoryExtractor, and MemoryManager.
 */
interface MemoryService {
    val memories: StateFlow<List<MemoryItem>>
    val lastSaveError: StateFlow<String?>
    suspend fun addMemory(type: MemoryType, content: String, isPinned: Boolean = false): Boolean
    suspend fun addMemoryDetailed(
        type: MemoryType,
        content: String,
        preferenceKey: String? = null,
        isPinned: Boolean = false,
        respectPausedState: Boolean = false,
        memoryEnabled: Boolean = true
    ): MemorySaveResult
    suspend fun updateMemory(id: String, type: MemoryType, newContent: String): Boolean
    suspend fun removeMemory(id: String)
    suspend fun clearMemories()
    fun searchMemories(query: String, filterType: MemoryType? = null): List<MemoryItem>
    fun exportMemories(): String
    suspend fun captureSafeContext(userMessage: String, memoryEnabled: Boolean)
    suspend fun analyzeTurnForMemory(
        userMessage: String,
        memoryEnabled: Boolean
    ): MemoryConsentProposal?
    fun buildPromptContext(memoryEnabled: Boolean): String
    fun buildPromptContextForTurn(
        userMessage: String,
        intent: CommandIntent,
        memoryEnabled: Boolean
    ): String
}

class SessionMemoryService(
    context: Context,
    private val store: MemoryStore = MemoryStore(context),
    private val extractor: MemoryExtractor = MemoryExtractor(),
    private val manager: MemoryManager = MemoryManager()
) : MemoryService {

    private val _memories = MutableStateFlow<List<MemoryItem>>(emptyList())
    override val memories: StateFlow<List<MemoryItem>> = _memories.asStateFlow()

    private val _lastSaveError = MutableStateFlow<String?>(null)
    override val lastSaveError: StateFlow<String?> = _lastSaveError.asStateFlow()

    init {
        _memories.value = store.loadAll()
    }

    override suspend fun addMemory(
        type: MemoryType,
        content: String,
        isPinned: Boolean
    ): Boolean {
        return when (addMemoryDetailed(type = type, content = content, isPinned = isPinned)) {
            is MemorySaveResult.Saved, MemorySaveResult.Duplicate -> true
            else -> false
        }
    }

    override suspend fun addMemoryDetailed(
        type: MemoryType,
        content: String,
        preferenceKey: String?,
        isPinned: Boolean,
        respectPausedState: Boolean,
        memoryEnabled: Boolean
    ): MemorySaveResult {
        if (respectPausedState && !memoryEnabled) {
            return MemorySaveResult.Paused
        }

        val cleaned = content.trim()
        if (cleaned.isBlank() || Helpers.containsSensitiveData(cleaned)) {
            return MemorySaveResult.SensitiveBlocked
        }

        val resolvedPrefKey = preferenceKey ?: extractor.inferPreferenceKey(cleaned, type)
        val current = _memories.value

        val exactDuplicate = current.any {
            it.content.equals(cleaned, ignoreCase = true) && it.type == type
        }
        if (exactDuplicate) return MemorySaveResult.Duplicate

        val now = System.currentTimeMillis()
        // Resolve contradictory preference by replacing older entry sharing the same preferenceKey
        val replaced = resolvedPrefKey != null && current.any { it.preferenceKey == resolvedPrefKey }
        val filteredExisting = if (resolvedPrefKey != null) {
            current.filterNot { it.preferenceKey == resolvedPrefKey }
        } else {
            current
        }

        val newItem = MemoryItem(
            type = type,
            content = cleaned.take(240),
            preferenceKey = resolvedPrefKey,
            createdAtMillis = now,
            updatedAtMillis = now,
            isPinned = isPinned
        )

        val updated = (listOf(newItem) + filteredExisting).take(MAX_MEMORIES)
        val persisted = store.saveAll(updated)
        return if (persisted) {
            _lastSaveError.value = null
            _memories.value = updated
            MemorySaveResult.Saved(item = newItem, replacedPrevious = replaced)
        } else {
            val errMsg = "Memory save nahi ho paayi. Dobara try karo."
            _lastSaveError.value = errMsg
            MemorySaveResult.Failed(errMsg)
        }
    }

    override suspend fun updateMemory(id: String, type: MemoryType, newContent: String): Boolean {
        val cleaned = newContent.trim()
        if (cleaned.isBlank() || Helpers.containsSensitiveData(cleaned)) {
            return false
        }
        val prefKey = extractor.inferPreferenceKey(cleaned, type)
        val now = System.currentTimeMillis()
        val updated = _memories.value.map { item ->
            if (item.id == id) {
                item.copy(
                    type = type,
                    content = cleaned.take(240),
                    preferenceKey = prefKey,
                    updatedAtMillis = now
                )
            } else {
                item
            }
        }
        val persisted = store.saveAll(updated)
        if (persisted) {
            _memories.value = updated
            _lastSaveError.value = null
        } else {
            _lastSaveError.value = "Memory save nahi ho paayi. Dobara try karo."
        }
        return persisted
    }

    override suspend fun removeMemory(id: String) {
        val updated = _memories.value.filterNot { it.id == id }
        _memories.value = updated
        store.saveAll(updated)
    }

    override suspend fun clearMemories() {
        _memories.value = emptyList()
        store.clear()
    }

    override fun searchMemories(query: String, filterType: MemoryType?): List<MemoryItem> {
        return store.search(_memories.value, query, filterType)
    }

    override fun exportMemories(): String {
        return store.exportAsText(_memories.value)
    }

    override suspend fun captureSafeContext(userMessage: String, memoryEnabled: Boolean) {
        if (!memoryEnabled) return
        val outcome = extractor.analyzeMessage(userMessage, _memories.value)
        if (outcome.blockedSensitive) return
        outcome.directSaveItem?.let { item ->
            addMemoryDetailed(
                type = item.type,
                content = item.content,
                preferenceKey = item.preferenceKey,
                isPinned = item.isPinned,
                respectPausedState = true,
                memoryEnabled = memoryEnabled
            )
        }
    }

    override suspend fun analyzeTurnForMemory(
        userMessage: String,
        memoryEnabled: Boolean
    ): MemoryConsentProposal? {
        if (!memoryEnabled) return null
        val outcome = extractor.analyzeMessage(userMessage, _memories.value)
        if (outcome.blockedSensitive) return null
        if (outcome.directSaveItem != null) {
            addMemoryDetailed(
                type = outcome.directSaveItem.type,
                content = outcome.directSaveItem.content,
                preferenceKey = outcome.directSaveItem.preferenceKey,
                isPinned = outcome.directSaveItem.isPinned,
                respectPausedState = true,
                memoryEnabled = true
            )
            return null
        }
        return outcome.consentProposal
    }

    override fun buildPromptContext(memoryEnabled: Boolean): String {
        if (!memoryEnabled) return ""
        val items = _memories.value.take(8)
        return manager.formatForPrompt(items)
    }

    override fun buildPromptContextForTurn(
        userMessage: String,
        intent: CommandIntent,
        memoryEnabled: Boolean
    ): String {
        if (!memoryEnabled) return ""
        val relevant = manager.retrieveRelevantMemories(
            allMemories = _memories.value,
            userMessage = userMessage,
            intent = intent,
            limit = 6
        )
        return manager.formatForPrompt(relevant)
    }

    companion object {
        private const val MAX_MEMORIES = 60
    }
}
