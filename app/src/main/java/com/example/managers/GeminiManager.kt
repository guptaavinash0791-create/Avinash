package com.example.managers

import com.example.services.GeminiClient
import com.example.services.GeminiConnectionService
import com.example.services.GeminiService
import com.example.types.CommandIntent
import com.example.types.GeminiConnectionDiagnostics
import kotlinx.coroutines.flow.StateFlow

/**
 * Single-responsibility manager coordinating Gemini API diagnostics, connection tests,
 * and smart web search grounding heuristics.
 */
class GeminiManager(
    private val geminiClient: GeminiClient,
    private val geminiService: GeminiService,
    private val connectionService: GeminiConnectionService
) {
    val diagnostics: StateFlow<GeminiConnectionDiagnostics> = connectionService.diagnostics

    suspend fun testConnection(): GeminiConnectionDiagnostics = connectionService.testConnection()

    suspend fun refreshKeyPresence() = connectionService.refreshKeyPresenceOnly()

    fun shouldUseWebSearch(prompt: String, intent: CommandIntent): Boolean {
        return GeminiClient.shouldUseWebSearch(prompt, intent)
    }

    fun underlyingService(): GeminiService = geminiService
    fun underlyingClient(): GeminiClient = geminiClient
}
