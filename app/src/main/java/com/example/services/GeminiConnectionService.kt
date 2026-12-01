package com.example.services

import com.example.types.AIErrorType
import com.example.types.AIRequestConfig
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.GeminiConnectionStatus
import com.example.types.GeminiKeySource
import com.example.types.GeminiNormalizedError
import com.example.utils.Constants
import com.example.utils.GeminiModelOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class GeminiKeyValidationResult(
    val isValid: Boolean,
    val status: GeminiConnectionStatus,
    val availableModels: List<GeminiModelOption>,
    val isSelectedModelAvailable: Boolean,
    val message: String,
    val errorCategory: String = "None"
)

data class GeminiTestResponseResult(
    val success: Boolean,
    val status: GeminiConnectionStatus,
    val responseText: String?,
    val message: String,
    val errorCategory: String = "None"
)

/**
 * Manages real Gemini API key validation, dynamic model availability checks,
 * live test generation, and developer-safe diagnostics.
 * Never assumes a saved key is valid and never sets CONNECTED without a real API success.
 */
class GeminiConnectionService(
    private val geminiClient: GeminiClient,
    private val resolveKey: suspend () -> ResolvedApiKey,
    private val getSelectedModel: () -> String
) {
    private val validationMutex = Mutex()

    private val _diagnostics = MutableStateFlow(
        GeminiConnectionDiagnostics(
            status = GeminiConnectionStatus.NOT_CONFIGURED,
            selectedModel = getSelectedModel()
        )
    )
    val diagnostics: StateFlow<GeminiConnectionDiagnostics> = _diagnostics.asStateFlow()

    fun getConnectionStatus(): GeminiConnectionStatus = _diagnostics.value.status

    fun syncKeyStateWithoutConnecting() {
        val current = _diagnostics.value
        val model = getSelectedModel().trim().ifBlank { "gemini-2.5-flash" }
        _diagnostics.value = current.copy(selectedModel = model)
    }

    suspend fun refreshKeyPresenceOnly(): ResolvedApiKey {
        val resolved = resolveKey()
        val model = getSelectedModel().trim().ifBlank { "gemini-2.5-flash" }
        val current = _diagnostics.value

        if (resolved.key.isBlank()) {
            _diagnostics.value = GeminiConnectionDiagnostics(
                status = GeminiConnectionStatus.NOT_CONFIGURED,
                selectedModel = model,
                apiKeyConfigured = false,
                maskedKeyPreview = "",
                keySource = GeminiKeySource.NONE,
                envOverrideIgnored = false,
                lastRequestStatus = "Not Tested",
                lastErrorCategory = "None",
                statusMessage = Constants.ERROR_MISSING_API_KEY,
                availableModels = emptyList(),
                modelsFetchedFromApi = false,
                isSelectedModelAvailable = false
            )
        } else {
            val keyChanged = current.maskedKeyPreview != resolved.maskedPreview ||
                current.keySource != resolved.source
            _diagnostics.value = current.copy(
                status = if (keyChanged && current.status == GeminiConnectionStatus.CONNECTED) {
                    GeminiConnectionStatus.VALIDATING
                } else {
                    current.status
                },
                selectedModel = model,
                apiKeyConfigured = true,
                maskedKeyPreview = resolved.maskedPreview,
                keySource = resolved.source,
                envOverrideIgnored = resolved.envOverrideIgnored
            )
        }
        return resolved
    }

    /**
     * Validates API key format and fetches available models supporting generateContent
     * from Gemini API to verify selected model availability.
     */
    suspend fun validateApiKey(rawKeyOverride: String? = null): GeminiKeyValidationResult =
        validationMutex.withLock {
            val selectedModel = getSelectedModel().trim().ifBlank { "gemini-2.5-flash" }
            val resolved = if (rawKeyOverride != null) {
                val sanitized = GeminiKeyManager.sanitizeApiKey(rawKeyOverride)
                ResolvedApiKey(
                    key = sanitized,
                    source = if (sanitized.isNotEmpty()) GeminiKeySource.USER_SETTINGS else GeminiKeySource.NONE,
                    maskedPreview = com.example.utils.Helpers.maskApiKey(sanitized),
                    envOverrideIgnored = false
                )
            } else {
                resolveKey()
            }

            if (resolved.key.isBlank()) {
                _diagnostics.value = GeminiConnectionDiagnostics(
                    status = GeminiConnectionStatus.NOT_CONFIGURED,
                    selectedModel = selectedModel,
                    apiKeyConfigured = false,
                    maskedKeyPreview = "",
                    keySource = GeminiKeySource.NONE,
                    lastRequestStatus = "Failed",
                    lastErrorCategory = "NOT_CONFIGURED",
                    statusMessage = Constants.ERROR_MISSING_API_KEY,
                    availableModels = emptyList(),
                    modelsFetchedFromApi = false,
                    isSelectedModelAvailable = false,
                    lastCheckedMillis = System.currentTimeMillis()
                )
                return GeminiKeyValidationResult(
                    isValid = false,
                    status = GeminiConnectionStatus.NOT_CONFIGURED,
                    availableModels = emptyList(),
                    isSelectedModelAvailable = false,
                    message = Constants.ERROR_MISSING_API_KEY,
                    errorCategory = "NOT_CONFIGURED"
                )
            }

            val formatCheck = GeminiKeyManager.validateKeyFormat(resolved.key)
            if (!formatCheck.isValid) {
                _diagnostics.value = _diagnostics.value.copy(
                    status = GeminiConnectionStatus.INVALID_KEY,
                    selectedModel = selectedModel,
                    apiKeyConfigured = true,
                    maskedKeyPreview = resolved.maskedPreview,
                    keySource = resolved.source,
                    envOverrideIgnored = resolved.envOverrideIgnored,
                    lastRequestStatus = "Failed",
                    lastErrorCategory = "INVALID_KEY_FORMAT",
                    statusMessage = Constants.ERROR_INVALID_API_KEY,
                    testResponsePreview = null,
                    lastCheckedMillis = System.currentTimeMillis()
                )
                return GeminiKeyValidationResult(
                    isValid = false,
                    status = GeminiConnectionStatus.INVALID_KEY,
                    availableModels = emptyList(),
                    isSelectedModelAvailable = false,
                    message = Constants.ERROR_INVALID_API_KEY,
                    errorCategory = "INVALID_KEY_FORMAT"
                )
            }

            _diagnostics.value = _diagnostics.value.copy(
                status = GeminiConnectionStatus.VALIDATING,
                selectedModel = selectedModel,
                apiKeyConfigured = true,
                maskedKeyPreview = resolved.maskedPreview,
                keySource = resolved.source,
                envOverrideIgnored = resolved.envOverrideIgnored,
                statusMessage = "Validating API key and available Gemini models…"
            )

            val request = geminiClient.buildRequest(
                url = geminiClient.listModelsUrl(),
                apiKey = formatCheck.sanitizedKey
            )

            return when (val result = geminiClient.sendRequest(request)) {
                is GeminiHttpResult.Failure -> {
                    _diagnostics.value = _diagnostics.value.copy(
                        status = result.error.connectionStatus,
                        selectedModel = selectedModel,
                        apiKeyConfigured = true,
                        maskedKeyPreview = resolved.maskedPreview,
                        keySource = resolved.source,
                        lastRequestStatus = "Failed",
                        lastErrorCategory = result.error.errorCategory,
                        statusMessage = result.error.userMessage,
                        testResponsePreview = null,
                        lastCheckedMillis = System.currentTimeMillis()
                    )
                    GeminiKeyValidationResult(
                        isValid = false,
                        status = result.error.connectionStatus,
                        availableModels = _diagnostics.value.availableModels,
                        isSelectedModelAvailable = false,
                        message = result.error.userMessage,
                        errorCategory = result.error.errorCategory
                    )
                }

                is GeminiHttpResult.Success -> {
                    val models = geminiClient.parseModelsResponse(result.body)
                    val modelAvailable = models.any { it.id == selectedModel }

                    if (!modelAvailable) {
                        val errMsg = "${Constants.ERROR_MODEL_UNAVAILABLE_EN}\n${Constants.ERROR_MODEL_UNAVAILABLE}"
                        _diagnostics.value = _diagnostics.value.copy(
                            status = GeminiConnectionStatus.MODEL_UNAVAILABLE,
                            selectedModel = selectedModel,
                            apiKeyConfigured = true,
                            maskedKeyPreview = resolved.maskedPreview,
                            keySource = resolved.source,
                            lastRequestStatus = "Failed",
                            lastErrorCategory = "MODEL_UNAVAILABLE",
                            statusMessage = errMsg,
                            testResponsePreview = null,
                            availableModels = models,
                            modelsFetchedFromApi = true,
                            isSelectedModelAvailable = false,
                            lastCheckedMillis = System.currentTimeMillis()
                        )
                        GeminiKeyValidationResult(
                            isValid = false,
                            status = GeminiConnectionStatus.MODEL_UNAVAILABLE,
                            availableModels = models,
                            isSelectedModelAvailable = false,
                            message = errMsg,
                            errorCategory = "MODEL_UNAVAILABLE"
                        )
                    } else {
                        _diagnostics.value = _diagnostics.value.copy(
                            selectedModel = selectedModel,
                            apiKeyConfigured = true,
                            maskedKeyPreview = resolved.maskedPreview,
                            keySource = resolved.source,
                            availableModels = models,
                            modelsFetchedFromApi = true,
                            isSelectedModelAvailable = true
                        )
                        GeminiKeyValidationResult(
                            isValid = true,
                            status = GeminiConnectionStatus.VALIDATING,
                            availableModels = models,
                            isSelectedModelAvailable = true,
                            message = "Key and model verified. Running generation test…"
                        )
                    }
                }
            }
        }

    /**
     * Sends an actual generateContent test prompt to Gemini using the selected model.
     * Sets CONNECTED only when Gemini returns a valid text response.
     */
    suspend fun generateTestResponse(modelIdOverride: String? = null): GeminiTestResponseResult =
        validationMutex.withLock {
            val resolved = resolveKey()
            val selectedModel = (modelIdOverride ?: getSelectedModel()).trim().ifBlank { "gemini-2.5-flash" }
            if (resolved.key.isBlank()) {
                _diagnostics.value = _diagnostics.value.copy(
                    status = GeminiConnectionStatus.NOT_CONFIGURED,
                    selectedModel = selectedModel,
                    apiKeyConfigured = false,
                    maskedKeyPreview = "",
                    keySource = GeminiKeySource.NONE,
                    lastRequestStatus = "Failed",
                    lastErrorCategory = "NOT_CONFIGURED",
                    statusMessage = Constants.ERROR_MISSING_API_KEY,
                    testResponsePreview = null,
                    lastCheckedMillis = System.currentTimeMillis()
                )
                return GeminiTestResponseResult(
                    success = false,
                    status = GeminiConnectionStatus.NOT_CONFIGURED,
                    responseText = null,
                    message = Constants.ERROR_MISSING_API_KEY,
                    errorCategory = "NOT_CONFIGURED"
                )
            }

            val payload = geminiClient.buildGenerateContentPayload(
                history = emptyList(),
                userPrompt = TEST_CONNECTION_PROMPT,
                config = AIRequestConfig(
                    modelId = selectedModel,
                    temperature = 0.0f,
                    maxOutputTokens = 64,
                    systemInstruction = "Follow the user's exact instruction."
                )
            )
            val request = geminiClient.buildRequest(
                url = geminiClient.generateContentUrl(selectedModel),
                apiKey = resolved.key,
                payloadJson = payload
            )

            return when (val httpResult = geminiClient.sendRequest(request)) {
                is GeminiHttpResult.Failure -> {
                    _diagnostics.value = _diagnostics.value.copy(
                        status = httpResult.error.connectionStatus,
                        selectedModel = selectedModel,
                        apiKeyConfigured = true,
                        maskedKeyPreview = resolved.maskedPreview,
                        keySource = resolved.source,
                        lastRequestStatus = "Failed",
                        lastErrorCategory = httpResult.error.errorCategory,
                        statusMessage = httpResult.error.userMessage,
                        testResponsePreview = null,
                        isSelectedModelAvailable = httpResult.error.connectionStatus != GeminiConnectionStatus.MODEL_UNAVAILABLE,
                        lastCheckedMillis = System.currentTimeMillis()
                    )
                    GeminiTestResponseResult(
                        success = false,
                        status = httpResult.error.connectionStatus,
                        responseText = null,
                        message = httpResult.error.userMessage,
                        errorCategory = httpResult.error.errorCategory
                    )
                }

                is GeminiHttpResult.Success -> {
                    val replyText = geminiClient.parseResponse(httpResult.body)?.trim()
                    if (replyText.isNullOrBlank()) {
                        _diagnostics.value = _diagnostics.value.copy(
                            status = GeminiConnectionStatus.UNKNOWN_ERROR,
                            selectedModel = selectedModel,
                            lastRequestStatus = "Failed",
                            lastErrorCategory = "EMPTY_RESPONSE",
                            statusMessage = Constants.ERROR_AI_UNAVAILABLE,
                            testResponsePreview = null,
                            lastCheckedMillis = System.currentTimeMillis()
                        )
                        GeminiTestResponseResult(
                            success = false,
                            status = GeminiConnectionStatus.UNKNOWN_ERROR,
                            responseText = null,
                            message = Constants.ERROR_AI_UNAVAILABLE,
                            errorCategory = "EMPTY_RESPONSE"
                        )
                    } else {
                        _diagnostics.value = _diagnostics.value.copy(
                            status = GeminiConnectionStatus.CONNECTED,
                            selectedModel = selectedModel,
                            apiKeyConfigured = true,
                            maskedKeyPreview = resolved.maskedPreview,
                            keySource = resolved.source,
                            envOverrideIgnored = resolved.envOverrideIgnored,
                            lastRequestStatus = "Success",
                            lastErrorCategory = "None",
                            statusMessage = "✓ Gemini Connected",
                            testResponsePreview = replyText,
                            isSelectedModelAvailable = true,
                            lastCheckedMillis = System.currentTimeMillis()
                        )
                        GeminiTestResponseResult(
                            success = true,
                            status = GeminiConnectionStatus.CONNECTED,
                            responseText = replyText,
                            message = "✓ Gemini Connected",
                            errorCategory = "None"
                        )
                    }
                }
            }
        }

    /**
     * Full end-to-end connection verification:
     * 1) Key resolution & format check + dynamic model list verification
     * 2) Actual generateContent request with "Reply with exactly: Mikasa connected."
     */
    suspend fun testConnection(): GeminiConnectionDiagnostics {
        val validation = validateApiKey()
        if (!validation.isValid) {
            return _diagnostics.value
        }
        generateTestResponse()
        return _diagnostics.value
    }

    fun onModelSelected(newModelId: String) {
        val clean = newModelId.trim().ifBlank { "gemini-2.5-flash" }
        val current = _diagnostics.value
        val availableList = current.availableModels
        val modelKnownAvailable = if (current.modelsFetchedFromApi) {
            availableList.any { it.id == clean }
        } else {
            true
        }

        val nextStatus = when {
            !current.apiKeyConfigured -> GeminiConnectionStatus.NOT_CONFIGURED
            current.modelsFetchedFromApi && !modelKnownAvailable -> GeminiConnectionStatus.MODEL_UNAVAILABLE
            else -> current.status
        }

        val nextMsg = if (nextStatus == GeminiConnectionStatus.MODEL_UNAVAILABLE) {
            "${Constants.ERROR_MODEL_UNAVAILABLE_EN}\n${Constants.ERROR_MODEL_UNAVAILABLE}"
        } else {
            current.statusMessage
        }

        _diagnostics.value = current.copy(
            selectedModel = clean,
            status = nextStatus,
            isSelectedModelAvailable = modelKnownAvailable,
            statusMessage = nextMsg,
            lastErrorCategory = if (nextStatus == GeminiConnectionStatus.MODEL_UNAVAILABLE) {
                "MODEL_UNAVAILABLE"
            } else {
                current.lastErrorCategory
            }
        )
    }

    fun recordChatSuccess() {
        val current = _diagnostics.value
        _diagnostics.value = current.copy(
            status = GeminiConnectionStatus.CONNECTED,
            lastRequestStatus = "Success",
            lastErrorCategory = "None",
            statusMessage = "✓ Gemini Connected",
            lastCheckedMillis = System.currentTimeMillis()
        )
    }

    fun recordChatFailure(errorType: AIErrorType, userMessage: String) {
        val mapped = when (errorType) {
            AIErrorType.MISSING_API_KEY ->
                GeminiNormalizedError(GeminiConnectionStatus.NOT_CONFIGURED, errorType, "NOT_CONFIGURED", userMessage)
            AIErrorType.INVALID_API_KEY ->
                GeminiNormalizedError(GeminiConnectionStatus.INVALID_KEY, errorType, "INVALID_KEY", userMessage)
            AIErrorType.MODEL_UNAVAILABLE ->
                GeminiNormalizedError(GeminiConnectionStatus.MODEL_UNAVAILABLE, errorType, "MODEL_UNAVAILABLE", userMessage)
            AIErrorType.RATE_LIMITED ->
                GeminiNormalizedError(GeminiConnectionStatus.QUOTA_ERROR, errorType, "QUOTA_ERROR", userMessage)
            AIErrorType.NETWORK_ERROR, AIErrorType.TIMEOUT ->
                GeminiNormalizedError(GeminiConnectionStatus.NETWORK_ERROR, errorType, errorType.name, userMessage)
            else ->
                GeminiNormalizedError(GeminiConnectionStatus.UNKNOWN_ERROR, errorType, errorType.name, userMessage)
        }

        _diagnostics.value = _diagnostics.value.copy(
            status = mapped.connectionStatus,
            lastRequestStatus = "Failed",
            lastErrorCategory = mapped.errorCategory,
            statusMessage = mapped.userMessage,
            isSelectedModelAvailable = mapped.connectionStatus != GeminiConnectionStatus.MODEL_UNAVAILABLE,
            lastCheckedMillis = System.currentTimeMillis()
        )
    }

    companion object {
        const val TEST_CONNECTION_PROMPT = "Reply with exactly: Mikasa connected."
    }
}
