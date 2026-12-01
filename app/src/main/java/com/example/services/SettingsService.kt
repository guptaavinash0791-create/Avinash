package com.example.services

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.types.AIProviderType
import com.example.types.AccentTheme
import com.example.types.AppSettings
import com.example.types.MikasaVoiceProfile
import com.example.types.ResponseStyle
import com.example.types.VoiceLanguage
import com.example.types.VoiceProviderType
import com.example.utils.Helpers
import com.example.utils.SecureKeyCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.mikasaSettingsDataStore by preferencesDataStore(name = "mikasa_settings_v1")

class SettingsService(
    private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        scope.launch {
            context.mikasaSettingsDataStore.data
                .map { prefs ->
                    val encryptedKey = prefs[KEY_GEMINI_API_KEY_ENC].orEmpty()
                    val decryptedKey = GeminiKeyManager.sanitizeApiKey(SecureKeyCipher.decrypt(encryptedKey))
                    val resolved = GeminiKeyManager.resolveApiKey(savedUserKey = decryptedKey)

                    val encryptedElevenKey = prefs[KEY_ELEVENLABS_API_KEY_ENC].orEmpty()
                    val decryptedElevenKey = Helpers.sanitizeKeyForMasking(SecureKeyCipher.decrypt(encryptedElevenKey))

                    AppSettings(
                        aiProvider = enumOrDefault(prefs[KEY_AI_PROVIDER], AIProviderType.GEMINI),
                        modelId = prefs[KEY_MODEL_ID] ?: "gemini-2.5-flash",
                        temperature = prefs[KEY_TEMPERATURE] ?: 0.7f,
                        hasApiKey = resolved.key.isNotBlank(),
                        maskedApiKeyPreview = resolved.maskedPreview,
                        voiceEnabled = prefs[KEY_VOICE_ENABLED] ?: true,
                        voiceProvider = VoiceProviderType.SYSTEM,
                        selectedTtsEngine = prefs[KEY_SELECTED_TTS_ENGINE] ?: "",
                        selectedVoiceProfile = enumOrDefault(prefs[KEY_SELECTED_VOICE_PROFILE], MikasaVoiceProfile.SOFT_GIRLFRIEND),
                        selectedVoicePersonalityId = prefs[KEY_SELECTED_VOICE_PERSONALITY_ID] ?: "natural_female",
                        emotionAwareVoiceEnabled = prefs[KEY_EMOTION_AWARE_VOICE_ENABLED] ?: true,
                        autoVoiceSelectionEnabled = prefs[KEY_AUTO_VOICE_SELECTION_ENABLED] ?: true,
                        geminiLiveEnabled = prefs[KEY_GEMINI_LIVE_ENABLED] ?: false,
                        hasElevenLabsApiKey = decryptedElevenKey.isNotBlank(),
                        maskedElevenLabsKeyPreview = Helpers.maskTailOnly(decryptedElevenKey),
                        elevenLabsVoiceId = prefs[KEY_ELEVENLABS_VOICE_ID] ?: "",
                        elevenLabsActiveVoiceName = prefs[KEY_ELEVENLABS_ACTIVE_VOICE_NAME] ?: "",
                        elevenLabsStability = prefs[KEY_ELEVENLABS_STABILITY] ?: 0.50f,
                        elevenLabsSimilarity = prefs[KEY_ELEVENLABS_SIMILARITY] ?: 0.75f,
                        elevenLabsStyle = prefs[KEY_ELEVENLABS_STYLE] ?: 0.25f,
                        speechNormalizerEnabled = prefs[KEY_SPEECH_NORMALIZER_ENABLED] ?: true,
                        voiceLanguage = enumOrDefault(prefs[KEY_VOICE_LANG], VoiceLanguage.AUTO),
                        preferredLanguageTag = prefs[KEY_PREFERRED_LANG_TAG] ?: "en-IN",
                        selectedVoiceId = prefs[KEY_SELECTED_VOICE_ID] ?: "",
                        speechSpeed = prefs[KEY_SPEECH_SPEED] ?: 1.0f,
                        voicePitch = prefs[KEY_VOICE_PITCH] ?: 1.02f,
                        voiceVolume = prefs[KEY_VOICE_VOLUME] ?: 1.0f,
                        autoSpeak = prefs[KEY_AUTO_SPEAK] ?: false,
                        handsFreeMode = prefs[KEY_HANDS_FREE_MODE] ?: false,
                        interruptMikasaEnabled = prefs[KEY_INTERRUPT_MIKASA_ENABLED] ?: true,
                        wakeWordEnabled = prefs[KEY_WAKE_WORD_ENABLED] ?: false,
                        wakeWordSensitivity = prefs[KEY_WAKE_WORD_SENSITIVITY] ?: 0.65f,
                        wakePhrase = prefs[KEY_WAKE_PHRASE] ?: "Hey Mikasa",
                        phoneAppControlEnabled = prefs[KEY_PHONE_APP_CONTROL_ENABLED] ?: true,
                        mediaControlEnabled = prefs[KEY_MEDIA_CONTROL_ENABLED] ?: true,
                        commandConfirmationEnabled = prefs[KEY_COMMAND_CONFIRMATION_ENABLED] ?: true,
                        darkMode = prefs[KEY_DARK_MODE] ?: false,
                        accentTheme = enumOrDefault(prefs[KEY_ACCENT_THEME], AccentTheme.VIOLET_INDIGO),
                        animationsEnabled = prefs[KEY_ANIMATIONS_ENABLED] ?: true,
                        assistantName = prefs[KEY_ASSISTANT_NAME] ?: "Mikasa AI",
                        preferredUserName = prefs[KEY_USER_NAME] ?: "Avinash",
                        responseStyle = enumOrDefault(prefs[KEY_RESPONSE_STYLE], ResponseStyle.BALANCED),
                        memoryEnabled = prefs[KEY_MEMORY_ENABLED] ?: true
                    )
                }
                .collect { loaded ->
                    _settings.value = loaded
                }
        }
    }

    suspend fun saveGeminiApiKey(rawKey: String) {
        val sanitized = GeminiKeyManager.sanitizeApiKey(rawKey)
        val encrypted = if (sanitized.isNotEmpty()) SecureKeyCipher.encrypt(sanitized) else ""
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_GEMINI_API_KEY_ENC] = encrypted
        }
    }

    suspend fun clearGeminiApiKey() {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs.remove(KEY_GEMINI_API_KEY_ENC)
        }
    }

    suspend fun getDecryptedGeminiApiKey(): String = resolveActiveApiKey().key

    suspend fun resolveActiveApiKey(): ResolvedApiKey {
        val prefs = context.mikasaSettingsDataStore.data.first()
        val encrypted = prefs[KEY_GEMINI_API_KEY_ENC].orEmpty()
        val userKey = SecureKeyCipher.decrypt(encrypted)
        return GeminiKeyManager.resolveApiKey(savedUserKey = userKey)
    }

    // ElevenLabs Encrypted Key & Settings
    suspend fun saveElevenLabsApiKey(rawKey: String) {
        val sanitized = Helpers.sanitizeKeyForMasking(rawKey)
        val encrypted = if (sanitized.isNotEmpty()) SecureKeyCipher.encrypt(sanitized) else ""
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ELEVENLABS_API_KEY_ENC] = encrypted
        }
    }

    suspend fun clearElevenLabsApiKey() {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs.remove(KEY_ELEVENLABS_API_KEY_ENC)
        }
    }

    suspend fun getDecryptedElevenLabsApiKey(): String {
        val prefs = context.mikasaSettingsDataStore.data.first()
        val encrypted = prefs[KEY_ELEVENLABS_API_KEY_ENC].orEmpty()
        return Helpers.sanitizeKeyForMasking(SecureKeyCipher.decrypt(encrypted))
    }

    suspend fun updateVoiceProvider(provider: VoiceProviderType) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_VOICE_PROVIDER] = provider.name
        }
    }

    suspend fun updateElevenLabsVoiceId(voiceId: String, voiceName: String = "") {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ELEVENLABS_VOICE_ID] = voiceId.trim()
            if (voiceName.isNotBlank()) {
                prefs[KEY_ELEVENLABS_ACTIVE_VOICE_NAME] = voiceName.trim()
            } else if (voiceId.isBlank()) {
                prefs.remove(KEY_ELEVENLABS_ACTIVE_VOICE_NAME)
            }
        }
    }

    suspend fun updateElevenLabsStability(value: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ELEVENLABS_STABILITY] = value.coerceIn(0.0f, 1.0f)
        }
    }

    suspend fun updateElevenLabsSimilarity(value: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ELEVENLABS_SIMILARITY] = value.coerceIn(0.0f, 1.0f)
        }
    }

    suspend fun updateElevenLabsStyle(value: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ELEVENLABS_STYLE] = value.coerceIn(0.0f, 1.0f)
        }
    }

    suspend fun updateModel(modelId: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_MODEL_ID] = modelId.trim().ifBlank { "gemini-2.5-flash" }
        }
    }

    suspend fun updateTemperature(temperature: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_TEMPERATURE] = temperature.coerceIn(0.0f, 1.0f)
        }
    }

    suspend fun updateVoiceEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_VOICE_ENABLED] = enabled
        }
    }

    suspend fun updateVoiceLanguage(language: VoiceLanguage) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_VOICE_LANG] = language.name
        }
    }

    suspend fun updateSelectedVoiceId(voiceId: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_SELECTED_VOICE_ID] = voiceId.trim()
        }
    }

    suspend fun updateSelectedTtsEngine(enginePackage: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_SELECTED_TTS_ENGINE] = enginePackage.trim()
        }
    }

    suspend fun updateSelectedVoiceProfile(profile: MikasaVoiceProfile, applyRecommendedTuning: Boolean = true) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_SELECTED_VOICE_PROFILE] = profile.name
            if (applyRecommendedTuning) {
                prefs[KEY_VOICE_PITCH] = profile.pitch
                prefs[KEY_SPEECH_SPEED] = profile.rate
            }
        }
    }

    suspend fun updateVoicePersonalityId(id: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_SELECTED_VOICE_PERSONALITY_ID] = id.trim().ifBlank { "natural_female" }
        }
    }

    suspend fun updateEmotionAwareVoice(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_EMOTION_AWARE_VOICE_ENABLED] = enabled
        }
    }

    suspend fun updateAutoVoiceSelection(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_AUTO_VOICE_SELECTION_ENABLED] = enabled
        }
    }

    suspend fun resetVoiceSettings() {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_SELECTED_VOICE_PERSONALITY_ID] = "natural_female"
            prefs[KEY_EMOTION_AWARE_VOICE_ENABLED] = true
            prefs[KEY_AUTO_VOICE_SELECTION_ENABLED] = true
            prefs[KEY_SPEECH_SPEED] = 1.0f
            prefs[KEY_VOICE_PITCH] = 1.02f
            prefs[KEY_VOICE_VOLUME] = 1.0f
            prefs[KEY_SPEECH_NORMALIZER_ENABLED] = true
            prefs[KEY_SELECTED_VOICE_PROFILE] = MikasaVoiceProfile.SOFT_GIRLFRIEND.name
        }
    }

    suspend fun updateGeminiLiveEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_GEMINI_LIVE_ENABLED] = enabled
        }
    }

    suspend fun updateSpeechSpeed(speed: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_SPEECH_SPEED] = speed.coerceIn(0.7f, 1.6f)
        }
    }

    suspend fun updateVoicePitch(pitch: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_VOICE_PITCH] = pitch.coerceIn(0.6f, 1.4f)
        }
    }

    suspend fun updateVoiceVolume(volume: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_VOICE_VOLUME] = volume.coerceIn(0.0f, 1.0f)
        }
    }

    suspend fun updateAutoSpeak(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_AUTO_SPEAK] = enabled
        }
    }

    suspend fun updateHandsFreeMode(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_HANDS_FREE_MODE] = enabled
        }
    }

    suspend fun updateInterruptMikasaEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_INTERRUPT_MIKASA_ENABLED] = enabled
        }
    }

    suspend fun updateSpeechNormalizerEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_SPEECH_NORMALIZER_ENABLED] = enabled
        }
    }

    suspend fun updatePreferredLanguageTag(tag: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_PREFERRED_LANG_TAG] = tag.trim().ifBlank { "en-IN" }
        }
    }

    suspend fun updateWakeWordEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_WAKE_WORD_ENABLED] = enabled
        }
    }

    suspend fun updateWakeWordSensitivity(sensitivity: Float) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_WAKE_WORD_SENSITIVITY] = sensitivity.coerceIn(0.2f, 1.0f)
        }
    }

    suspend fun updatePhoneAppControlEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_PHONE_APP_CONTROL_ENABLED] = enabled
        }
    }

    suspend fun updateMediaControlEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_MEDIA_CONTROL_ENABLED] = enabled
        }
    }

    suspend fun updateCommandConfirmationEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_COMMAND_CONFIRMATION_ENABLED] = enabled
        }
    }

    suspend fun updateWakePhrase(phrase: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_WAKE_PHRASE] = phrase.trim().ifBlank { "Hey Mikasa" }
        }
    }

    suspend fun updateDarkMode(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = enabled
        }
    }

    suspend fun updateAccentTheme(theme: AccentTheme) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ACCENT_THEME] = theme.name
        }
    }

    suspend fun updateAnimationsEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ANIMATIONS_ENABLED] = enabled
        }
    }

    suspend fun updateAssistantName(name: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_ASSISTANT_NAME] = name.trim().ifBlank { "Mikasa AI" }
        }
    }

    suspend fun updatePreferredUserName(name: String) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_USER_NAME] = name.trim().ifBlank { "Avinash" }
        }
    }

    suspend fun updateResponseStyle(style: ResponseStyle) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_RESPONSE_STYLE] = style.name
        }
    }

    suspend fun updateMemoryEnabled(enabled: Boolean) {
        context.mikasaSettingsDataStore.edit { prefs ->
            prefs[KEY_MEMORY_ENABLED] = enabled
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    companion object {
        private val KEY_AI_PROVIDER = stringPreferencesKey("ai_provider")
        private val KEY_MODEL_ID = stringPreferencesKey("model_id")
        private val KEY_TEMPERATURE = floatPreferencesKey("temperature")
        private val KEY_GEMINI_API_KEY_ENC = stringPreferencesKey("gemini_api_key_enc")

        private val KEY_VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        private val KEY_VOICE_PROVIDER = stringPreferencesKey("voice_provider")
        private val KEY_SELECTED_TTS_ENGINE = stringPreferencesKey("selected_tts_engine")
        private val KEY_SELECTED_VOICE_PROFILE = stringPreferencesKey("selected_voice_profile")
        private val KEY_SELECTED_VOICE_PERSONALITY_ID = stringPreferencesKey("selected_voice_personality_id")
        private val KEY_EMOTION_AWARE_VOICE_ENABLED = booleanPreferencesKey("emotion_aware_voice_enabled")
        private val KEY_AUTO_VOICE_SELECTION_ENABLED = booleanPreferencesKey("auto_voice_selection_enabled")
        private val KEY_GEMINI_LIVE_ENABLED = booleanPreferencesKey("gemini_live_enabled")
        private val KEY_ELEVENLABS_API_KEY_ENC = stringPreferencesKey("elevenlabs_api_key_enc")
        private val KEY_ELEVENLABS_VOICE_ID = stringPreferencesKey("elevenlabs_voice_id")
        private val KEY_ELEVENLABS_ACTIVE_VOICE_NAME = stringPreferencesKey("elevenlabs_active_voice_name")
        private val KEY_ELEVENLABS_STABILITY = floatPreferencesKey("elevenlabs_stability")
        private val KEY_ELEVENLABS_SIMILARITY = floatPreferencesKey("elevenlabs_similarity")
        private val KEY_ELEVENLABS_STYLE = floatPreferencesKey("elevenlabs_style")
        private val KEY_VOICE_LANG = stringPreferencesKey("voice_language")
        private val KEY_SELECTED_VOICE_ID = stringPreferencesKey("selected_voice_id")
        private val KEY_SPEECH_SPEED = floatPreferencesKey("speech_speed")
        private val KEY_VOICE_PITCH = floatPreferencesKey("voice_pitch")
        private val KEY_VOICE_VOLUME = floatPreferencesKey("voice_volume")
        private val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        private val KEY_HANDS_FREE_MODE = booleanPreferencesKey("hands_free_mode")
        private val KEY_INTERRUPT_MIKASA_ENABLED = booleanPreferencesKey("interrupt_mikasa_enabled")
        private val KEY_WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        private val KEY_WAKE_WORD_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        private val KEY_WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        private val KEY_SPEECH_NORMALIZER_ENABLED = booleanPreferencesKey("speech_normalizer_enabled")
        private val KEY_PREFERRED_LANG_TAG = stringPreferencesKey("preferred_lang_tag")
        private val KEY_PHONE_APP_CONTROL_ENABLED = booleanPreferencesKey("phone_app_control_enabled")
        private val KEY_MEDIA_CONTROL_ENABLED = booleanPreferencesKey("media_control_enabled")
        private val KEY_COMMAND_CONFIRMATION_ENABLED = booleanPreferencesKey("command_confirmation_enabled")

        private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
        private val KEY_ACCENT_THEME = stringPreferencesKey("accent_theme")
        private val KEY_ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")

        private val KEY_ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        private val KEY_USER_NAME = stringPreferencesKey("preferred_user_name")
        private val KEY_RESPONSE_STYLE = stringPreferencesKey("response_style")

        private val KEY_MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
    }
}
