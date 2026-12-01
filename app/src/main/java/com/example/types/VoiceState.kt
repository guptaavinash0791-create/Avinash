package com.example.types

enum class VoiceSessionState(val statusMessage: String) {
    IDLE("Tap mic to talk"),
    LISTENING("Mikasa is listening…"),
    THINKING("Mikasa is thinking…"),
    SPEAKING("Mikasa is speaking…"),
    INTERRUPTED("Switching to you…"),
    PAUSED("Voice paused"),
    ERROR("Voice input interrupted")
}

enum class MicPermissionState(val label: String) {
    GRANTED("Granted"),
    DENIED("Denied"),
    PROMPT("Ask when used"),
    UNAVAILABLE("Unavailable")
}

data class SystemVoiceProfile(
    val id: String,
    val displayName: String,
    val localeTag: String,
    val isNetworkRequired: Boolean = false
)

data class TtsEngineProfile(
    val packageName: String,
    val label: String,
    val isSystemDefault: Boolean = false
)

data class VoicePersonality(
    val id: String,
    val name: String,
    val description: String,
    val emotion: String,
    val speakingStyle: String,
    val language: String,
    val ttsVoiceName: String,
    val provider: String = "SYSTEM",
    val enabled: Boolean = true,
    val pitch: Float = 1.0f,
    val rate: Float = 1.0f,
    val liveVoiceName: String = "Aoede"
)

object VoicePersonalityRegistry {
    val personalities = listOf(
        VoicePersonality(
            id = "natural_female",
            name = "1. Natural Female Voice",
            description = "Soft, clear, natural, friendly female voice.",
            emotion = "Neutral",
            speakingStyle = "Normal everyday conversation",
            language = "Hindi / English / Hinglish",
            ttsVoiceName = "system_default_female",
            provider = "SYSTEM",
            pitch = 1.02f,
            rate = 0.98f,
            liveVoiceName = "Aoede"
        ),
        VoicePersonality(
            id = "sweet_companion",
            name = "2. Sweet Companion Voice",
            description = "Warm, caring, gentle, pleasant tone.",
            emotion = "Caring",
            speakingStyle = "Friendly and supportive chatting",
            language = "Hindi / English",
            ttsVoiceName = "system_warm_female",
            provider = "SYSTEM",
            pitch = 1.03f,
            rate = 0.96f,
            liveVoiceName = "Kore"
        ),
        VoicePersonality(
            id = "cute_voice",
            name = "3. Cute Voice",
            description = "Playful, cheerful, slightly expressive.",
            emotion = "Playful",
            speakingStyle = "Fun conversational expression",
            language = "Hinglish",
            ttsVoiceName = "system_cute_female",
            provider = "SYSTEM",
            pitch = 1.06f,
            rate = 1.02f,
            liveVoiceName = "Zephyr"
        ),
        VoicePersonality(
            id = "calm_voice",
            name = "4. Calm Voice",
            description = "Peaceful, slow, relaxing, balanced.",
            emotion = "Calm",
            speakingStyle = "Serious or quiet moments",
            language = "Hindi / English",
            ttsVoiceName = "system_calm_female",
            provider = "SYSTEM",
            pitch = 0.97f,
            rate = 0.92f,
            liveVoiceName = "Leda"
        ),
        VoicePersonality(
            id = "emotional_voice",
            name = "5. Emotional Voice",
            description = "Expressive, sensitive, emotionally aware.",
            emotion = "Empathetic",
            speakingStyle = "Matches emotional context",
            language = "Hindi / English",
            ttsVoiceName = "system_emotional_female",
            provider = "SYSTEM",
            pitch = 1.01f,
            rate = 0.97f,
            liveVoiceName = "Aoede"
        ),
        VoicePersonality(
            id = "happy_voice",
            name = "6. Happy Voice",
            description = "Energetic, bright, joyful, enthusiastic.",
            emotion = "Happy",
            speakingStyle = "Sharing good news and cheer",
            language = "Hindi / English",
            ttsVoiceName = "system_happy_female",
            provider = "SYSTEM",
            pitch = 1.05f,
            rate = 1.03f,
            liveVoiceName = "Zephyr"
        ),
        VoicePersonality(
            id = "sad_comforting",
            name = "7. Sad or Comforting Voice",
            description = "Soft, gentle, supportive, reassuring.",
            emotion = "Sad / Comforting",
            speakingStyle = "Reassuring when user is upset",
            language = "Hindi / English",
            ttsVoiceName = "system_comfort_female",
            provider = "SYSTEM",
            pitch = 0.98f,
            rate = 0.94f,
            liveVoiceName = "Kore"
        ),
        VoicePersonality(
            id = "excited_voice",
            name = "8. Excited Voice",
            description = "Lively, enthusiastic, expressive.",
            emotion = "Excited",
            speakingStyle = "Exciting discoveries and achievements",
            language = "Hindi / English",
            ttsVoiceName = "system_excited_female",
            provider = "SYSTEM",
            pitch = 1.08f,
            rate = 1.06f,
            liveVoiceName = "Zephyr"
        ),
        VoicePersonality(
            id = "confident_voice",
            name = "9. Confident Voice",
            description = "Strong, clear, composed, professional.",
            emotion = "Confident",
            speakingStyle = "Explanations and important info",
            language = "English / Hindi",
            ttsVoiceName = "system_confident_female",
            provider = "SYSTEM",
            pitch = 1.00f,
            rate = 1.00f,
            liveVoiceName = "Leda"
        ),
        VoicePersonality(
            id = "intelligent_assistant",
            name = "10. Intelligent Assistant Voice",
            description = "Precise, articulate, sophisticated.",
            emotion = "Curious / Focused",
            speakingStyle = "Technical and educational responses",
            language = "English / Hindi",
            ttsVoiceName = "system_intel_female",
            provider = "SYSTEM",
            pitch = 1.00f,
            rate = 0.99f,
            liveVoiceName = "Aoede"
        ),
        VoicePersonality(
            id = "anime_inspired",
            name = "11. Anime-Inspired Voice",
            description = "Expressive, animated, energetic.",
            emotion = "Playful",
            speakingStyle = "Original anime-inspired personality",
            language = "Hinglish / Japanese / English",
            ttsVoiceName = "system_anime_female",
            provider = "SYSTEM",
            pitch = 1.06f,
            rate = 1.02f,
            liveVoiceName = "Zephyr"
        ),
        VoicePersonality(
            id = "storytelling",
            name = "12. Storytelling Voice",
            description = "Smooth narration, expressive pauses, cinematic.",
            emotion = "Calm",
            speakingStyle = "Stories and vivid descriptions",
            language = "Hindi / English",
            ttsVoiceName = "system_story_female",
            provider = "SYSTEM",
            pitch = 0.99f,
            rate = 0.95f,
            liveVoiceName = "Leda"
        ),
        VoicePersonality(
            id = "whisper_soft",
            name = "13. Whisper-Like Soft Voice",
            description = "Very gentle, quiet-sounding delivery.",
            emotion = "Calm",
            speakingStyle = "Quiet moments and secrets",
            language = "Hindi / English",
            ttsVoiceName = "system_whisper_female",
            provider = "SYSTEM",
            pitch = 0.95f,
            rate = 0.90f,
            liveVoiceName = "Kore"
        ),
        VoicePersonality(
            id = "serious_voice",
            name = "14. Serious Voice",
            description = "Direct, mature, focused, controlled.",
            emotion = "Serious",
            speakingStyle = "Important instructions and safety notes",
            language = "English / Hindi",
            ttsVoiceName = "system_serious_female",
            provider = "SYSTEM",
            pitch = 0.96f,
            rate = 0.96f,
            liveVoiceName = "Leda"
        ),
        VoicePersonality(
            id = "funny_voice",
            name = "15. Funny Voice",
            description = "Playful, humorous, lighthearted.",
            emotion = "Playful",
            speakingStyle = "Jokes and casual light fun",
            language = "Hinglish",
            ttsVoiceName = "system_funny_female",
            provider = "SYSTEM",
            pitch = 1.04f,
            rate = 1.03f,
            liveVoiceName = "Zephyr"
        ),
        VoicePersonality(
            id = "motivational",
            name = "16. Motivational Voice",
            description = "Inspiring, encouraging, energetic.",
            emotion = "Motivational",
            speakingStyle = "Positive encouragement and pep talks",
            language = "Hindi / English",
            ttsVoiceName = "system_moti_female",
            provider = "SYSTEM",
            pitch = 1.03f,
            rate = 1.01f,
            liveVoiceName = "Aoede"
        ),
        VoicePersonality(
            id = "professional",
            name = "17. Professional Voice",
            description = "Formal, polished, business-like.",
            emotion = "Neutral",
            speakingStyle = "Professional business conversations",
            language = "English / Hindi",
            ttsVoiceName = "system_pro_female",
            provider = "SYSTEM",
            pitch = 1.00f,
            rate = 0.98f,
            liveVoiceName = "Leda"
        ),
        VoicePersonality(
            id = "casual_friend",
            name = "18. Casual Friend Voice",
            description = "Relaxed, natural, conversational.",
            emotion = "Happy",
            speakingStyle = "Everyday casual chatting",
            language = "Hinglish / Hindi / English",
            ttsVoiceName = "system_friend_female",
            provider = "SYSTEM",
            pitch = 1.02f,
            rate = 1.00f,
            liveVoiceName = "Aoede"
        ),
        VoicePersonality(
            id = "premium_cinematic",
            name = "19. Premium Cinematic Voice",
            description = "Deeply expressive, smooth, immersive narration.",
            emotion = "Excited",
            speakingStyle = "Cinematic responses and dramatic stories",
            language = "English / Hindi",
            ttsVoiceName = "system_cine_female",
            provider = "SYSTEM",
            pitch = 0.97f,
            rate = 0.93f,
            liveVoiceName = "Leda"
        ),
        VoicePersonality(
            id = "custom_user",
            name = "20. Custom User Voice",
            description = "Custom preferred voice configured via settings.",
            emotion = "Neutral",
            speakingStyle = "User defined custom style",
            language = "Auto Detect",
            ttsVoiceName = "system_custom_voice",
            provider = "SYSTEM",
            pitch = 1.00f,
            rate = 1.00f,
            liveVoiceName = "Aoede"
        )
    )

    fun getById(id: String): VoicePersonality {
        return personalities.firstOrNull { it.id == id } ?: personalities.first()
    }
}

enum class MikasaVoiceProfile(
    val title: String,
    val subtitle: String,
    val pitch: Float,
    val rate: Float,
    val liveVoiceName: String
) {
    SOFT_GIRLFRIEND(
        title = "Soft & Cute",
        subtitle = "Soft + warm + natural conversational voice",
        pitch = 1.02f,
        rate = 0.98f,
        liveVoiceName = "Aoede"
    ),
    WARM_MATURE(
        title = "Warm & Calm",
        subtitle = "Warm + calm + mature",
        pitch = 0.98f,
        rate = 0.95f,
        liveVoiceName = "Kore"
    ),
    CUTE_ENERGETIC(
        title = "Cute & Energetic",
        subtitle = "Bright + energetic + friendly",
        pitch = 1.04f,
        rate = 1.03f,
        liveVoiceName = "Zephyr"
    ),
    SMOOTH_ELEGANT(
        title = "Smooth & Elegant",
        subtitle = "Smooth + confident + clear",
        pitch = 1.00f,
        rate = 0.97f,
        liveVoiceName = "Leda"
    ),
    NATURAL_ANIME(
        title = "Expressive & Natural",
        subtitle = "Natural + expressive + anime-inspired",
        pitch = 1.03f,
        rate = 1.00f,
        liveVoiceName = "Aoede"
    )
}

enum class GeminiLiveStatus(val label: String) {
    IDLE("Off"),
    CONNECTING("Connecting Live…"),
    CONNECTED("Gemini Live Ready"),
    LISTENING("Live Listening…"),
    SPEAKING("Live Speaking…"),
    ERROR("Fallback to On-Device Voice")
}

enum class WakeWordSensitivityLevel(
    val label: String,
    val score: Float,
    val minSimilarity: Float
) {
    LOW("Low", 0.35f, 0.85f),
    MEDIUM("Medium", 0.65f, 0.70f),
    HIGH("High", 0.90f, 0.55f);

    companion object {
        fun fromScore(value: Float): WakeWordSensitivityLevel {
            return when {
                value <= 0.45f -> LOW
                value >= 0.80f -> HIGH
                else -> MEDIUM
            }
        }
    }
}

enum class WakeWordStatus(val label: String) {
    NOT_CONFIGURED("Inactive"),
    UNSUPPORTED_BACKGROUND("Android Native Service Required"),
    READY("Ready"),
    LISTENING("Listening for \"Hey Mikasa\""),
    TRIGGERED("Wake Word Triggered"),
    PAUSED_SCREEN_LOCKED("Paused (Screen Locked / OEM Restriction)"),
    MIC_PERMISSION_DENIED("Mic Permission Required"),
    BATTERY_RESTRICTED("Active (Battery Optimization Warning)")
}

enum class WakeMicState(val label: String) {
    IDLE("Idle"),
    WAKE_WORD_LISTENING("Listening for \"Hey Mikasa\""),
    WAKE_WORD_DETECTED("Hey Mikasa detected"),
    COMMAND_LISTENING("Listening for your command…"),
    PROCESSING("Thinking…"),
    SPEAKING("Speaking…")
}

data class VoiceRuntimeState(
    val sessionState: VoiceSessionState = VoiceSessionState.IDLE,
    val partialTranscript: String = "",
    val audioAmplitude: Float = 0f,
    val isAudioOutputReactive: Boolean = false,
    val activeTurnId: Long = 0L,
    val bargeInEnabled: Boolean = true,
    val micPermission: MicPermissionState = MicPermissionState.PROMPT,
    val availableVoices: List<SystemVoiceProfile> = emptyList(),
    val availableEngines: List<TtsEngineProfile> = emptyList(),
    val activeEnginePackage: String = "",
    val activeEngineLabel: String = "System Default Engine",
    val selectedVoiceProfile: MikasaVoiceProfile = MikasaVoiceProfile.SOFT_GIRLFRIEND,
    val isTtsAvailable: Boolean = true,
    val isSpeechRecognitionAvailable: Boolean = true,
    val canResumeSpeech: Boolean = false,
    val errorMessage: String? = null,
    val wakeWordStatus: WakeWordStatus = WakeWordStatus.NOT_CONFIGURED,
    val wakeMicState: WakeMicState = WakeMicState.IDLE,
    val activeProvider: VoiceProviderType = VoiceProviderType.SYSTEM,
    val fallbackNotice: String? = null,
    val testVoiceStatus: TestVoiceStatus = TestVoiceStatus.IDLE,
    val testVoiceMessage: String = "",
    val activeTtsVoiceName: String = "System Default",
    val activeTtsLocaleTag: String = "en-IN",
    val activeTtsStatusMessage: String = "System Voice Ready",
    val geminiLiveStatus: GeminiLiveStatus = GeminiLiveStatus.IDLE,
    val geminiLiveDetail: String = "",
    val isWakeWordActive: Boolean = false,
    val wakeWordDetailMessage: String = "Wake word is off. Turn ON to listen for \"Hey Mikasa\".",
    val isProcessing: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = true
)
