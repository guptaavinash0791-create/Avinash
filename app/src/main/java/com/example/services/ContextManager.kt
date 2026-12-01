package com.example.services

import com.example.android.apps.InstalledAppInfo
import com.example.types.CommandIntent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ShortTermContextState(
    val lastOpenedApp: String? = null,
    val lastTargetEntity: String? = null,
    val lastIntent: CommandIntent? = null,
    val lastQuery: String? = null,
    val lastUpdatedMillis: Long = 0L,
    val pendingAppCandidates: List<InstalledAppInfo> = emptyList()
)

/**
 * Maintains short-term conversational & app-action context in RAM so follow-up commands
 * (e.g., "Open YouTube." -> "Play my music." or disambiguating between multiple installed apps)
 * resolve naturally without repeating questions.
 */
class ContextManager(
    private val contextTtlMillis: Long = 10 * 60 * 1000L
) {
    private val _state = MutableStateFlow(ShortTermContextState())
    val state: StateFlow<ShortTermContextState> = _state.asStateFlow()

    fun recordExecutedAction(
        intent: CommandIntent,
        targetEntity: String? = null,
        query: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val openedApp = when (intent) {
            CommandIntent.PLAY_YOUTUBE -> "YouTube"
            CommandIntent.OPEN_INSTAGRAM -> "Instagram"
            CommandIntent.OPEN_WHATSAPP -> "WhatsApp"
            CommandIntent.OPEN_MAPS -> "Maps"
            CommandIntent.OPEN_SETTINGS -> "Settings"
            CommandIntent.OPEN_DIALER -> "Phone Dialer"
            CommandIntent.OPEN_MESSAGING -> "Messages"
            CommandIntent.OPEN_APP -> targetEntity?.trim()?.takeIf { it.isNotBlank() }
            else -> _state.value.lastOpenedApp
        }

        _state.value = ShortTermContextState(
            lastOpenedApp = openedApp,
            lastTargetEntity = targetEntity?.trim()?.takeIf { it.isNotBlank() } ?: _state.value.lastTargetEntity,
            lastIntent = intent,
            lastQuery = query?.trim()?.takeIf { it.isNotBlank() } ?: _state.value.lastQuery,
            lastUpdatedMillis = nowMillis,
            pendingAppCandidates = emptyList()
        )
    }

    fun setPendingAppCandidates(candidates: List<InstalledAppInfo>, nowMillis: Long = System.currentTimeMillis()) {
        _state.value = _state.value.copy(
            pendingAppCandidates = candidates,
            lastUpdatedMillis = nowMillis
        )
    }

    fun resolvePendingAppChoice(userReply: String, nowMillis: Long = System.currentTimeMillis()): InstalledAppInfo? {
        val current = _state.value
        val candidates = current.pendingAppCandidates
        if (candidates.isEmpty() || nowMillis - current.lastUpdatedMillis > contextTtlMillis) {
            return null
        }
        val clean = userReply.trim()
        if (clean.isEmpty()) return null

        // Numeric choice ("1", "2", "first", "second")
        val index = when (clean.lowercase()) {
            "1", "first", "pehla" -> 0
            "2", "second", "doosra" -> 1
            "3", "third", "teesra" -> 2
            "4", "fourth" -> 3
            "5", "fifth" -> 4
            else -> clean.toIntOrNull()?.minus(1)
        }
        if (index != null && index in candidates.indices) {
            return candidates[index]
        }

        return candidates.firstOrNull { app ->
            app.appName.equals(clean, ignoreCase = true) ||
                app.packageName.equals(clean, ignoreCase = true)
        } ?: candidates.firstOrNull { app ->
            app.appName.contains(clean, ignoreCase = true)
        }
    }

    fun isYouTubeContextActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val current = _state.value
        if (current.lastUpdatedMillis <= 0L || nowMillis - current.lastUpdatedMillis > contextTtlMillis) {
            return false
        }
        return current.lastOpenedApp.equals("YouTube", ignoreCase = true) ||
            current.lastIntent == CommandIntent.PLAY_YOUTUBE
    }

    fun getActiveAppName(nowMillis: Long = System.currentTimeMillis()): String? {
        val current = _state.value
        if (current.lastUpdatedMillis <= 0L || nowMillis - current.lastUpdatedMillis > contextTtlMillis) {
            return null
        }
        return current.lastOpenedApp
    }

    fun buildPromptContext(nowMillis: Long = System.currentTimeMillis()): String {
        val current = _state.value
        if (current.lastUpdatedMillis <= 0L || nowMillis - current.lastUpdatedMillis > contextTtlMillis) {
            return ""
        }
        val parts = buildList {
            current.lastOpenedApp?.let { add("Last opened app: $it") }
            current.lastIntent?.let { add("Last executed action: ${it.displayLabel}") }
            current.lastTargetEntity?.let { add("Last target: $it") }
        }
        return parts.joinToString(" | ")
    }

    fun clear() {
        _state.value = ShortTermContextState()
    }
}
