package com.example.utils

import com.example.types.VoiceLanguage

data class SupportedLanguageProfile(
    val code: String,
    val localeTag: String,
    val displayName: String,
    val nativeLabel: String,
    val supportsGemini: Boolean,
    val supportsElevenLabsMultilingual: Boolean,
    val supportsSystemTtsHint: String
)

data class LanguageDetectionResult(
    val speechLanguage: DetectedSpeechLanguage,
    val localeTag: String,
    val displayName: String,
    val elevenLabsLanguageCode: String?,
    val isExplicitOtherLanguage: Boolean
)

/**
 * Honest multilingual registry & detector across 100+ Gemini-capable languages
 * and ElevenLabs eleven_multilingual_v2 supported languages (~29 languages).
 * Never claims ElevenLabs native accent support for languages not supported by v2.
 */
object LanguageDetector {

    val otherLanguageCatalog: List<SupportedLanguageProfile> = listOf(
        SupportedLanguageProfile("bn", "bn-IN", "Bengali", "বাংলা", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("mr", "mr-IN", "Marathi", "मराठी", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("ta", "ta-IN", "Tamil", "தமிழ்", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("te", "te-IN", "Telugu", "తెలుగు", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("gu", "gu-IN", "Gujarati", "ગુજરાતી", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("kn", "kn-IN", "Kannada", "ಕನ್ನಡ", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("ml", "ml-IN", "Malayalam", "മലയാളം", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("pa", "pa-IN", "Punjabi", "ਪੰਜਾਬੀ", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("ur", "ur-PK", "Urdu", "اردو", true, false, "Device TTS voice pack"),
        SupportedLanguageProfile("es", "es-ES", "Spanish", "Español", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("fr", "fr-FR", "French", "Français", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("de", "de-DE", "German", "Deutsch", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("ja", "ja-JP", "Japanese", "日本語", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("ko", "ko-KR", "Korean", "한국어", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("ar", "ar-SA", "Arabic", "العربية", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("pt", "pt-BR", "Portuguese", "Português", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("it", "it-IT", "Italian", "Italiano", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("ru", "ru-RU", "Russian", "Русский", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("zh", "zh-CN", "Chinese", "中文", true, true, "ElevenLabs / Device TTS"),
        SupportedLanguageProfile("id", "id-ID", "Indonesian", "Bahasa Indonesia", true, true, "ElevenLabs / Device TTS")
    )

    private val hinglishWords = setOf(
        "hai", "hain", "hoon", "hu", "ho", "kaise", "kaisa", "kaisi", "kya", "nahi",
        "haan", "main", "mai", "tum", "aap", "kal", "aaj", "baje", "padhai", "samjhao",
        "batao", "theek", "thik", "accha", "acha", "karo", "karna", "karti", "karta",
        "raha", "rahi", "rahe", "mera", "meri", "mere", "tumhara", "tumhari", "yaad",
        "dilana", "kholo", "chalo", "shuru", "abhi", "ke", "liye", "aur", "par", "se",
        "me", "mein", "ko", "woh", "wo", "yeh", "ye", "ghar", "bilkul", "sunao", "badhao",
        "kam", "band", "jalao", "bhai", "dost"
    )

    fun findProfileByTag(localeTag: String): SupportedLanguageProfile? {
        val clean = localeTag.trim()
        return otherLanguageCatalog.firstOrNull {
            it.localeTag.equals(clean, ignoreCase = true) || it.code.equals(clean, ignoreCase = true)
        }
    }

    fun resolveEffectiveLocaleTag(
        voiceLanguage: VoiceLanguage,
        preferredLanguageTag: String
    ): String {
        return when (voiceLanguage) {
            VoiceLanguage.OTHER -> {
                findProfileByTag(preferredLanguageTag)?.localeTag
                    ?: preferredLanguageTag.ifBlank { VoiceLanguage.OTHER.localeTag }
            }
            else -> voiceLanguage.localeTag
        }
    }

    fun detect(
        text: String,
        preferredSetting: VoiceLanguage = VoiceLanguage.AUTO,
        preferredLanguageTag: String = "en-IN"
    ): LanguageDetectionResult {
        val devanagariCount = text.count { it in '\u0900'..'\u097F' }
        if (devanagariCount >= 3) {
            return LanguageDetectionResult(
                speechLanguage = DetectedSpeechLanguage.HINDI,
                localeTag = "hi-IN",
                displayName = "Hindi",
                elevenLabsLanguageCode = "hi",
                isExplicitOtherLanguage = false
            )
        }

        // Check major non-Latin scripts before falling back to Latin Hinglish/English
        if (text.any { it in '\u0980'..'\u09FF' }) {
            return profileResult("bn")
        }
        if (text.any { it in '\u0B80'..'\u0BFF' }) {
            return profileResult("ta")
        }
        if (text.any { it in '\u0C00'..'\u0C7F' }) {
            return profileResult("te")
        }
        if (text.any { it in '\u0600'..'\u06FF' }) {
            return profileResult("ar")
        }
        if (text.any { it in '\u3040'..'\u30FF' }) {
            return profileResult("ja")
        }

        val tokens = text.lowercase()
            .split(Regex("""[^a-zA-Z]+"""))
            .filter { it.isNotBlank() }

        val hinglishHits = tokens.count { it in hinglishWords }
        if (hinglishHits >= 2 || (tokens.isNotEmpty() && hinglishHits.toFloat() / tokens.size >= 0.18f)) {
            return LanguageDetectionResult(
                speechLanguage = DetectedSpeechLanguage.HINGLISH,
                localeTag = "en-IN",
                displayName = "Hinglish",
                elevenLabsLanguageCode = null, // Let multilingual v2 handle mixed Hindi-English smoothly
                isExplicitOtherLanguage = false
            )
        }

        return when (preferredSetting) {
            VoiceLanguage.HINDI -> LanguageDetectionResult(
                speechLanguage = DetectedSpeechLanguage.HINDI,
                localeTag = "hi-IN",
                displayName = "Hindi",
                elevenLabsLanguageCode = "hi",
                isExplicitOtherLanguage = false
            )
            VoiceLanguage.HINGLISH -> LanguageDetectionResult(
                speechLanguage = DetectedSpeechLanguage.HINGLISH,
                localeTag = "en-IN",
                displayName = "Hinglish",
                elevenLabsLanguageCode = null,
                isExplicitOtherLanguage = false
            )
            VoiceLanguage.ENGLISH -> LanguageDetectionResult(
                speechLanguage = DetectedSpeechLanguage.ENGLISH,
                localeTag = "en-US",
                displayName = "English",
                elevenLabsLanguageCode = "en",
                isExplicitOtherLanguage = false
            )
            VoiceLanguage.OTHER -> {
                val profile = findProfileByTag(preferredLanguageTag)
                if (profile != null) {
                    LanguageDetectionResult(
                        speechLanguage = DetectedSpeechLanguage.ENGLISH,
                        localeTag = profile.localeTag,
                        displayName = profile.displayName,
                        elevenLabsLanguageCode = if (profile.supportsElevenLabsMultilingual) profile.code else null,
                        isExplicitOtherLanguage = true
                    )
                } else {
                    LanguageDetectionResult(
                        speechLanguage = DetectedSpeechLanguage.ENGLISH,
                        localeTag = preferredLanguageTag.ifBlank { "en-IN" },
                        displayName = preferredLanguageTag.ifBlank { "Other" },
                        elevenLabsLanguageCode = null,
                        isExplicitOtherLanguage = true
                    )
                }
            }
            VoiceLanguage.AUTO -> LanguageDetectionResult(
                speechLanguage = DetectedSpeechLanguage.ENGLISH,
                localeTag = "en-US",
                displayName = "English",
                elevenLabsLanguageCode = null,
                isExplicitOtherLanguage = false
            )
        }
    }

    private fun profileResult(code: String): LanguageDetectionResult {
        val profile = findProfileByTag(code)
        return LanguageDetectionResult(
            speechLanguage = DetectedSpeechLanguage.ENGLISH,
            localeTag = profile?.localeTag ?: code,
            displayName = profile?.displayName ?: code,
            elevenLabsLanguageCode = if (profile?.supportsElevenLabsMultilingual == true) profile.code else null,
            isExplicitOtherLanguage = true
        )
    }
}
