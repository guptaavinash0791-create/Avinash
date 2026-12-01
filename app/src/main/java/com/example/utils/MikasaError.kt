package com.example.utils

import android.util.Log
import com.example.BuildConfig
import com.example.types.AIErrorType
import com.example.types.GeminiConnectionStatus
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Unified error taxonomy across Mikasa AI subsystems.
 * Preserves safe, concise user-facing explanations while keeping debug diagnostics gated.
 */
enum class MikasaErrorCategory(val displayName: String) {
    NETWORK_ERROR("NetworkError"),
    API_ERROR("APIError"),
    AUTHENTICATION_ERROR("AuthenticationError"),
    PERMISSION_ERROR("PermissionError"),
    CAMERA_ERROR("CameraError"),
    MICROPHONE_ERROR("MicrophoneError"),
    SPEECH_RECOGNITION_ERROR("SpeechRecognitionError"),
    TTS_ERROR("TTS_ERROR"),
    ACCESSIBILITY_ERROR("AccessibilityError"),
    TIMEOUT_ERROR("TimeoutError"),
    UNKNOWN_ERROR("UnknownError")
}

data class MikasaError(
    val category: MikasaErrorCategory,
    val userMessage: String,
    val developerMessage: String = "",
    val isRetryable: Boolean = false,
    val recoveryHint: String? = null
) {
    companion object {
        fun fromThrowable(
            throwable: Throwable,
            fallbackCategory: MikasaErrorCategory = MikasaErrorCategory.UNKNOWN_ERROR,
            fallbackUserMessage: String = "Kuch problem aayi. Dobara try karo."
        ): MikasaError {
            if (throwable is CancellationException) throw throwable
            val devMsg = Helpers.redactSensitiveKeys("${throwable::class.java.simpleName}: ${throwable.message.orEmpty()}")
            return when (throwable) {
                is SocketTimeoutException -> MikasaError(
                    category = MikasaErrorCategory.TIMEOUT_ERROR,
                    userMessage = Constants.ERROR_TIMEOUT,
                    developerMessage = devMsg,
                    isRetryable = true,
                    recoveryHint = "Check connection speed and retry"
                )
                is UnknownHostException,
                is ConnectException,
                is IOException -> MikasaError(
                    category = MikasaErrorCategory.NETWORK_ERROR,
                    userMessage = Constants.ERROR_NETWORK,
                    developerMessage = devMsg,
                    isRetryable = true,
                    recoveryHint = "Enable Wi-Fi or mobile data"
                )
                is SecurityException -> MikasaError(
                    category = MikasaErrorCategory.PERMISSION_ERROR,
                    userMessage = "Required Android permission missing hai. Permissions Center check karo.",
                    developerMessage = devMsg,
                    isRetryable = false,
                    recoveryHint = "Grant permission in Settings or Permissions Center"
                )
                else -> MikasaError(
                    category = fallbackCategory,
                    userMessage = fallbackUserMessage,
                    developerMessage = devMsg,
                    isRetryable = false
                )
            }
        }

        fun fromAIError(
            aiErrorType: AIErrorType,
            userMessage: String,
            developerMessage: String = ""
        ): MikasaError {
            val category = when (aiErrorType) {
                AIErrorType.MISSING_API_KEY,
                AIErrorType.INVALID_API_KEY -> MikasaErrorCategory.AUTHENTICATION_ERROR
                AIErrorType.NETWORK_ERROR -> MikasaErrorCategory.NETWORK_ERROR
                AIErrorType.TIMEOUT -> MikasaErrorCategory.TIMEOUT_ERROR
                AIErrorType.MODEL_UNAVAILABLE,
                AIErrorType.RATE_LIMITED,
                AIErrorType.SERVICE_UNAVAILABLE -> MikasaErrorCategory.API_ERROR
                AIErrorType.CANCELLED,
                AIErrorType.UNKNOWN -> MikasaErrorCategory.UNKNOWN_ERROR
            }
            val retryable = aiErrorType == AIErrorType.NETWORK_ERROR ||
                aiErrorType == AIErrorType.TIMEOUT ||
                aiErrorType == AIErrorType.RATE_LIMITED ||
                aiErrorType == AIErrorType.SERVICE_UNAVAILABLE
            return MikasaError(
                category = category,
                userMessage = userMessage,
                developerMessage = Helpers.redactSensitiveKeys(developerMessage),
                isRetryable = retryable
            )
        }

        fun fromGeminiStatus(status: GeminiConnectionStatus, message: String): MikasaError {
            val category = when (status) {
                GeminiConnectionStatus.NOT_CONFIGURED,
                GeminiConnectionStatus.INVALID_KEY -> MikasaErrorCategory.AUTHENTICATION_ERROR
                GeminiConnectionStatus.NETWORK_ERROR -> MikasaErrorCategory.NETWORK_ERROR
                GeminiConnectionStatus.MODEL_UNAVAILABLE,
                GeminiConnectionStatus.QUOTA_ERROR -> MikasaErrorCategory.API_ERROR
                else -> MikasaErrorCategory.UNKNOWN_ERROR
            }
            return MikasaError(
                category = category,
                userMessage = message.ifBlank { Constants.ERROR_AI_UNAVAILABLE },
                isRetryable = status == GeminiConnectionStatus.NETWORK_ERROR || status == GeminiConnectionStatus.QUOTA_ERROR
            )
        }
    }
}

/**
 * Debug-gated logger that always redacts API keys and sensitive tokens before printing.
 */
object MikasaLogger {
    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            runCatching { Log.d(tag, Helpers.redactSensitiveKeys(message)) }
        }
    }

    fun w(tag: String, message: String, error: MikasaError? = null) {
        if (BuildConfig.DEBUG) {
            val suffix = error?.let { " [${it.category.displayName}] ${it.developerMessage}" }.orEmpty()
            runCatching { Log.w(tag, Helpers.redactSensitiveKeys(message + suffix)) }
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (BuildConfig.DEBUG) {
            val detail = throwable?.let { " (${it::class.java.simpleName}: ${it.message.orEmpty()})" }.orEmpty()
            runCatching { Log.e(tag, Helpers.redactSensitiveKeys(message + detail)) }
        }
    }
}
