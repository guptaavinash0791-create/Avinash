package com.example.services

import android.util.Log
import com.example.types.AIErrorType
import com.example.types.AIRequestConfig
import com.example.types.GeminiConnectionStatus
import com.example.types.GeminiNormalizedError
import com.example.types.InlineImagePart
import com.example.types.Message
import com.example.types.MessageRole
import com.example.types.MessageStatus
import com.example.utils.Constants
import com.example.utils.GeminiModelOption
import com.example.utils.Helpers
import com.example.utils.MikasaLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.ByteString.Companion.decodeBase64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Abstraction for Gemini endpoint resolution.
 * Default uses official Google Generative Language REST API with x-goog-api-key header.
 * Can be swapped cleanly with a production server-side proxy backend without modifying callers.
 */
interface GeminiBackendEndpointProvider {
    fun listModelsUrl(): String
    fun generateContentUrl(modelId: String): String
    fun streamGenerateContentUrl(modelId: String): String
    fun applyAuthHeaders(builder: Request.Builder, apiKey: String): Request.Builder
}

class DirectGeminiEndpointProvider(
    private val baseUrl: String = DEFAULT_BASE_URL
) : GeminiBackendEndpointProvider {

    override fun listModelsUrl(): String = "$baseUrl/models?pageSize=100"

    override fun generateContentUrl(modelId: String): String {
        val cleanModel = modelId.trim().removePrefix("models/")
        return "$baseUrl/models/$cleanModel:generateContent"
    }

    override fun streamGenerateContentUrl(modelId: String): String {
        val cleanModel = modelId.trim().removePrefix("models/")
        return "$baseUrl/models/$cleanModel:streamGenerateContent?alt=sse"
    }

    override fun applyAuthHeaders(builder: Request.Builder, apiKey: String): Request.Builder {
        // Official Gemini Developer API authentication uses x-goog-api-key (never Authorization: Bearer)
        return builder.addHeader("x-goog-api-key", apiKey)
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    }
}

sealed interface GeminiHttpResult {
    data class Success(val body: String) : GeminiHttpResult
    data class Failure(val error: GeminiNormalizedError) : GeminiHttpResult
}

data class ParsedImageGeneration(
    val text: String?,
    val base64Data: String?,
    val mimeType: String?
)

sealed interface GeminiImageOutcome {
    data class Success(
        val imageUri: String,
        val caption: String,
        val mimeType: String
    ) : GeminiImageOutcome

    data class Failure(val error: GeminiNormalizedError) : GeminiImageOutcome
}

/**
 * Centralized Gemini HTTP client handling request construction, execution,
 * JSON/SSE response parsing, and safe error normalization without ever logging API keys.
 */
class GeminiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(70, TimeUnit.SECONDS)
        .build(),
    private val endpointProvider: GeminiBackendEndpointProvider = DirectGeminiEndpointProvider(),
    private val isNetworkAvailable: () -> Boolean = { true }
) {

    fun listModelsUrl(): String = endpointProvider.listModelsUrl()

    fun generateContentUrl(modelId: String): String = endpointProvider.generateContentUrl(modelId)

    fun streamGenerateContentUrl(modelId: String): String = endpointProvider.streamGenerateContentUrl(modelId)

    fun buildRequest(
        url: String,
        apiKey: String,
        payloadJson: JSONObject? = null
    ): Request {
        val cleanKey = GeminiKeyManager.sanitizeApiKey(apiKey)
        val builder = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")

        endpointProvider.applyAuthHeaders(builder, cleanKey)

        if (payloadJson != null) {
            builder.addHeader("Content-Type", "application/json")
            builder.post(payloadJson.toString().toRequestBody(JSON_MEDIA_TYPE))
        } else {
            builder.get()
        }
        return builder.build()
    }

    internal data class ContentTurnSpec(
        val role: String,
        val text: String,
        val inlineImages: List<InlineImagePart> = emptyList()
    )

    internal fun buildContentTurnSpecs(
        history: List<Message>,
        userPrompt: String,
        config: AIRequestConfig
    ): List<ContentTurnSpec> {
        val recentHistory = history
            .filter {
                it.status == MessageStatus.SENT &&
                    !it.isCommandFallback &&
                    it.content.isNotBlank() &&
                    (it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT)
            }
            .takeLast(MAX_CONTEXT_MESSAGES)

        val turns = recentHistory.map { msg ->
            ContentTurnSpec(
                role = if (msg.role == MessageRole.USER) "user" else "model",
                text = msg.content,
                inlineImages = emptyList()
            )
        }.toMutableList()

        val lastIsCurrentUser = recentHistory.lastOrNull()?.let {
            it.role == MessageRole.USER && it.content == userPrompt
        } == true

        val validInlineImages = config.inlineImages.filter {
            it.mimeType.isNotBlank() && it.base64Data.isNotBlank()
        }

        if (!lastIsCurrentUser) {
            turns.add(
                ContentTurnSpec(
                    role = "user",
                    text = userPrompt,
                    inlineImages = validInlineImages
                )
            )
        } else if (validInlineImages.isNotEmpty() && turns.isNotEmpty()) {
            val last = turns.last()
            turns[turns.lastIndex] = last.copy(inlineImages = last.inlineImages + validInlineImages)
        }

        return turns
    }

    fun buildGenerateContentPayload(
        history: List<Message>,
        userPrompt: String,
        config: AIRequestConfig
    ): JSONObject {
        val contentsArray = JSONArray()
        val turnSpecs = buildContentTurnSpecs(history, userPrompt, config)
        for (turn in turnSpecs) {
            val partsArray = JSONArray().apply {
                put(JSONObject().put("text", turn.text))
                turn.inlineImages.forEach { imagePart ->
                    put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", imagePart.mimeType)
                                .put("data", imagePart.base64Data)
                        )
                    )
                }
            }
            contentsArray.put(
                JSONObject().apply {
                    put("role", turn.role)
                    put("parts", partsArray)
                }
            )
        }

        return JSONObject().apply {
            if (config.systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().apply {
                        put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", config.systemInstruction))
                        )
                    }
                )
            }
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", config.temperature.toDouble().coerceIn(0.0, 1.5))
                    put("maxOutputTokens", config.maxOutputTokens.coerceAtLeast(16))
                }
            )
            if (config.enableWebSearch) {
                put(
                    "tools",
                    JSONArray().put(
                        JSONObject().put("google_search", JSONObject())
                    )
                )
            }
        }
    }

    suspend fun sendRequest(request: Request): GeminiHttpResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext GeminiHttpResult.Failure(
                GeminiNormalizedError(
                    connectionStatus = GeminiConnectionStatus.NETWORK_ERROR,
                    aiErrorType = AIErrorType.NETWORK_ERROR,
                    errorCategory = "NETWORK_ERROR",
                    userMessage = Constants.ERROR_NETWORK
                )
            )
        }
        try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val normalized = normalizeError(
                        statusCode = response.code,
                        errorBody = rawBody,
                        throwable = null
                    )
                    MikasaLogger.w(TAG, "Gemini HTTP failure status=${response.code} category=${normalized.errorCategory}")
                    GeminiHttpResult.Failure(normalized)
                } else {
                    GeminiHttpResult.Success(rawBody)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val normalized = normalizeError(statusCode = null, errorBody = null, throwable = t)
            MikasaLogger.w(TAG, "Gemini transport failure category=${normalized.errorCategory}")
            GeminiHttpResult.Failure(normalized)
        }
    }

    suspend fun sendRequestWithRetry(
        request: Request,
        maxAttempts: Int = 3
    ): GeminiHttpResult {
        val attempts = maxAttempts.coerceIn(1, 4)
        var lastResult: GeminiHttpResult = GeminiHttpResult.Failure(
            normalizeError(statusCode = null, errorBody = null, throwable = IOException("No attempt"))
        )
        for (attempt in 0 until attempts) {
            currentCoroutineContext().ensureActive()
            val result = sendRequest(request)
            lastResult = result
            if (result is GeminiHttpResult.Success) return result
            val failure = result as GeminiHttpResult.Failure
            val retryable = failure.error.aiErrorType == AIErrorType.TIMEOUT ||
                failure.error.aiErrorType == AIErrorType.NETWORK_ERROR ||
                failure.error.aiErrorType == AIErrorType.RATE_LIMITED ||
                failure.error.errorCategory.startsWith("HTTP_5")
            if (!retryable || attempt == attempts - 1 || !isNetworkAvailable()) {
                break
            }
            BackoffPolicy.delayForAttempt(attempt)
        }
        return lastResult
    }

    fun executeStreamCall(request: Request): Response {
        return httpClient.newCall(request).execute()
    }

    fun parseResponse(rawJson: String): String? {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val text = parts.optJSONObject(i)?.optString("text", "") ?: ""
                sb.append(text)
            }
            sb.toString().ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    fun buildImageGenerationPayload(prompt: String): JSONObject {
        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                }
            )
        }
    }

    fun parseImageGenerationResponse(rawJson: String): ParsedImageGeneration? {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return null

            val textBuilder = StringBuilder()
            var imageData: String? = null
            var imageMime: String? = null

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val t = part.optString("text", "")
                if (t.isNotBlank()) {
                    if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                    textBuilder.append(t)
                }
                val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                if (inline != null && imageData == null) {
                    val mime = inline.optString("mimeType", inline.optString("mime_type", "image/png"))
                    val b64 = inline.optString("data", "")
                    if (b64.isNotBlank()) {
                        imageData = b64
                        imageMime = mime.ifBlank { "image/png" }
                    }
                }
            }

            val finalText = textBuilder.toString().trim().ifBlank { null }
            if (finalText == null && imageData == null) return null
            ParsedImageGeneration(
                text = finalText,
                base64Data = imageData,
                mimeType = imageMime
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun generateImage(
        prompt: String,
        apiKey: String,
        outputDir: File
    ): GeminiImageOutcome = withContext(Dispatchers.IO) {
        val cleanKey = GeminiKeyManager.sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            return@withContext GeminiImageOutcome.Failure(
                GeminiNormalizedError(
                    connectionStatus = GeminiConnectionStatus.NOT_CONFIGURED,
                    aiErrorType = AIErrorType.MISSING_API_KEY,
                    errorCategory = "MISSING_API_KEY",
                    userMessage = Constants.ERROR_MISSING_API_KEY
                )
            )
        }

        val payload = buildImageGenerationPayload(prompt)
        val modelsToTry = listOf(PRIMARY_IMAGE_MODEL, FALLBACK_IMAGE_MODEL)
        var lastError: GeminiNormalizedError? = null

        for (modelId in modelsToTry) {
            val request = buildRequest(
                url = generateContentUrl(modelId),
                apiKey = cleanKey,
                payloadJson = payload
            )
            when (val res = sendRequest(request)) {
                is GeminiHttpResult.Success -> {
                    val parsed = parseImageGenerationResponse(res.body)
                    val b64 = parsed?.base64Data
                    if (!b64.isNullOrBlank()) {
                        val bytes = b64.decodeBase64()?.toByteArray()
                        if (bytes != null && bytes.isNotEmpty()) {
                            if (!outputDir.exists()) outputDir.mkdirs()
                            val mime = parsed.mimeType ?: "image/png"
                            val ext = when {
                                mime.contains("jpeg", true) || mime.contains("jpg", true) -> "jpg"
                                mime.contains("webp", true) -> "webp"
                                else -> "png"
                            }
                            val file = File(outputDir, "mikasa_gen_${System.currentTimeMillis()}.$ext")
                            file.writeBytes(bytes)
                            return@withContext GeminiImageOutcome.Success(
                                imageUri = file.toURI().toString(),
                                caption = parsed.text ?: "Here is your generated image.",
                                mimeType = mime
                            )
                        }
                    }
                    lastError = GeminiNormalizedError(
                        connectionStatus = GeminiConnectionStatus.MODEL_UNAVAILABLE,
                        aiErrorType = AIErrorType.SERVICE_UNAVAILABLE,
                        errorCategory = "NO_IMAGE_RETURNED",
                        userMessage = parsed?.text ?: "Gemini did not return an image for this prompt."
                    )
                }
                is GeminiHttpResult.Failure -> {
                    lastError = res.error
                    if (res.error.connectionStatus != GeminiConnectionStatus.MODEL_UNAVAILABLE &&
                        res.error.errorCategory != "BAD_REQUEST"
                    ) {
                        break
                    }
                }
            }
        }

        GeminiImageOutcome.Failure(
            lastError ?: GeminiNormalizedError(
                connectionStatus = GeminiConnectionStatus.UNKNOWN_ERROR,
                aiErrorType = AIErrorType.SERVICE_UNAVAILABLE,
                errorCategory = "IMAGE_GEN_FAILED",
                userMessage = Constants.ERROR_AI_UNAVAILABLE
            )
        )
    }

    fun parseModelsResponse(rawJson: String): List<GeminiModelOption> {
        return try {
            val root = JSONObject(rawJson)
            val modelsArray = root.optJSONArray("models") ?: return emptyList()
            val knownById = Constants.GEMINI_MODELS.associateBy { it.id }

            buildList {
                for (i in 0 until modelsArray.length()) {
                    val obj = modelsArray.optJSONObject(i) ?: continue
                    val fullName = obj.optString("name", "")
                    val modelId = fullName.removePrefix("models/").trim()
                    if (modelId.isEmpty() || !modelId.startsWith("gemini")) continue

                    val methods = obj.optJSONArray("supportedGenerationMethods")
                    var supportsGenerate = false
                    if (methods != null) {
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j) == "generateContent") {
                                supportsGenerate = true
                                break
                            }
                        }
                    }
                    if (!supportsGenerate) continue

                    val known = knownById[modelId]
                    val apiDisplayName = obj.optString("displayName", "").ifBlank { modelId }
                    val apiDesc = obj.optString("description", "").take(90)
                        .ifBlank { "Available Gemini model" }

                    add(
                        GeminiModelOption(
                            id = modelId,
                            displayName = known?.displayName ?: apiDisplayName,
                            badge = known?.badge ?: "Available",
                            description = known?.description ?: apiDesc
                        )
                    )
                }
            }.sortedWith(
                compareBy<GeminiModelOption>(
                    { knownOrder(it.id) },
                    { it.displayName }
                )
            )
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun normalizeError(
        statusCode: Int? = null,
        errorBody: String? = null,
        throwable: Throwable? = null
    ): GeminiNormalizedError {
        if (throwable != null) {
            return when (throwable) {
                is SocketTimeoutException -> GeminiNormalizedError(
                    connectionStatus = GeminiConnectionStatus.NETWORK_ERROR,
                    aiErrorType = AIErrorType.TIMEOUT,
                    errorCategory = "TIMEOUT",
                    userMessage = Constants.ERROR_TIMEOUT
                )
                is UnknownHostException,
                is ConnectException,
                is IOException -> GeminiNormalizedError(
                    connectionStatus = GeminiConnectionStatus.NETWORK_ERROR,
                    aiErrorType = AIErrorType.NETWORK_ERROR,
                    errorCategory = "NETWORK_ERROR",
                    userMessage = Constants.ERROR_NETWORK
                )
                else -> GeminiNormalizedError(
                    connectionStatus = GeminiConnectionStatus.UNKNOWN_ERROR,
                    aiErrorType = AIErrorType.UNKNOWN,
                    errorCategory = "UNKNOWN_ERROR",
                    userMessage = Constants.ERROR_AI_UNAVAILABLE
                )
            }
        }

        var apiStatus = ""
        var apiMessage = ""
        var reason = ""

        if (!errorBody.isNullOrBlank()) {
            runCatching {
                val root = JSONObject(errorBody)
                val err = root.optJSONObject("error")
                if (err != null) {
                    apiStatus = err.optString("status", "")
                    apiMessage = Helpers.redactSensitiveKeys(err.optString("message", ""))
                    val details = err.optJSONArray("details")
                    if (details != null) {
                        for (i in 0 until details.length()) {
                            val item = details.optJSONObject(i) ?: continue
                            val itemReason = item.optString("reason", "")
                            if (itemReason.isNotBlank()) {
                                reason = itemReason
                                break
                            }
                        }
                    }
                }
            }
        }

        val combined = "$apiStatus $reason $apiMessage".lowercase()

        return when {
            statusCode == 401 ||
                reason.equals("API_KEY_INVALID", ignoreCase = true) ||
                reason.equals("API_KEY_EXPIRED", ignoreCase = true) ||
                reason.equals("API_KEY_NOT_FOUND", ignoreCase = true) ||
                combined.contains("api key not valid") ||
                combined.contains("api_key_invalid") ||
                combined.contains("invalid api key") -> GeminiNormalizedError(
                connectionStatus = GeminiConnectionStatus.INVALID_KEY,
                aiErrorType = AIErrorType.INVALID_API_KEY,
                errorCategory = "INVALID_KEY",
                userMessage = Constants.ERROR_INVALID_API_KEY
            )

            statusCode == 404 ||
                apiStatus.equals("NOT_FOUND", ignoreCase = true) ||
                combined.contains("is not found for api version") ||
                combined.contains("not supported for generatecontent") ||
                (combined.contains("model") && combined.contains("not found")) -> GeminiNormalizedError(
                connectionStatus = GeminiConnectionStatus.MODEL_UNAVAILABLE,
                aiErrorType = AIErrorType.MODEL_UNAVAILABLE,
                errorCategory = "MODEL_UNAVAILABLE",
                userMessage = Constants.ERROR_MODEL_UNAVAILABLE
            )

            statusCode == 429 ||
                apiStatus.equals("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                combined.contains("quota") ||
                combined.contains("rate limit") ||
                combined.contains("resource_exhausted") -> GeminiNormalizedError(
                connectionStatus = GeminiConnectionStatus.QUOTA_ERROR,
                aiErrorType = AIErrorType.RATE_LIMITED,
                errorCategory = "QUOTA_ERROR",
                userMessage = Constants.ERROR_RATE_LIMIT
            )

            statusCode == 403 ||
                apiStatus.equals("PERMISSION_DENIED", ignoreCase = true) ||
                combined.contains("permission_denied") ||
                combined.contains("has not been used in project") ||
                combined.contains("service_disabled") -> GeminiNormalizedError(
                connectionStatus = GeminiConnectionStatus.UNKNOWN_ERROR,
                aiErrorType = AIErrorType.SERVICE_UNAVAILABLE,
                errorCategory = "PERMISSION_DENIED",
                userMessage = Constants.ERROR_PERMISSION_DENIED
            )

            statusCode == 400 -> GeminiNormalizedError(
                connectionStatus = GeminiConnectionStatus.UNKNOWN_ERROR,
                aiErrorType = AIErrorType.SERVICE_UNAVAILABLE,
                errorCategory = "BAD_REQUEST",
                userMessage = Constants.ERROR_AI_UNAVAILABLE
            )

            else -> GeminiNormalizedError(
                connectionStatus = GeminiConnectionStatus.UNKNOWN_ERROR,
                aiErrorType = AIErrorType.SERVICE_UNAVAILABLE,
                errorCategory = if (statusCode != null) "HTTP_$statusCode" else "UNKNOWN_ERROR",
                userMessage = Constants.ERROR_AI_UNAVAILABLE
            )
        }
    }

    private fun knownOrder(modelId: String): Int {
        val idx = Constants.GEMINI_MODELS.indexOfFirst { it.id == modelId }
        return if (idx >= 0) idx else 100
    }

    companion object {
        private const val TAG = "GeminiClient"
        private const val MAX_CONTEXT_MESSAGES = 16
        const val PRIMARY_IMAGE_MODEL = "gemini-2.5-flash-image"
        const val FALLBACK_IMAGE_MODEL = "gemini-2.0-flash-exp-image-generation"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun shouldUseWebSearch(prompt: String, intent: com.example.types.CommandIntent): Boolean {
            if (intent == com.example.types.CommandIntent.SEARCH_WEB) return true
            val lower = prompt.lowercase()
            return listOf(
                "latest news", "today's news", "aaj ki news", "aaj ka mausam", "weather",
                "live score", "current price", "stock price", "today date", "latest update",
                "latest release", "latest version", "current version", "release today",
                "who won", "search on google", "google search", "search the web"
            ).any { lower.contains(it) } ||
                (lower.contains("latest") && (lower.contains("today") || lower.contains("release") || lower.contains("price") || lower.contains("news")))
        }
    }
}
