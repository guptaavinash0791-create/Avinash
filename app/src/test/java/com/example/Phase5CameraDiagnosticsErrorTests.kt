package com.example

import com.example.managers.MikasaAnimationController
import com.example.managers.MikasaAvatarAnimState
import com.example.services.BackoffPolicy
import com.example.services.CameraFrameThrottler
import com.example.services.DiagnosticFixAction
import com.example.services.DiagnosticStatus
import com.example.services.DiagnosticsInputs
import com.example.services.DiagnosticsService
import com.example.services.GeminiClient
import com.example.services.IntentParser
import com.example.services.SmartSuggestionEngine
import com.example.services.VoiceService
import com.example.types.AIErrorType
import com.example.types.AIRequestConfig
import com.example.types.AssistantStatus
import com.example.types.CommandIntent
import com.example.types.GeminiConnectionStatus
import com.example.types.InlineImagePart
import com.example.types.Message
import com.example.types.MessageRole
import com.example.types.MessageStatus
import com.example.types.ResponseStyle
import com.example.types.WakeMicState
import com.example.types.WakeWordStatus
import com.example.utils.Constants
import com.example.utils.Helpers
import com.example.utils.MikasaError
import com.example.utils.MikasaErrorCategory
import com.example.utils.SpeechTextNormalizer
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class Phase5CameraDiagnosticsErrorTests {

    @Test
    fun `camera frame throttler enforces 2500ms interval and single in-flight lock`() {
        var fakeNow = 10_000L
        val throttler = CameraFrameThrottler(minIntervalMs = 2500L, nowMillis = { fakeNow })

        // First frame allowed
        assertTrue(throttler.canCaptureAutoFrame())
        assertTrue(throttler.tryBeginAnalysis(ignoreThrottle = false))
        assertTrue(throttler.isInFlight())

        // Overlapping request blocked while in flight (even with ignoreThrottle = true)
        assertFalse(throttler.tryBeginAnalysis(ignoreThrottle = false))
        assertFalse(throttler.tryBeginAnalysis(ignoreThrottle = true))
        assertFalse(throttler.canCaptureAutoFrame())

        // Finish first request -> still throttled until 2500ms elapse
        throttler.finishAnalysis()
        assertFalse(throttler.isInFlight())
        fakeNow += 1200L
        assertFalse(throttler.canCaptureAutoFrame())
        assertFalse(throttler.tryBeginAnalysis(ignoreThrottle = false))

        // Explicit manual capture bypasses cooldown when not in-flight
        assertTrue(throttler.tryBeginAnalysis(ignoreThrottle = true))
        throttler.finishAnalysis()

        // After >=2500ms, auto frame is allowed again
        fakeNow += 2500L
        assertTrue(throttler.canCaptureAutoFrame())
        assertTrue(throttler.tryBeginAnalysis(ignoreThrottle = false))

        throttler.reset()
        assertFalse(throttler.isInFlight())
        assertTrue(throttler.canCaptureAutoFrame())
    }

    @Test
    fun `gemini client emits inlineData image specs both on fresh turn and when user prompt already in history`() {
        val client = GeminiClient()
        val image = InlineImagePart(mimeType = "image/jpeg", base64Data = "YWJjMTIz")
        val config = AIRequestConfig(
            modelId = "gemini-2.5-flash",
            temperature = 0.5f,
            maxOutputTokens = 512,
            systemInstruction = "Describe truthfully",
            enableWebSearch = false,
            inlineImages = listOf(image)
        )

        // Case 1: User message not yet appended to history
        val freshTurns = client.buildContentTurnSpecs(
            history = emptyList(),
            userPrompt = "What is in this photo?",
            config = config
        )
        assertEquals(1, freshTurns.size)
        assertEquals("user", freshTurns[0].role)
        assertEquals("What is in this photo?", freshTurns[0].text)
        assertEquals(1, freshTurns[0].inlineImages.size)
        assertEquals("image/jpeg", freshTurns[0].inlineImages[0].mimeType)
        assertEquals("YWJjMTIz", freshTurns[0].inlineImages[0].base64Data)

        // Case 2: Current user message already appended at tail of history (bug fix regression test)
        val historyWithCurrentUser = listOf(
            Message(
                role = MessageRole.USER,
                content = "Is photo ko explain karo",
                status = MessageStatus.SENT
            )
        )
        val existingTurns = client.buildContentTurnSpecs(
            history = historyWithCurrentUser,
            userPrompt = "Is photo ko explain karo",
            config = config
        )
        assertEquals(1, existingTurns.size)
        assertEquals("user", existingTurns[0].role)
        assertEquals("Is photo ko explain karo", existingTurns[0].text)
        assertEquals(1, existingTurns[0].inlineImages.size)
        assertEquals("image/jpeg", existingTurns[0].inlineImages[0].mimeType)
        assertEquals("YWJjMTIz", existingTurns[0].inlineImages[0].base64Data)
    }

    @Test
    fun `backoff policy computes exponential delays and excludes cancellation and 4xx auth`() {
        assertEquals(500L, BackoffPolicy.computeDelayMs(0))
        assertEquals(1000L, BackoffPolicy.computeDelayMs(1))
        assertEquals(2000L, BackoffPolicy.computeDelayMs(2))
        assertEquals(4000L, BackoffPolicy.computeDelayMs(3))
        assertEquals(4000L, BackoffPolicy.computeDelayMs(5))

        assertTrue(BackoffPolicy.isRetryableHttpStatus(408))
        assertTrue(BackoffPolicy.isRetryableHttpStatus(429))
        assertTrue(BackoffPolicy.isRetryableHttpStatus(500))
        assertTrue(BackoffPolicy.isRetryableHttpStatus(503))
        assertFalse(BackoffPolicy.isRetryableHttpStatus(400))
        assertFalse(BackoffPolicy.isRetryableHttpStatus(401))
        assertFalse(BackoffPolicy.isRetryableHttpStatus(403))
        assertFalse(BackoffPolicy.isRetryableHttpStatus(404))
        assertFalse(BackoffPolicy.isRetryableHttpStatus(null))

        assertTrue(BackoffPolicy.isRetryableThrowable(IOException("reset")))
        assertTrue(BackoffPolicy.isRetryableThrowable(SocketTimeoutException("timeout")))
        assertFalse(BackoffPolicy.isRetryableThrowable(CancellationException("cancelled")))
        assertFalse(BackoffPolicy.isRetryableThrowable(IllegalArgumentException("bad")))
    }

    @Test
    fun `mikasa error maps categories cleanly, rethrows cancellation, and redacts keys`() {
        val timeout = MikasaError.fromThrowable(SocketTimeoutException("read timed out"))
        assertEquals(MikasaErrorCategory.TIMEOUT_ERROR, timeout.category)
        assertTrue(timeout.isRetryable)

        val net = MikasaError.fromThrowable(UnknownHostException("generativelanguage.googleapis.com"))
        assertEquals(MikasaErrorCategory.NETWORK_ERROR, net.category)
        assertTrue(net.isRetryable)

        val perm = MikasaError.fromThrowable(SecurityException("CAMERA denied"))
        assertEquals(MikasaErrorCategory.PERMISSION_ERROR, perm.category)
        assertFalse(perm.isRetryable)

        val auth = MikasaError.fromAIError(AIErrorType.INVALID_API_KEY, "Invalid key")
        assertEquals(MikasaErrorCategory.AUTHENTICATION_ERROR, auth.category)
        assertFalse(auth.isRetryable)

        val rateLimited = MikasaError.fromGeminiStatus(GeminiConnectionStatus.QUOTA_ERROR, "Quota")
        assertEquals(MikasaErrorCategory.API_ERROR, rateLimited.category)
        assertTrue(rateLimited.isRetryable)

        val redacted = Helpers.redactSensitiveKeys("Request failed with AIzaSyTestSecretKey1234567890abcdefg")
        assertFalse(redacted.contains("AIzaSyTestSecretKey1234567890abcdefg"))

        try {
            MikasaError.fromThrowable(CancellationException("job cancelled"))
            fail("Expected CancellationException to be rethrown")
        } catch (_: CancellationException) {
            // Expected
        }
    }

    @Test
    fun `speech text normalizer suppresses raw and fenced json payloads`() {
        assertEquals(
            "",
            SpeechTextNormalizer.normalizeForSpeech("""{"intent":"FLASHLIGHT","value":"ON"}""")
        )
        assertEquals(
            "",
            SpeechTextNormalizer.normalizeForSpeech("```json\n{\"intent\":\"OPEN_APP\",\"appName\":\"YouTube\"}\n```")
        )

        val mixed = SpeechTextNormalizer.normalizeForSpeech(
            "Flashlight on kar rahi hoon {\"intent\":\"FLASHLIGHT\",\"value\":\"ON\"} abhi."
        )
        assertFalse(mixed.contains("intent"))
        assertFalse(mixed.contains("FLASHLIGHT"))
        assertTrue(mixed.contains("Flashlight on kar rahi hoon"))
    }

    @Test
    fun `mikasa animation controller supports all 9 avatar states including camera success and error`() {
        val controller = MikasaAnimationController()

        assertEquals(
            MikasaAvatarAnimState.CALM_IDLE,
            controller.deriveAvatarAnimState(AssistantStatus.ONLINE)
        )
        assertEquals(
            MikasaAvatarAnimState.PASSIVE_WAKE_LISTENING,
            controller.deriveAvatarAnimState(AssistantStatus.ONLINE, WakeMicState.WAKE_WORD_LISTENING)
        )
        assertEquals(
            MikasaAvatarAnimState.AWAKE_TRIGGERED,
            controller.deriveAvatarAnimState(AssistantStatus.ONLINE, WakeMicState.WAKE_WORD_DETECTED)
        )
        assertEquals(
            MikasaAvatarAnimState.COMMAND_LISTENING,
            controller.deriveAvatarAnimState(AssistantStatus.LISTENING)
        )
        assertEquals(
            MikasaAvatarAnimState.THINKING,
            controller.deriveAvatarAnimState(AssistantStatus.THINKING)
        )
        assertEquals(
            MikasaAvatarAnimState.SPEAKING,
            controller.deriveAvatarAnimState(AssistantStatus.SPEAKING)
        )
        assertEquals(
            MikasaAvatarAnimState.CAMERA_ACTIVE,
            controller.deriveAvatarAnimState(AssistantStatus.ONLINE, isCameraActive = true)
        )
        assertEquals(
            MikasaAvatarAnimState.SUCCESS,
            controller.deriveAvatarAnimState(AssistantStatus.ONLINE, isSuccess = true)
        )
        assertEquals(
            MikasaAvatarAnimState.ERROR,
            controller.deriveAvatarAnimState(AssistantStatus.ONLINE, isSuccess = true, hasError = true)
        )

        val cameraSpec = controller.computeVisualSpec(
            status = AssistantStatus.ONLINE,
            animationsEnabled = true,
            isCameraActive = true
        )
        assertEquals(MikasaAvatarAnimState.CAMERA_ACTIVE, cameraSpec.animState)
        assertTrue(cameraSpec.shouldAnimatePulse)
        assertTrue(cameraSpec.showWakeAura)

        val reducedMotionSpec = controller.computeVisualSpec(
            status = AssistantStatus.ONLINE,
            animationsEnabled = false,
            isSuccess = true
        )
        assertFalse(reducedMotionSpec.shouldAnimatePulse)
        assertEquals(1f, reducedMotionSpec.targetScale)
    }

    @Test
    fun `intent parser classifies camera vision and visual question phrases`() {
        val parser = IntentParser()

        assertEquals(CommandIntent.OPEN_CAMERA_VISION, parser.parse("Open camera").intent)
        assertEquals(CommandIntent.OPEN_CAMERA_VISION, parser.parse("Mikasa, camera kholo").intent)
        assertEquals(CommandIntent.OPEN_CAMERA_VISION, parser.parse("Open camera vision").intent)

        assertEquals(CommandIntent.ANALYZE_CAMERA, parser.parse("What do you see?").intent)
        assertEquals(CommandIntent.ANALYZE_CAMERA, parser.parse("Is camera me kya hai?").intent)
        assertEquals(CommandIntent.ANALYZE_CAMERA, parser.parse("Explain this image").intent)
        assertEquals(CommandIntent.ANALYZE_CAMERA, parser.parse("Read this text").intent)
        assertEquals(CommandIntent.ANALYZE_CAMERA, parser.parse("Mikasa, dekho ye kya hai").intent)
    }

    @Test
    fun `smart suggestion engine adapts to camera active and youtube active contexts`() {
        val engine = SmartSuggestionEngine()

        val camChips = engine.generateContextualChips(history = emptyList(), isCameraActive = true)
        assertTrue(camChips.any { it.id == "cam_see" })
        assertTrue(camChips.any { it.id == "cam_read" })

        val ytChips = engine.generateContextualChips(history = emptyList(), isYouTubeActive = true)
        assertTrue(ytChips.any { it.id == "yt_pause" })
        assertTrue(ytChips.any { it.id == "yt_notes" })
    }

    @Test
    fun `voice service suppresses duplicate transcripts inside 1800ms window`() {
        assertTrue(
            VoiceService.shouldIgnoreDuplicateTranscript(
                previousNormalized = "open youtube",
                currentNormalized = "open youtube",
                elapsedMs = 600L
            )
        )
        assertFalse(
            VoiceService.shouldIgnoreDuplicateTranscript(
                previousNormalized = "open youtube",
                currentNormalized = "open youtube",
                elapsedMs = 2200L
            )
        )
        assertFalse(
            VoiceService.shouldIgnoreDuplicateTranscript(
                previousNormalized = "open youtube",
                currentNormalized = "open settings",
                elapsedMs = 300L
            )
        )
    }

    @Test
    fun `diagnostics service evaluates all 13 subsystems with accurate PASS WARNING FAILED counts`() {
        val allPassInputs = DiagnosticsInputs(
            hasApiKey = true,
            geminiStatus = GeminiConnectionStatus.CONNECTED,
            selectedModel = "gemini-2.5-flash",
            geminiStatusMessage = "Connected",
            isOnline = true,
            hasMicHardware = true,
            hasMicPermission = true,
            isSpeechRecognitionAvailable = true,
            isTtsAvailable = true,
            ttsVoicesCount = 6,
            activeTtsEngineLabel = "Google TTS",
            voiceEnabled = true,
            hasCameraHardware = true,
            hasCameraPermission = true,
            wakeWordEnabled = true,
            wakeWordStatus = WakeWordStatus.READY,
            isWakeServiceRunning = true,
            isBatteryOptimizationIgnored = true,
            isAccessibilityEnabled = true,
            launchableAppsCount = 42,
            requiredPermissionsGranted = 2,
            requiredPermissionsTotal = 2,
            optionalPermissionsGranted = 4,
            optionalPermissionsTotal = 4,
            postNotificationsGranted = true,
            hasUiSettingsLoaded = true
        )
        val passReport = DiagnosticsService.evaluateAllSubsystems(allPassInputs)
        assertEquals(13, passReport.items.size)
        assertEquals(13, passReport.passCount)
        assertEquals(0, passReport.warningCount)
        assertEquals(0, passReport.failedCount)

        val degradedInputs = allPassInputs.copy(
            hasApiKey = false,
            geminiStatus = GeminiConnectionStatus.NOT_CONFIGURED,
            isOnline = false,
            hasMicPermission = false,
            hasCameraPermission = false,
            isAccessibilityEnabled = false,
            wakeWordEnabled = false,
            isWakeServiceRunning = false,
            requiredPermissionsGranted = 0,
            requiredPermissionsTotal = 2
        )
        val degradedReport = DiagnosticsService.evaluateAllSubsystems(degradedInputs)
        assertEquals(13, degradedReport.items.size)
        assertTrue(degradedReport.failedCount >= 4)
        assertTrue(degradedReport.warningCount >= 2)
        assertEquals(
            DiagnosticFixAction.OPEN_CAMERA_VISION,
            degradedReport.items.first { it.id == "camera" }.fixAction
        )
        assertEquals(
            DiagnosticFixAction.OPEN_SETTINGS,
            degradedReport.items.first { it.id == "gemini_api" }.fixAction
        )

        val micMissing = DiagnosticsService.evaluateMicrophone(
            hasMicHardware = true,
            hasMicPermission = false,
            isSpeechAvail = true
        )
        assertEquals(DiagnosticStatus.FAILED, micMissing.status)

        val camMissingPerm = DiagnosticsService.evaluateCamera(
            hasCameraHardware = true,
            hasCameraPermission = false
        )
        assertEquals(DiagnosticStatus.WARNING, camMissingPerm.status)

        val camNoHw = DiagnosticsService.evaluateCamera(
            hasCameraHardware = false,
            hasCameraPermission = false
        )
        assertEquals(DiagnosticStatus.FAILED, camNoHw.status)
    }

    @Test
    fun `system instruction toggles visual input honesty flag accurately`() {
        val textOnly = Constants.buildSystemInstruction(
            assistantName = "Mikasa",
            preferredUserName = "Avinash",
            responseStyle = ResponseStyle.BALANCED,
            memoryContext = "",
            hasVisualInput = false
        )
        assertTrue(textOnly.contains("hasVisualInput=false"))
        assertFalse(textOnly.contains("hasVisualInput=true"))

        val withVision = Constants.buildSystemInstruction(
            assistantName = "Mikasa",
            preferredUserName = "Avinash",
            responseStyle = ResponseStyle.BALANCED,
            memoryContext = "",
            hasVisualInput = true
        )
        assertTrue(withVision.contains("CAMERA & VISUAL VISION HONESTY"))
        assertTrue(withVision.contains("hasVisualInput=true"))
        assertTrue(withVision.contains("kabhi pretend mat karo"))
    }
}
