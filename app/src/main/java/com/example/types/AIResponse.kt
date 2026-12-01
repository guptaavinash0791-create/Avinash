package com.example.types

import com.example.utils.GeminiModelOption

enum class AIErrorType {
    MISSING_API_KEY,
    INVALID_API_KEY,
    MODEL_UNAVAILABLE,
    NETWORK_ERROR,
    SERVICE_UNAVAILABLE,
    RATE_LIMITED,
    TIMEOUT,
    CANCELLED,
    UNKNOWN
}

enum class GeminiConnectionStatus(val displayLabel: String) {
    NOT_CONFIGURED("Not Configured"),
    VALIDATING("Validating…"),
    CONNECTED("Connected"),
    INVALID_KEY("Invalid Key"),
    MODEL_UNAVAILABLE("Model Unavailable"),
    QUOTA_ERROR("Quota Error"),
    NETWORK_ERROR("Network Error"),
    UNKNOWN_ERROR("Unknown Error")
}

enum class GeminiKeySource(val label: String) {
    USER_SETTINGS("User Settings"),
    ENV_GEMINI_API_KEY("Env (GEMINI_API_KEY)"),
    ENV_GOOGLE_API_KEY("Env (GOOGLE_API_KEY)"),
    NONE("Missing")
}

data class GeminiNormalizedError(
    val connectionStatus: GeminiConnectionStatus,
    val aiErrorType: AIErrorType,
    val errorCategory: String,
    val userMessage: String
)

data class GeminiConnectionDiagnostics(
    val status: GeminiConnectionStatus = GeminiConnectionStatus.NOT_CONFIGURED,
    val selectedModel: String = "gemini-2.5-flash",
    val apiKeyConfigured: Boolean = false,
    val maskedKeyPreview: String = "",
    val keySource: GeminiKeySource = GeminiKeySource.NONE,
    val envOverrideIgnored: Boolean = false,
    val lastRequestStatus: String = "Not Tested",
    val lastErrorCategory: String = "None",
    val statusMessage: String = "",
    val testResponsePreview: String? = null,
    val availableModels: List<GeminiModelOption> = emptyList(),
    val modelsFetchedFromApi: Boolean = false,
    val isSelectedModelAvailable: Boolean = true,
    val lastCheckedMillis: Long? = null
)

data class InlineImagePart(
    val mimeType: String,
    val base64Data: String
)

data class AIRequestConfig(
    val modelId: String,
    val temperature: Float,
    val maxOutputTokens: Int,
    val systemInstruction: String,
    val enableWebSearch: Boolean = false,
    val inlineImages: List<InlineImagePart> = emptyList()
)

sealed interface AIStreamEvent {
    data class Chunk(val deltaText: String) : AIStreamEvent
    data class Completed(val fullText: String) : AIStreamEvent
    data class Error(
        val type: AIErrorType,
        val userFriendlyMessage: String
    ) : AIStreamEvent
}
