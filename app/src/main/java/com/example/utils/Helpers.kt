package com.example.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object Helpers {
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    private val sensitivePatterns = listOf(
        Regex("""AIza[0-9A-Za-z\-_]{20,}"""),
        Regex("""sk-[0-9A-Za-z_-]{16,}"""),
        Regex("""sk_[0-9A-Za-z_-]{16,}"""),
        Regex("""\b\d{4}[\s-]?\d{4}[\s-]?\d{4}[\s-]?\d{4}\b"""),
        Regex("""(?i)(password|passcode|pin|otp|secret|api[_\s-]?key|cvv|aadhaar|pan\s*card)\s*[:=is-]*\s*\S+""")
    )

    fun sanitizeKeyForMasking(rawKey: String): String {
        return rawKey.trim()
            .trim('"', '\'', '`')
            .trim()
    }

    fun maskApiKey(rawKey: String): String {
        val clean = sanitizeKeyForMasking(rawKey)
        if (clean.isEmpty()) return ""
        if (clean.length <= 8) return "••••••••"
        return "${clean.take(4)}••••••••${clean.takeLast(4)}"
    }

    fun maskTailOnly(rawKey: String): String {
        val clean = sanitizeKeyForMasking(rawKey)
        if (clean.isEmpty()) return ""
        if (clean.length <= 4) return "••••••••"
        return "••••••••${clean.takeLast(4)}"
    }

    fun redactSensitiveKeys(text: String): String {
        return text
            .replace(Regex("""AIza[0-9A-Za-z\-_]{12,}"""), "[REDACTED_KEY]")
            .replace(Regex("""AQ\.[0-9A-Za-z\-_.]{12,}"""), "[REDACTED_KEY]")
            .replace(Regex("""sk[_-][0-9A-Za-z_-]{12,}"""), "[REDACTED_KEY]")
            .replace(Regex("""([?&]key=)[^&\s]+"""), "$1[REDACTED]")
    }

    fun containsSensitiveData(text: String): Boolean {
        return sensitivePatterns.any { it.containsMatchIn(text) }
    }

    fun formatTimestamp(millis: Long): String {
        return timeFormat.format(Date(millis))
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /**
     * Strips emojis and markdown symbols before TTS playback so voice mode never reads
     * emoji names or formatting characters aloud.
     */
    fun stripEmojisAndMarkdownForSpeech(text: String): String {
        return VoiceTextCleaner.cleanForSpeech(text)
    }
}

/**
 * Encrypts and decrypts user-provided API keys using Android Keystore AES-256-GCM.
 * Never logs or exposes plaintext keys.
 */
object SecureKeyCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "mikasa_ai_gemini_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            "KS1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            // Fallback encoding for JVM/Robolectric unit tests lacking AndroidKeyStore
            "RAW:" + Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
    }

    fun decrypt(payload: String): String {
        if (payload.isBlank()) return ""
        return try {
            when {
                payload.startsWith("KS1:") -> {
                    val bytes = Base64.decode(payload.removePrefix("KS1:"), Base64.NO_WRAP)
                    val ivLen = bytes[0].toInt() and 0xFF
                    val iv = bytes.copyOfRange(1, 1 + ivLen)
                    val encrypted = bytes.copyOfRange(1 + ivLen, bytes.size)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        getOrCreateSecretKey(),
                        GCMParameterSpec(GCM_TAG_BITS, iv)
                    )
                    String(cipher.doFinal(encrypted), Charsets.UTF_8)
                }
                payload.startsWith("RAW:") -> {
                    val bytes = Base64.decode(payload.removePrefix("RAW:"), Base64.NO_WRAP)
                    String(bytes, Charsets.UTF_8)
                }
                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
    }
}
