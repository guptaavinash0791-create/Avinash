package com.example.services

import com.example.types.AIErrorType
import com.example.types.AIProviderType
import com.example.types.AIRequestConfig
import com.example.types.AIStreamEvent
import com.example.types.Message
import com.example.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

class GeminiService(
    private val geminiClient: GeminiClient = GeminiClient(),
    private val isNetworkAvailable: () -> Boolean = { true }
) : AIService {

    override val providerType: AIProviderType = AIProviderType.GEMINI

    override fun streamChatReply(
        history: List<Message>,
        userPrompt: String,
        config: AIRequestConfig,
        apiKey: String
    ): Flow<AIStreamEvent> = flow {
        val cleanKey = GeminiKeyManager.sanitizeApiKey(apiKey)
        if (cleanKey.isEmpty()) {
            emit(AIStreamEvent.Error(AIErrorType.MISSING_API_KEY, Constants.ERROR_MISSING_API_KEY))
            return@flow
        }

        val formatCheck = GeminiKeyManager.validateKeyFormat(cleanKey)
        if (!formatCheck.isValid) {
            emit(AIStreamEvent.Error(AIErrorType.INVALID_API_KEY, Constants.ERROR_INVALID_API_KEY))
            return@flow
        }

        if (!isNetworkAvailable()) {
            emit(AIStreamEvent.Error(AIErrorType.NETWORK_ERROR, Constants.ERROR_NETWORK))
            return@flow
        }

        val safeModel = config.modelId.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }
        var effectiveConfig = config
        var payloadJson = geminiClient.buildGenerateContentPayload(
            history = history,
            userPrompt = userPrompt,
            config = effectiveConfig
        )
        var request = geminiClient.buildRequest(
            url = geminiClient.streamGenerateContentUrl(safeModel),
            apiKey = formatCheck.sanitizedKey,
            payloadJson = payloadJson
        )

        try {
            var response: okhttp3.Response? = null
            var lastTransportError: Throwable? = null
            val maxConnectAttempts = 3

            for (attempt in 0 until maxConnectAttempts) {
                currentCoroutineContext().ensureActive()
                try {
                    val candidate = geminiClient.executeStreamCall(request)
                    if (!candidate.isSuccessful && candidate.code == 400 && effectiveConfig.enableWebSearch) {
                        candidate.close()
                        effectiveConfig = effectiveConfig.copy(enableWebSearch = false)
                        payloadJson = geminiClient.buildGenerateContentPayload(
                            history = history,
                            userPrompt = userPrompt,
                            config = effectiveConfig
                        )
                        request = geminiClient.buildRequest(
                            url = geminiClient.streamGenerateContentUrl(safeModel),
                            apiKey = formatCheck.sanitizedKey,
                            payloadJson = payloadJson
                        )
                        response = geminiClient.executeStreamCall(request)
                        break
                    } else if (!candidate.isSuccessful && BackoffPolicy.isRetryableHttpStatus(candidate.code) && attempt < maxConnectAttempts - 1) {
                        candidate.close()
                        BackoffPolicy.delayForAttempt(attempt)
                        continue
                    } else {
                        response = candidate
                        break
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastTransportError = t
                    if (!BackoffPolicy.isRetryableThrowable(t) || attempt == maxConnectAttempts - 1 || !isNetworkAvailable()) {
                        throw t
                    }
                    BackoffPolicy.delayForAttempt(attempt)
                }
            }

            val resolvedResponse = response ?: throw (lastTransportError ?: IllegalStateException("No response"))

            resolvedResponse.use { activeResponse ->
                if (!activeResponse.isSuccessful) {
                    val errorBody = activeResponse.body?.string()
                    val normalized = geminiClient.normalizeError(
                        statusCode = activeResponse.code,
                        errorBody = errorBody,
                        throwable = null
                    )
                    emit(AIStreamEvent.Error(normalized.aiErrorType, normalized.userMessage))
                    return@flow
                }

                val body = activeResponse.body
                if (body == null) {
                    emit(AIStreamEvent.Error(AIErrorType.SERVICE_UNAVAILABLE, Constants.ERROR_AI_UNAVAILABLE))
                    return@flow
                }

                val accumulated = StringBuilder()
                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                val dataBuffer = StringBuilder()

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break

                    if (line.startsWith("data:")) {
                        val jsonPart = line.removePrefix("data:").trim()
                        if (jsonPart.isNotEmpty() && jsonPart != "[DONE]") {
                            dataBuffer.append(jsonPart)
                            val candidate = dataBuffer.toString()
                            if (isCompleteJsonObject(candidate)) {
                                val chunkText = geminiClient.parseResponse(candidate)
                                dataBuffer.clear()
                                if (!chunkText.isNullOrEmpty()) {
                                    accumulated.append(chunkText)
                                    emit(AIStreamEvent.Chunk(chunkText))
                                }
                            }
                        }
                    } else if (line.isBlank() && dataBuffer.isNotEmpty()) {
                        val chunkText = geminiClient.parseResponse(dataBuffer.toString())
                        dataBuffer.clear()
                        if (!chunkText.isNullOrEmpty()) {
                            accumulated.append(chunkText)
                            emit(AIStreamEvent.Chunk(chunkText))
                        }
                    }
                }

                if (dataBuffer.isNotEmpty()) {
                    val trailingText = geminiClient.parseResponse(dataBuffer.toString())
                    if (!trailingText.isNullOrEmpty()) {
                        accumulated.append(trailingText)
                        emit(AIStreamEvent.Chunk(trailingText))
                    }
                }

                val finalResult = accumulated.toString().trim()
                if (finalResult.isEmpty()) {
                    emit(AIStreamEvent.Error(AIErrorType.SERVICE_UNAVAILABLE, Constants.ERROR_AI_UNAVAILABLE))
                } else {
                    emit(AIStreamEvent.Completed(finalResult))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val normalized = geminiClient.normalizeError(statusCode = null, errorBody = null, throwable = t)
            emit(AIStreamEvent.Error(normalized.aiErrorType, normalized.userMessage))
        }
    }.flowOn(Dispatchers.IO)

    private fun isCompleteJsonObject(raw: String): Boolean {
        return try {
            JSONObject(raw)
            true
        } catch (_: Exception) {
            false
        }
    }
}
