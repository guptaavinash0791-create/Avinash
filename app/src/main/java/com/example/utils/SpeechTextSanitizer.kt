package com.example.utils

import com.example.types.VoiceLanguage

enum class DetectedSpeechLanguage {
    HINDI,
    HINGLISH,
    ENGLISH
}

/**
 * Compatibility facade delegating speech cleanup, pronunciation normalization,
 * and language detection to SpeechTextNormalizer and LanguageDetector.
 */
object SpeechTextSanitizer {

    fun sanitizeForSpeech(
        rawText: String,
        applyPronunciationNormalization: Boolean = true
    ): String {
        return SpeechTextNormalizer.normalizeForSpeech(
            rawText = rawText,
            applyPronunciationAndPauseRules = applyPronunciationNormalization
        )
    }

    fun detectLanguage(
        text: String,
        preferredSetting: VoiceLanguage = VoiceLanguage.AUTO,
        preferredLanguageTag: String = "en-IN"
    ): DetectedSpeechLanguage {
        return LanguageDetector.detect(
            text = text,
            preferredSetting = preferredSetting,
            preferredLanguageTag = preferredLanguageTag
        ).speechLanguage
    }

    fun splitIntoSpeakableSentences(cleanedText: String): List<String> {
        return SpeechTextNormalizer.splitIntoSpeakableSentences(cleanedText)
    }
}
