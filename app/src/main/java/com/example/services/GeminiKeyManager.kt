package com.example.services

import com.example.types.GeminiKeySource
import com.example.utils.Helpers

data class KeyFormatValidation(
    val sanitizedKey: String,
    val isValid: Boolean,
    val reason: String? = null
)

data class ResolvedApiKey(
    val key: String,
    val source: GeminiKeySource,
    val maskedPreview: String,
    val envOverrideIgnored: Boolean
)

/**
 * Sanitizes, validates format, and resolves Gemini API key priority.
 * Priority: User Settings (encrypted local storage) > GEMINI_API_KEY > GOOGLE_API_KEY.
 * User-saved key is never silently overridden by stale environment variables.
 */
object GeminiKeyManager {

    private val PLACEHOLDER_KEYS = setOf(
        "MY_GEMINI_API_KEY",
        "YOUR_API_KEY",
        "YOUR_GEMINI_API_KEY",
        "API_KEY_HERE",
        "REPLACE_ME"
    )

    fun sanitizeApiKey(rawKey: String): String {
        var cleaned = rawKey.trim()
        while (cleaned.length >= 2 &&
            ((cleaned.startsWith("\"") && cleaned.endsWith("\"")) ||
                (cleaned.startsWith("'") && cleaned.endsWith("'")) ||
                (cleaned.startsWith("`") && cleaned.endsWith("`")))
        ) {
            cleaned = cleaned.substring(1, cleaned.length - 1).trim()
        }
        return cleaned
    }

    fun validateKeyFormat(rawKey: String): KeyFormatValidation {
        val sanitized = sanitizeApiKey(rawKey)
        if (sanitized.isEmpty()) {
            return KeyFormatValidation("", isValid = false, reason = "API key empty hai.")
        }
        if (sanitized in PLACEHOLDER_KEYS) {
            return KeyFormatValidation("", isValid = false, reason = "Placeholder key allowed nahi hai.")
        }
        if (sanitized.any { it.isWhitespace() || it.isISOControl() }) {
            return KeyFormatValidation(
                sanitizedKey = sanitized,
                isValid = false,
                reason = "API key me whitespace ya invalid characters nahi hone chahiye."
            )
        }
        if (sanitized.length < 16) {
            return KeyFormatValidation(
                sanitizedKey = sanitized,
                isValid = false,
                reason = "API key format incomplete lag raha hai."
            )
        }
        return KeyFormatValidation(sanitizedKey = sanitized, isValid = true)
    }

    fun resolveApiKey(
        savedUserKey: String,
        envProvider: (String) -> String? = { name -> runCatching { System.getenv(name) }.getOrNull() }
    ): ResolvedApiKey {
        val userClean = sanitizeApiKey(savedUserKey)
        val envGemini = sanitizeApiKey(envProvider("GEMINI_API_KEY").orEmpty())
            .takeIf { it.isNotEmpty() && it !in PLACEHOLDER_KEYS }
            .orEmpty()
        val envGoogle = sanitizeApiKey(envProvider("GOOGLE_API_KEY").orEmpty())
            .takeIf { it.isNotEmpty() && it !in PLACEHOLDER_KEYS }
            .orEmpty()

        return when {
            userClean.isNotEmpty() -> {
                ResolvedApiKey(
                    key = userClean,
                    source = GeminiKeySource.USER_SETTINGS,
                    maskedPreview = Helpers.maskApiKey(userClean),
                    envOverrideIgnored = envGemini.isNotEmpty() || envGoogle.isNotEmpty()
                )
            }
            envGemini.isNotEmpty() -> {
                ResolvedApiKey(
                    key = envGemini,
                    source = GeminiKeySource.ENV_GEMINI_API_KEY,
                    maskedPreview = Helpers.maskApiKey(envGemini),
                    envOverrideIgnored = false
                )
            }
            envGoogle.isNotEmpty() -> {
                ResolvedApiKey(
                    key = envGoogle,
                    source = GeminiKeySource.ENV_GOOGLE_API_KEY,
                    maskedPreview = Helpers.maskApiKey(envGoogle),
                    envOverrideIgnored = false
                )
            }
            else -> {
                ResolvedApiKey(
                    key = "",
                    source = GeminiKeySource.NONE,
                    maskedPreview = "",
                    envOverrideIgnored = false
                )
            }
        }
    }
}
