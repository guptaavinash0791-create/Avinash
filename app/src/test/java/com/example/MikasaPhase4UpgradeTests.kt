package com.example

import com.example.domain.commands.ActionConfirmationService
import com.example.managers.MikasaAnimationController
import com.example.managers.MikasaAvatarAnimState
import com.example.managers.VoiceCommandRouter
import com.example.services.CommandRouter
import com.example.services.DefaultPhraseWakeWordEngine
import com.example.services.GeminiClient
import com.example.services.IntentParser
import com.example.services.WakeWordStateMachine
import com.example.services.WakeWordVadHelper
import com.example.types.AssistantStatus
import com.example.types.CommandActionStatus
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.MikasaVoiceProfile
import com.example.types.ResponseStyle
import com.example.types.WakeMicState
import com.example.types.WakeWordSensitivityLevel
import com.example.utils.Constants
import com.example.utils.SpeechTextNormalizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MikasaPhase4UpgradeTests {

    private val parser = IntentParser()
    private val wakeEngine = DefaultPhraseWakeWordEngine()

    @Test
    fun `wake word state machine remains stable across 10 consecutive cycles without lockups`() {
        val sm = WakeWordStateMachine()
        assertEquals(WakeMicState.IDLE, sm.state.value)

        sm.startWakeListening()
        assertEquals(WakeMicState.WAKE_WORD_LISTENING, sm.state.value)

        repeat(10) { cycle ->
            assertTrue("Cycle $cycle should accept wake trigger", sm.onWakePhraseDetected())
            assertEquals(WakeMicState.WAKE_WORD_DETECTED, sm.state.value)
            assertFalse("Duplicate rapid trigger must be ignored", sm.onWakePhraseDetected())

            sm.beginCommandListening()
            assertEquals(WakeMicState.COMMAND_LISTENING, sm.state.value)

            sm.beginProcessing()
            assertEquals(WakeMicState.PROCESSING, sm.state.value)

            sm.beginSpeaking()
            assertEquals(WakeMicState.SPEAKING, sm.state.value)

            sm.resumeWakeListening()
            assertEquals(WakeMicState.WAKE_WORD_LISTENING, sm.state.value)
        }

        sm.stop()
        assertEquals(WakeMicState.IDLE, sm.state.value)
    }

    @Test
    fun `wake word bounded hardware error retry stops after max consecutive errors`() {
        val sm = WakeWordStateMachine()
        sm.startWakeListening()

        assertTrue(sm.recordHardwareError())
        assertEquals(1, sm.consecutiveHardwareErrors)
        assertTrue(sm.recordHardwareError())
        assertEquals(2, sm.consecutiveHardwareErrors)
        assertFalse(sm.recordHardwareError())
        assertEquals(WakeMicState.IDLE, sm.state.value)

        assertTrue(
            WakeWordVadHelper.thresholdForSensitivity(WakeWordSensitivityLevel.HIGH) <
                WakeWordVadHelper.thresholdForSensitivity(WakeWordSensitivityLevel.MEDIUM)
        )
        assertTrue(
            WakeWordVadHelper.thresholdForSensitivity(WakeWordSensitivityLevel.MEDIUM) <
                WakeWordVadHelper.thresholdForSensitivity(WakeWordSensitivityLevel.LOW)
        )
        assertTrue(WakeWordVadHelper.computeRetryBackoffMs(2) >= 1200L)
    }

    @Test
    fun `wake engine matches hey mikasa and extracts trailing commands cleanly`() {
        assertTrue(wakeEngine.matchesWakePhrase("Hey Mikasa", "Hey Mikasa", WakeWordSensitivityLevel.MEDIUM))
        assertTrue(wakeEngine.matchesWakePhrase("Hey Mikasa open YouTube", "Hey Mikasa", WakeWordSensitivityLevel.MEDIUM))

        assertEquals("", wakeEngine.extractTrailingCommand("Hey Mikasa", "Hey Mikasa"))
        assertEquals("open YouTube", wakeEngine.extractTrailingCommand("Hey Mikasa, open YouTube", "Hey Mikasa"))
        assertEquals("turn on flashlight", wakeEngine.extractTrailingCommand("Ok Mikasa turn on flashlight", "Hey Mikasa"))
    }

    @Test
    fun `command parser and router handle phone controls, compound commands, and honest fallbacks`() = runBlocking {
        assertEquals(CommandIntent.PLAY_YOUTUBE, parser.parse("Open YouTube").intent)
        assertEquals(CommandIntent.OPEN_WHATSAPP, parser.parse("Open WhatsApp").intent)
        assertEquals(CommandIntent.FLASHLIGHT_ON, parser.parse("Turn on flashlight").intent)
        assertEquals(CommandIntent.FLASHLIGHT_OFF, parser.parse("Turn off flashlight").intent)
        assertEquals(CommandIntent.VOLUME_CONTROL, parser.parse("Increase volume").intent)
        assertEquals(CommandIntent.BRIGHTNESS_DOWN, parser.parse("Decrease brightness").intent)
        assertEquals(CommandIntent.HOME, parser.parse("Go home").intent)

        val router = CommandRouter(intentParser = parser)
        val compound = router.routeAndExecute("YouTube kholo aur mera music chalao.")
        assertTrue(compound is CommandExecutionResult.ExecutedNatively)

        val closeRes = router.route("Close YouTube")
        assertTrue(closeRes is CommandExecutionResult.UnsupportedInPhase1)

        val wifiRes = router.route("Turn on WiFi")
        assertTrue(wifiRes is CommandExecutionResult.UnsupportedInPhase1)
        assertEquals(CommandActionStatus.NEEDS_PERMISSION, wifiRes.actionStatus)
    }

    @Test
    fun `animation controller keeps idle avatar calm and activates sparkle on wake trigger`() {
        val controller = MikasaAnimationController()

        val idleSpec = controller.computeVisualSpec(
            status = AssistantStatus.ONLINE,
            wakeMicState = WakeMicState.IDLE,
            animationsEnabled = true
        )
        assertEquals(MikasaAvatarAnimState.CALM_IDLE, idleSpec.animState)
        assertFalse(idleSpec.shouldAnimatePulse)
        assertFalse(idleSpec.shouldAnimateHaloRotation)
        assertFalse(idleSpec.shouldFloatHero)
        assertFalse(idleSpec.showEyeSparkle)
        assertEquals(1f, idleSpec.targetScale, 0.001f)

        val wakeSpec = controller.computeVisualSpec(
            status = AssistantStatus.ONLINE,
            wakeMicState = WakeMicState.WAKE_WORD_DETECTED,
            animationsEnabled = true
        )
        assertEquals(MikasaAvatarAnimState.AWAKE_TRIGGERED, wakeSpec.animState)
        assertTrue(wakeSpec.showEyeSparkle)
        assertTrue(wakeSpec.shouldAnimatePulse)
        assertTrue(wakeSpec.targetScale > 1f)
    }

    @Test
    fun `smart ai brain prompt and web search grounding heuristic behave properly`() {
        val prompt = Constants.buildSystemInstruction(
            assistantName = "Mikasa",
            preferredUserName = "Avinash",
            responseStyle = ResponseStyle.BALANCED,
            memoryContext = ""
        )
        assertTrue(prompt.contains("Never fabricate facts"))
        assertTrue(prompt.contains("Mirror the user's language"))
        assertTrue(prompt.contains("Tum Mikasa ho"))
        assertTrue(prompt.contains("VOICE-FRIENDLY RESPONSE STYLE:"))
        assertTrue(prompt.contains("EMOTIONAL AWARENESS:"))

        assertTrue(GeminiClient.shouldUseWebSearch("What is the latest Android release today?", CommandIntent.GENERAL_CHAT))
        assertTrue(GeminiClient.shouldUseWebSearch("Search web for Kotlin Multiplatform news", CommandIntent.SEARCH_WEB))
        assertFalse(GeminiClient.shouldUseWebSearch("Write a Kotlin function to reverse a list", CommandIntent.CODING_HELP))
    }

    @Test
    fun `five female voice profiles and speech normalization remain distinct and clean`() {
        assertEquals(5, MikasaVoiceProfile.entries.size)
        val cleaned = SpeechTextNormalizer.normalizeForSpeech("Haan Avinash! 🚀 Check **this** https://example.com")
        assertFalse(cleaned.contains("🚀"))
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("https://"))
        assertTrue(cleaned.contains("Haan Avinash"))
    }

    @Test
    fun `smart smartphone control parser handles apps, brightness percent, multi-stream volume, quick settings, scroll edges, storage, and sara alias`() = runBlocking {
        // Sara & Mikasa wake aliases
        assertTrue(wakeEngine.matchesWakePhrase("Hey Sara open Chrome", "Hey Mikasa", WakeWordSensitivityLevel.MEDIUM))
        assertEquals("open Chrome", wakeEngine.extractTrailingCommand("Hey Sara, open Chrome", "Hey Mikasa"))

        val openChrome = parser.parse("Hey Sara, open Chrome.")
        assertEquals(CommandIntent.OPEN_APP, openChrome.intent)
        assertEquals("Chrome", openChrome.targetEntity)

        // Screen navigation & automation
        assertEquals(CommandIntent.SCREEN_TAP, parser.parse("Click Settings").intent)
        assertEquals("Settings", parser.parse("Click Settings").targetEntity)
        assertEquals(CommandIntent.SCREEN_TAP, parser.parse("Select the first result").intent)
        assertEquals("first result", parser.parse("Select the first result").targetEntity)
        assertEquals(CommandIntent.SCROLL_TO_EDGE, parser.parse("Go to the bottom").intent)
        assertEquals("BOTTOM", parser.parse("Go to the bottom").targetEntity)
        assertEquals(CommandIntent.SCROLL_TO_EDGE, parser.parse("Go to top").intent)
        assertEquals("TOP", parser.parse("Go to top").targetEntity)
        assertEquals(CommandIntent.NAVIGATE_FORWARD, parser.parse("Navigate forward").intent)

        // Brightness percentage & current reading
        val bright80 = parser.parse("Increase brightness to 80 percent")
        assertEquals(CommandIntent.BRIGHTNESS_SET, bright80.intent)
        assertEquals("80", bright80.targetEntity)
        assertEquals("READ", parser.parse("Current brightness").targetEntity)

        // Multi-stream volume & unmute
        val ring50 = parser.parse("Set ringtone volume to 50 percent")
        assertEquals(CommandIntent.VOLUME_CONTROL, ring50.intent)
        assertEquals("RINGTONE", ring50.targetEntity)
        assertEquals("50", ring50.messageBody)

        val unmuteNotif = parser.parse("Unmute notification volume")
        assertEquals(CommandIntent.VOLUME_CONTROL, unmuteNotif.intent)
        assertEquals("NOTIFICATION", unmuteNotif.targetEntity)

        // Quick Settings, Storage, Battery
        assertEquals(CommandIntent.QUICK_SETTINGS, parser.parse("Open Quick Settings").intent)
        assertEquals("QUICK_SETTINGS_PANEL", parser.parse("Open Quick Settings").targetEntity)
        assertEquals("NOTIFICATION_SHADE", parser.parse("Open notification shade").targetEntity)
        assertEquals(CommandIntent.STORAGE_INFO, parser.parse("How much storage is left?").intent)
        assertEquals(CommandIntent.BATTERY_INFO, parser.parse("How much battery is left?").intent)

        // VoiceCommandRouter leaves general chat to AI while executing actionable commands
        val router = CommandRouter(intentParser = parser)
        val voiceRouter = VoiceCommandRouter(router)
        assertEquals(null, voiceRouter.executeIfActionableSmartphoneCommand("Explain quantum computing simply"))
        val quickAction = voiceRouter.executeIfActionableSmartphoneCommand("Open Settings and scroll down")
        assertTrue(quickAction is CommandExecutionResult.ExecutedNatively)
    }

    @Test
    fun `action confirmation enforces security confirmation on financial or destructive commands`() {
        val confirmation = ActionConfirmationService()

        val payCmd = parser.parse("Click Pay now")
        assertTrue(confirmation.isFinancialOrSecuritySensitive(payCmd))
        assertTrue(confirmation.requiresConfirmation(payCmd))

        val otpCmd = parser.parse("Type OTP 1234")
        assertTrue(confirmation.isFinancialOrSecuritySensitive(otpCmd))
        assertTrue(confirmation.requiresConfirmation(otpCmd))

        val scrollCmd = parser.parse("Scroll down")
        assertFalse(confirmation.isFinancialOrSecuritySensitive(scrollCmd))
    }
}
