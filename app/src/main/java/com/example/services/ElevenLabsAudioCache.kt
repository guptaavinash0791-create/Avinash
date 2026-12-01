package com.example.services

import android.content.Context
import com.example.types.VoiceSettings
import com.example.utils.Helpers
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Short-term local audio cache for repeated identical ElevenLabs responses.
 * Automatically purges expired/oldest files and never stores sensitive content.
 */
class ElevenLabsAudioCache(
    context: Context,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val cacheDir: File = File(context.cacheDir, "elevenlabs_audio_cache")
) {
    init {
        cacheDir.mkdirs()
    }

    fun buildCacheKey(
        sanitizedText: String,
        voiceId: String,
        modelId: String,
        voiceSettings: VoiceSettings
    ): String {
        val raw = buildString {
            append(sanitizedText.trim())
            append('|')
            append(voiceId.trim())
            append('|')
            append(modelId.trim())
            append('|')
            append(String.format(Locale.US, "%.2f", voiceSettings.elevenLabsStability))
            append('|')
            append(String.format(Locale.US, "%.2f", voiceSettings.elevenLabsSimilarity))
            append('|')
            append(String.format(Locale.US, "%.2f", voiceSettings.elevenLabsStyle))
            append('|')
            append(String.format(Locale.US, "%.2f", voiceSettings.speechSpeed))
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun getCachedAudioFile(
        rawText: String,
        sanitizedText: String,
        voiceId: String,
        modelId: String,
        voiceSettings: VoiceSettings
    ): File? {
        if (Helpers.containsSensitiveData(rawText) || Helpers.containsSensitiveData(sanitizedText)) {
            return null
        }
        pruneExpired()
        val key = buildCacheKey(sanitizedText, voiceId, modelId, voiceSettings)
        val file = File(cacheDir, "$key.mp3")
        return if (file.exists() && file.length() > 0L) {
            file.setLastModified(System.currentTimeMillis())
            file
        } else {
            null
        }
    }

    fun putCachedAudio(
        rawText: String,
        sanitizedText: String,
        voiceId: String,
        modelId: String,
        voiceSettings: VoiceSettings,
        audioBytes: ByteArray
    ): File? {
        if (audioBytes.isEmpty() ||
            Helpers.containsSensitiveData(rawText) ||
            Helpers.containsSensitiveData(sanitizedText)
        ) {
            return null
        }
        return try {
            pruneExpired()
            enforceMaxEntries()
            val key = buildCacheKey(sanitizedText, voiceId, modelId, voiceSettings)
            val file = File(cacheDir, "$key.mp3")
            file.writeBytes(audioBytes)
            file
        } catch (_: Exception) {
            null
        }
    }

    fun createTransientTempFile(audioBytes: ByteArray): File {
        val temp = File.createTempFile("mikasa_tts_", ".mp3", cacheDir)
        temp.writeBytes(audioBytes)
        return temp
    }

    fun pruneExpired(nowMillis: Long = System.currentTimeMillis()) {
        val files = cacheDir.listFiles() ?: return
        files.forEach { file ->
            if (nowMillis - file.lastModified() > ttlMillis) {
                file.delete()
            }
        }
    }

    fun clearAll() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    fun cachedCount(): Int {
        pruneExpired()
        return cacheDir.listFiles()?.count { it.name.endsWith(".mp3") } ?: 0
    }

    private fun enforceMaxEntries() {
        val files = cacheDir.listFiles()
            ?.filter { it.name.endsWith(".mp3") }
            ?.sortedBy { it.lastModified() }
            ?: return
        val overflow = files.size - (maxEntries - 1)
        if (overflow > 0) {
            files.take(overflow).forEach { it.delete() }
        }
    }

    companion object {
        private const val DEFAULT_TTL_MILLIS = 30 * 60 * 1000L // 30 minutes
        private const val DEFAULT_MAX_ENTRIES = 20
    }
}
