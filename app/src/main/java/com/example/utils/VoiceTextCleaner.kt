package com.example.utils

/**
 * Compatibility facade delegating speech cleanup and sentence splitting to SpeechTextSanitizer.
 */
object VoiceTextCleaner {
    fun cleanForSpeech(rawText: String): String = SpeechTextSanitizer.sanitizeForSpeech(rawText)

    fun splitIntoSpeakableSentences(cleanedText: String): List<String> =
        SpeechTextSanitizer.splitIntoSpeakableSentences(cleanedText)
}
