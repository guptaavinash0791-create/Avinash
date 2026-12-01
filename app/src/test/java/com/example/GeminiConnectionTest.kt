package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.services.AIServiceRegistry
import com.example.services.CommandRouter
import com.example.services.ConversationService
import com.example.services.DirectGeminiEndpointProvider
import com.example.services.GeminiClient
import com.example.services.GeminiConnectionService
import com.example.services.GeminiKeyManager
import com.example.services.GeminiService
import com.example.services.ResolvedApiKey
import com.example.services.SessionMemoryService
import com.example.services.SettingsService
import com.example.services.VoiceService
import com.example.types.AIErrorType
import com.example.types.AIRequestConfig
import com.example.types.AIStreamEvent
import com.example.types.GeminiConnectionStatus
import com.example.types.GeminiKeySource
import com.example.types.MessageRole
import com.example.types.MessageStatus
import com.example.utils.Constants
import com.example.utils.Helpers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiConnectionTest {

    private fun clientWithInterceptor(interceptor: Interceptor): GeminiClient {
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .build()
        return GeminiClient(
            httpClient = okHttp,
            endpointProvider = DirectGeminiEndpointProvider("https://generativelanguage.googleapis.com/v1beta")
        )
    }

    private fun jsonResponse(request: okhttp3.Request, code: Int, json: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(json.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun sseResponse(request: okhttp3.Request, events: List<String>): Response {
        val payload = events.joinToString("\n\n") { "data: $it" } + "\n\n"
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(payload.toResponseBody("text/event-stream".toMediaType()))
            .build()
    }

    @Test
    fun `test 1 - missing api key returns NOT_CONFIGURED with clear setup message`() = runBlocking {
        val client = clientWithInterceptor { throw AssertionError("Network must not be called without key") }
        val service = GeminiConnectionService(
            geminiClient = client,
            resolveKey = { ResolvedApiKey("", GeminiKeySource.NONE, "", false) },
            getSelectedModel = { "gemini-2.5-flash" }
        )

        val diag = service.testConnection()
        assertEquals(GeminiConnectionStatus.NOT_CONFIGURED, diag.status)
        assertFalse(diag.apiKeyConfigured)
        assertEquals(Constants.ERROR_MISSING_API_KEY, diag.statusMessage)
    }

    @Test
    fun `test 2 & 3 - valid key verifies models, sends x-goog-api-key, and receives Mikasa connected`() = runBlocking {
        var sawAuthHeader = false
        var sawBearerHeader = false
        var sawPrompt = false

        val client = clientWithInterceptor { chain ->
            val req = chain.request()
            sawAuthHeader = req.header("x-goog-api-key") == "AQ.AbCdEfGhIjKlMnOp6h7g"
            sawBearerHeader = req.header("Authorization") != null
            val url = req.url.toString()
            when {
                url.contains("/models?") -> jsonResponse(
                    req,
                    200,
                    """
                    {
                      "models": [
                        {
                          "name": "models/gemini-2.5-flash",
                          "displayName": "Gemini 2.5 Flash",
                          "supportedGenerationMethods": ["generateContent"]
                        },
                        {
                          "name": "models/gemini-2.5-flash-lite",
                          "displayName": "Gemini 2.5 Flash-Lite",
                          "supportedGenerationMethods": ["generateContent"]
                        }
                      ]
                    }
                    """.trimIndent()
                )
                url.contains(":generateContent") -> {
                    val buffer = okio.Buffer()
                    req.body?.writeTo(buffer)
                    val bodyStr = buffer.readUtf8()
                    sawPrompt = bodyStr.contains("Reply with exactly: Mikasa connected.")
                    jsonResponse(
                        req,
                        200,
                        """
                        {
                          "candidates": [
                            { "content": { "parts": [ { "text": "Mikasa connected." } ] } }
                          ]
                        }
                        """.trimIndent()
                    )
                }
                else -> jsonResponse(req, 404, """{"error":{"code":404,"status":"NOT_FOUND","message":"Not found"}}""")
            }
        }

        val service = GeminiConnectionService(
            geminiClient = client,
            resolveKey = {
                val sanitized = GeminiKeyManager.sanitizeApiKey("  \"AQ.AbCdEfGhIjKlMnOp6h7g\"  ")
                ResolvedApiKey(sanitized, GeminiKeySource.USER_SETTINGS, Helpers.maskApiKey(sanitized), false)
            },
            getSelectedModel = { "gemini-2.5-flash" }
        )

        val diag = service.testConnection()
        assertTrue(sawAuthHeader)
        assertFalse(sawBearerHeader)
        assertTrue(sawPrompt)
        assertEquals(GeminiConnectionStatus.CONNECTED, diag.status)
        assertEquals("✓ Gemini Connected", diag.statusMessage)
        assertEquals("Mikasa connected.", diag.testResponsePreview)
        assertEquals("Success", diag.lastRequestStatus)
        assertEquals("None", diag.lastErrorCategory)
        assertEquals(2, diag.availableModels.size)
        assertEquals("AQ.A••••••••6h7g", diag.maskedKeyPreview)
    }

    @Test
    fun `test 4 - normal chat streams actual Gemini response through GeminiClient`() = runBlocking {
        val client = clientWithInterceptor { chain ->
            val req = chain.request()
            assertEquals("AIzaTestStreamingKey1234567890", req.header("x-goog-api-key"))
            assertNull(req.header("Authorization"))
            sseResponse(
                req,
                listOf(
                    """{"candidates":[{"content":{"parts":[{"text":"Namaste "}]}}]}""",
                    """{"candidates":[{"content":{"parts":[{"text":"Avinash!"}]}}]}"""
                )
            )
        }

        val geminiService = GeminiService(client)
        val events = geminiService.streamChatReply(
            history = emptyList(),
            userPrompt = "Hi Mikasa",
            config = AIRequestConfig("gemini-2.5-flash", 0.7f, 512, "You are Mikasa"),
            apiKey = "\"AIzaTestStreamingKey1234567890\""
        ).toList()

        val completed = events.filterIsInstance<AIStreamEvent.Completed>().first()
        assertEquals("Namaste Avinash!", completed.fullText)
    }

    @Test
    fun `test 5 - selected model unavailable returns MODEL_UNAVAILABLE without auto-switching`() = runBlocking {
        val client = clientWithInterceptor { chain ->
            val req = chain.request()
            jsonResponse(
                req,
                200,
                """
                {
                  "models": [
                    {
                      "name": "models/gemini-2.5-flash-lite",
                      "displayName": "Gemini 2.5 Flash-Lite",
                      "supportedGenerationMethods": ["generateContent"]
                    }
                  ]
                }
                """.trimIndent()
            )
        }

        var selectedModel = "gemini-2.5-pro"
        val service = GeminiConnectionService(
            geminiClient = client,
            resolveKey = {
                ResolvedApiKey("AIzaValidProjectKey1234567890", GeminiKeySource.USER_SETTINGS, "AIza••••••••7890", false)
            },
            getSelectedModel = { selectedModel }
        )

        val diag = service.testConnection()
        assertEquals(GeminiConnectionStatus.MODEL_UNAVAILABLE, diag.status)
        assertEquals("gemini-2.5-pro", diag.selectedModel) // Never silently switched!
        assertFalse(diag.isSelectedModelAvailable)
        assertEquals(1, diag.availableModels.size)
        assertEquals("gemini-2.5-flash-lite", diag.availableModels.first().id)
        assertTrue(diag.statusMessage.contains("Selected model is unavailable"))
        assertEquals("MODEL_UNAVAILABLE", diag.lastErrorCategory)
    }

    @Test
    fun `test 6 - network failure sets NETWORK_ERROR and user-friendly message`() = runBlocking {
        val client = clientWithInterceptor { _ ->
            throw UnknownHostException("Unable to resolve generativelanguage.googleapis.com")
        }
        val service = GeminiConnectionService(
            geminiClient = client,
            resolveKey = {
                ResolvedApiKey("AIzaValidProjectKey1234567890", GeminiKeySource.USER_SETTINGS, "AIza••••••••7890", false)
            },
            getSelectedModel = { "gemini-2.5-flash" }
        )

        val diag = service.testConnection()
        assertEquals(GeminiConnectionStatus.NETWORK_ERROR, diag.status)
        assertEquals(Constants.ERROR_NETWORK, diag.statusMessage)
        assertEquals("NETWORK_ERROR", diag.lastErrorCategory)
        assertEquals("Failed", diag.lastRequestStatus)
    }

    @Test
    fun `test 7 - invalid key and quota and permission errors map accurately without leaking raw key`() = runBlocking {
        val secretKey = "AIzaSecretInvalidKey1234567890"
        val invalidClient = clientWithInterceptor { chain ->
            jsonResponse(
                chain.request(),
                400,
                """
                {
                  "error": {
                    "code": 400,
                    "message": "API key not valid for $secretKey",
                    "status": "INVALID_ARGUMENT",
                    "details": [{ "reason": "API_KEY_INVALID" }]
                  }
                }
                """.trimIndent()
            )
        }
        val invalidService = GeminiConnectionService(
            geminiClient = invalidClient,
            resolveKey = { ResolvedApiKey(secretKey, GeminiKeySource.USER_SETTINGS, Helpers.maskApiKey(secretKey), false) },
            getSelectedModel = { "gemini-2.5-flash" }
        )
        val invalidDiag = invalidService.testConnection()
        assertEquals(GeminiConnectionStatus.INVALID_KEY, invalidDiag.status)
        assertEquals(Constants.ERROR_INVALID_API_KEY, invalidDiag.statusMessage)
        assertFalse(invalidDiag.statusMessage.contains(secretKey))

        val quotaClient = clientWithInterceptor { chain ->
            jsonResponse(
                chain.request(),
                429,
                """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded"}}"""
            )
        }
        val quotaErr = quotaClient.normalizeError(429, """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded"}}""")
        assertEquals(GeminiConnectionStatus.QUOTA_ERROR, quotaErr.connectionStatus)
        assertEquals(AIErrorType.RATE_LIMITED, quotaErr.aiErrorType)
        assertEquals(Constants.ERROR_RATE_LIMIT, quotaErr.userMessage)

        val permErr = quotaClient.normalizeError(403, """{"error":{"code":403,"status":"PERMISSION_DENIED","message":"Generative Language API has not been used in project"}}""")
        assertEquals("PERMISSION_DENIED", permErr.errorCategory)
        assertEquals(Constants.ERROR_PERMISSION_DENIED, permErr.userMessage)
    }

    @Test
    fun `saved user settings key always takes priority over env variables`() {
        val resolved = GeminiKeyManager.resolveApiKey(
            savedUserKey = " \"AQ.UserSavedKeyValue1234\" ",
            envProvider = { env ->
                when (env) {
                    "GEMINI_API_KEY" -> "AIzaOldEnvOverrideKey123456"
                    "GOOGLE_API_KEY" -> "AIzaOldGoogleEnvKey123456"
                    else -> null
                }
            }
        )
        assertEquals("AQ.UserSavedKeyValue1234", resolved.key)
        assertEquals(GeminiKeySource.USER_SETTINGS, resolved.source)
        assertTrue(resolved.envOverrideIgnored)
        assertEquals("AQ.U••••••••1234", resolved.maskedPreview)
    }

    @Test
    fun `chat gates unverified connection and delivers reply once connected`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsService = SettingsService(context)
        settingsService.clearGeminiApiKey()
        val memoryService = SessionMemoryService(context)
        val voiceService = VoiceService(context)
        val client = clientWithInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/models?") -> jsonResponse(
                    req,
                    200,
                    """{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]}]}"""
                )
                url.contains(":generateContent") -> jsonResponse(
                    req,
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":"Mikasa connected."}]}}]}"""
                )
                url.contains(":streamGenerateContent") -> sseResponse(
                    req,
                    listOf("""{"candidates":[{"content":{"parts":[{"text":"Hello Avinash!"}]}}]}""")
                )
                else -> jsonResponse(req, 404, "{}")
            }
        }
        val geminiService = GeminiService(client)
        val connService = GeminiConnectionService(
            geminiClient = client,
            resolveKey = { settingsService.resolveActiveApiKey() },
            getSelectedModel = { "gemini-2.5-flash" }
        )
        val conversation = ConversationService(
            context = context,
            aiServiceRegistry = AIServiceRegistry(listOf(geminiService)),
            settingsService = settingsService,
            memoryService = memoryService,
            commandRouter = CommandRouter(),
            voiceService = voiceService,
            geminiConnectionService = connService
        )
        conversation.clearConversation()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        // Before testConnection succeeds, status is NOT_CONFIGURED -> chat emits error without calling stream
        conversation.sendMessage("Hi Mikasa")
        repeat(20) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(25)
        }
        val firstAssistant = conversation.messages.value.lastOrNull { it.role == MessageRole.ASSISTANT }
        assertEquals(MessageStatus.ERROR, firstAssistant?.status)

        // Save key, verify real connection -> CONNECTED -> chat succeeds
        settingsService.saveGeminiApiKey("AQ.ValidChatKey1234567890")
        val diag = connService.testConnection()
        assertEquals(GeminiConnectionStatus.CONNECTED, diag.status)
        conversation.sendMessage("Hi Mikasa again")
        repeat(30) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (conversation.messages.value.lastOrNull { it.role == MessageRole.ASSISTANT }?.status == MessageStatus.SENT) {
                return@repeat
            }
            kotlinx.coroutines.delay(30)
        }
        val secondAssistant = conversation.messages.value.lastOrNull { it.role == MessageRole.ASSISTANT }
        assertEquals(MessageStatus.SENT, secondAssistant?.status)
        assertEquals("Hello Avinash!", secondAssistant?.content)
        voiceService.release()
    }
}
