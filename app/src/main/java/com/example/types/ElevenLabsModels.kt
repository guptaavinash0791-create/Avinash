package com.example.types

enum class VoiceProviderType(val displayName: String, val subtitle: String) {
    SYSTEM("System Voice", "Android On-Device TTS (Primary • Offline-ready)"),
    ELEVENLABS("ElevenLabs (Optional)", "Optional cloud voice • auto-switches to System Voice if unavailable")
}

enum class ElevenLabsConnectionStatus(val displayLabel: String) {
    NOT_CONFIGURED("Not Configured"),
    TESTING("Testing…"),
    CONNECTED("Connected"),
    INVALID_API_KEY("Invalid API Key"),
    QUOTA_EXCEEDED("Quota Exceeded"),
    RATE_LIMITED("Rate Limited"),
    NETWORK_ERROR("Network Error"),
    SERVER_ERROR("Server Error"),
    UNKNOWN_ERROR("Error")
}

enum class ElevenLabsErrorCategory {
    NOT_CONFIGURED,
    INVALID_API_KEY,
    INVALID_VOICE_ID,
    QUOTA_EXCEEDED,
    UNSUPPORTED_LANGUAGE,
    RATE_LIMITED,
    NETWORK_ERROR,
    SERVER_ERROR,
    UNKNOWN_ERROR
}

enum class TestVoiceStatus(val label: String) {
    IDLE("Ready"),
    GENERATING("Generating…"),
    PLAYING("Playing…"),
    COMPLETED("Completed"),
    ERROR("Error")
}

data class ElevenLabsVoiceProfile(
    val voiceId: String,
    val name: String,
    val category: String = "custom",
    val accent: String = "",
    val description: String = "",
    val previewUrl: String? = null
)

data class ElevenLabsNormalizedError(
    val category: ElevenLabsErrorCategory,
    val connectionStatus: ElevenLabsConnectionStatus,
    val userMessage: String
)

data class ElevenLabsDiagnostics(
    val status: ElevenLabsConnectionStatus = ElevenLabsConnectionStatus.NOT_CONFIGURED,
    val statusMessage: String = "",
    val availableVoices: List<ElevenLabsVoiceProfile> = emptyList(),
    val voicesLoadedFromApi: Boolean = false,
    val lastErrorCategory: ElevenLabsErrorCategory? = null
)

data class VoiceDebugEvent(
    val timestampMillis: Long = System.currentTimeMillis(),
    val stage: String
)
