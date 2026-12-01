package com.example.types

enum class AIProviderType(val displayName: String, val subtitle: String) {
    GEMINI("Gemini", "Google Gemini Developer API")
}

enum class VoiceLanguage(val label: String, val localeTag: String) {
    AUTO("Auto Detect", "en-IN"),
    HINGLISH("Hinglish (India)", "en-IN"),
    HINDI("Hindi (हिंदी)", "hi-IN"),
    ENGLISH("English", "en-US"),
    OTHER("Other Languages", "bn-IN")
}

enum class SpeechSpeedPreset(val label: String, val rate: Float) {
    SLOW("Slow", 0.82f),
    NORMAL("Normal", 1.0f),
    FAST("Fast", 1.25f);

    companion object {
        fun fromRate(rate: Float): SpeechSpeedPreset {
            return when {
                rate <= 0.9f -> SLOW
                rate >= 1.15f -> FAST
                else -> NORMAL
            }
        }
    }
}

enum class AccentTheme(val label: String) {
    VIOLET_INDIGO("Violet Indigo"),
    CYAN_NEBULA("Cyan Nebula"),
    SAKURA_PULSE("Sakura Pulse")
}

enum class ResponseStyle(val label: String, val hint: String) {
    CONCISE("Concise", "Short & warm answers"),
    BALANCED("Balanced", "Brief for simple, clear for complex"),
    DETAILED("Detailed", "Thorough step-by-step explanations")
}

enum class AssistantStatus(val label: String) {
    ONLINE("Online"),
    LISTENING("Listening…"),
    THINKING("Thinking…"),
    SPEAKING("Speaking…"),
    API_KEY_MISSING("API Key Needed")
}

data class VoiceSettings(
    val voiceEnabled: Boolean = true,
    val voiceProvider: VoiceProviderType = VoiceProviderType.SYSTEM,
    val selectedTtsEngine: String = "",
    val selectedVoiceProfile: MikasaVoiceProfile = MikasaVoiceProfile.SOFT_GIRLFRIEND,
    val selectedVoicePersonalityId: String = "natural_female",
    val emotionAwareVoiceEnabled: Boolean = true,
    val autoVoiceSelectionEnabled: Boolean = true,
    val geminiLiveEnabled: Boolean = false,
    val language: VoiceLanguage = VoiceLanguage.AUTO,
    val preferredLanguageTag: String = "en-IN",
    val selectedVoiceId: String = "",
    val elevenLabsVoiceId: String = "",
    val elevenLabsStability: Float = 0.50f,
    val elevenLabsSimilarity: Float = 0.75f,
    val elevenLabsStyle: Float = 0.25f,
    val speechNormalizerEnabled: Boolean = true,
    val speechSpeed: Float = 1.0f,
    val pitch: Float = 1.02f,
    val volume: Float = 1.0f,
    val autoSpeak: Boolean = false,
    val handsFreeMode: Boolean = false,
    val interruptMikasaEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeWordSensitivity: Float = 0.65f,
    val wakePhrase: String = "Hey Mikasa"
)

data class AppSettings(
    // AI Section
    val aiProvider: AIProviderType = AIProviderType.GEMINI,
    val modelId: String = "gemini-2.5-flash",
    val temperature: Float = 0.7f,
    val hasApiKey: Boolean = false,
    val maskedApiKeyPreview: String = "",

    // Voice & Speech Section
    val voiceEnabled: Boolean = true,
    val voiceProvider: VoiceProviderType = VoiceProviderType.SYSTEM,
    val selectedTtsEngine: String = "",
    val selectedVoiceProfile: MikasaVoiceProfile = MikasaVoiceProfile.SOFT_GIRLFRIEND,
    val selectedVoicePersonalityId: String = "natural_female",
    val emotionAwareVoiceEnabled: Boolean = true,
    val autoVoiceSelectionEnabled: Boolean = true,
    val geminiLiveEnabled: Boolean = false,
    val hasElevenLabsApiKey: Boolean = false,
    val maskedElevenLabsKeyPreview: String = "",
    val elevenLabsVoiceId: String = "",
    val elevenLabsActiveVoiceName: String = "",
    val elevenLabsStability: Float = 0.50f,
    val elevenLabsSimilarity: Float = 0.75f,
    val elevenLabsStyle: Float = 0.25f,
    val speechNormalizerEnabled: Boolean = true,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.AUTO,
    val preferredLanguageTag: String = "en-IN",
    val selectedVoiceId: String = "",
    val voicePackPlaceholder: String = "System Default Voice",
    val speechSpeed: Float = 1.0f,
    val voicePitch: Float = 1.02f,
    val voiceVolume: Float = 1.0f,
    val autoSpeak: Boolean = false,
    val handsFreeMode: Boolean = false,
    val interruptMikasaEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeWordSensitivity: Float = 0.65f,
    val wakePhrase: String = "Hey Mikasa",

    // Phase 4 Device & Command Controls
    val phoneAppControlEnabled: Boolean = true,
    val mediaControlEnabled: Boolean = true,
    val commandConfirmationEnabled: Boolean = true,

    // Appearance Section
    val darkMode: Boolean = false,
    val accentTheme: AccentTheme = AccentTheme.VIOLET_INDIGO,
    val animationsEnabled: Boolean = true,

    // Assistant Section
    val assistantName: String = "Mikasa AI",
    val preferredUserName: String = "Avinash",
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,

    // Memory Section
    val memoryEnabled: Boolean = true
) {
    fun toVoiceSettings(): VoiceSettings = VoiceSettings(
        voiceEnabled = voiceEnabled,
        voiceProvider = voiceProvider,
        selectedTtsEngine = selectedTtsEngine,
        selectedVoiceProfile = selectedVoiceProfile,
        selectedVoicePersonalityId = selectedVoicePersonalityId,
        emotionAwareVoiceEnabled = emotionAwareVoiceEnabled,
        autoVoiceSelectionEnabled = autoVoiceSelectionEnabled,
        geminiLiveEnabled = geminiLiveEnabled,
        language = voiceLanguage,
        preferredLanguageTag = preferredLanguageTag,
        selectedVoiceId = selectedVoiceId,
        elevenLabsVoiceId = elevenLabsVoiceId,
        elevenLabsStability = elevenLabsStability,
        elevenLabsSimilarity = elevenLabsSimilarity,
        elevenLabsStyle = elevenLabsStyle,
        speechNormalizerEnabled = speechNormalizerEnabled,
        speechSpeed = speechSpeed,
        pitch = voicePitch,
        volume = voiceVolume,
        autoSpeak = autoSpeak,
        handsFreeMode = handsFreeMode,
        interruptMikasaEnabled = interruptMikasaEnabled,
        wakeWordEnabled = wakeWordEnabled,
        wakeWordSensitivity = wakeWordSensitivity,
        wakePhrase = wakePhrase
    )
}
