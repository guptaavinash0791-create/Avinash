package com.example

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.android.apps.AppLaunchOutcome
import com.example.android.apps.AppLauncherService
import com.example.android.apps.YouTubeService
import com.example.android.device.BrightnessService
import com.example.android.device.DeviceInfoService
import com.example.android.device.FlashlightService
import com.example.android.device.NetworkInfoService
import com.example.android.location.LocationService
import com.example.android.media.MediaControlService
import com.example.android.notifications.NotificationAccessManager
import com.example.android.permissions.AndroidPermissionManager
import com.example.android.phone.PhoneActionService
import com.example.domain.commands.ActionConfirmationService
import com.example.domain.commands.CommandExecutor
import com.example.screens.SettingsScreen
import com.example.services.AndroidTextToSpeechService
import com.example.services.AndroidWakeWordService
import com.example.services.CommandRouter
import com.example.services.ContextManager
import com.example.services.DefaultPhraseWakeWordEngine
import com.example.services.ElevenLabsTTSService
import com.example.services.IntentParser
import com.example.services.MemoryStore
import com.example.services.SessionMemoryService
import com.example.services.SpeechRecognitionService
import com.example.services.TextToSpeechService
import com.example.services.VoiceService
import com.example.types.AppSettings
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.ElevenLabsDiagnostics
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.MicPermissionState
import com.example.types.SystemVoiceProfile
import com.example.types.TestVoiceStatus
import com.example.types.VoiceLanguage
import com.example.types.VoiceProviderType
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSettings
import com.example.types.WakeWordSensitivityLevel
import com.example.types.WakeWordStatus
import com.example.ui.theme.MikasaAITheme
import com.example.utils.SpeechTextNormalizer
import com.example.viewmodel.MikasaViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4VoiceWakeAccessibilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application
    private lateinit var context: Context

    @Before
    fun setup() {
        application = ApplicationProvider.getApplicationContext()
        context = application
    }

    @Test
    fun `AndroidTextToSpeechService ranks female natural voices higher and detects per-sentence script`() {
        val femaleIndian = AndroidTextToSpeechService.scoreVoiceName(
            name = "en-in-x-enc-female-local",
            localeTag = "en-IN",
            quality = 400,
            isNetwork = false
        )
        val maleForeign = AndroidTextToSpeechService.scoreVoiceName(
            name = "en-gb-x-enb-male-network",
            localeTag = "en-GB",
            quality = 300,
            isNetwork = true
        )
        assertTrue(femaleIndian > maleForeign)

        val ttsService = AndroidTextToSpeechService(context)
        ttsService.setLanguage(VoiceLanguage.AUTO)
        assertEquals("hi-IN", ttsService.resolveLocaleForSentence("नमस्ते अविनाश, मैं मिकासा हूँ।"))
        assertEquals("en-IN", ttsService.resolveLocaleForSentence("Main YouTube open kar rahi hoon."))
        assertEquals("en-US", ttsService.resolveLocaleForSentence("Hello Avinash, opening YouTube."))
        ttsService.release()
    }

    @Test
    fun `SpeechTextNormalizer strips decorative anime hearts stars markdown urls and emojis`() {
        val raw = "Hey Avinash ♡ ★ Check **this** `code()` at https://example.com 😊"
        val cleaned = SpeechTextNormalizer.normalizeForSpeech(raw, applyPronunciationAndPauseRules = false)
        assertFalse(cleaned.contains("♡"))
        assertFalse(cleaned.contains("★"))
        assertFalse(cleaned.contains("😊"))
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("https://"))
        assertTrue(cleaned.contains("Hey Avinash"))
    }

    @Test
    fun `VoiceService uses System Voice as primary and recovers to COMPLETED when ElevenLabs fails`() {
        val fakeTts = FakeSystemTtsService(available = true)
        val fakeSpeech = FakeSpeechService(available = true)
        val wakeService = AndroidWakeWordService(
            context = context,
            startForegroundServiceAction = {},
            stopServiceAction = {}
        )
        val voiceService = VoiceService(
            context = context,
            ttsService = fakeTts,
            speechService = fakeSpeech,
            wakeWordService = wakeService,
            elevenLabsService = ElevenLabsTTSService(context),
            resolveElevenLabsKey = { "" }
        )

        // Primary System Voice runTestMikasaVoice completes cleanly
        voiceService.runTestMikasaVoice(
            sentence = "Hello Avinash, System Voice is active.",
            voiceSettings = VoiceSettings(
                voiceEnabled = true,
                voiceProvider = VoiceProviderType.SYSTEM
            )
        )
        assertEquals(VoiceProviderType.SYSTEM, voiceService.runtimeState.value.activeProvider)
        assertEquals(TestVoiceStatus.COMPLETED, voiceService.runtimeState.value.testVoiceStatus)
        assertEquals("Hello Avinash, System Voice is active.", fakeTts.lastSpokenText)

        // Optional ElevenLabs without valid key must NEVER remain stuck in ERROR when System TTS works
        voiceService.runTestMikasaVoice(
            sentence = "Fallback test sentence",
            voiceSettings = VoiceSettings(
                voiceEnabled = true,
                voiceProvider = VoiceProviderType.ELEVENLABS
            ),
            apiKeyOverride = ""
        )
        Thread.sleep(100)
        assertEquals(VoiceProviderType.SYSTEM, voiceService.runtimeState.value.activeProvider)
        assertEquals(TestVoiceStatus.COMPLETED, voiceService.runtimeState.value.testVoiceStatus)
        assertEquals("Fallback test sentence", fakeTts.lastSpokenText)
        voiceService.release()
    }

    @Test
    fun `DefaultPhraseWakeWordEngine honors sensitivity tiers`() {
        val engine = DefaultPhraseWakeWordEngine()
        // Low requires full phrase match
        assertTrue(engine.matchesWakePhrase("Hey Mikasa open settings", "Hey Mikasa", WakeWordSensitivityLevel.LOW))
        assertFalse(engine.matchesWakePhrase("Mikasa open settings", "Hey Mikasa", WakeWordSensitivityLevel.LOW))

        // Medium allows common wake aliases
        assertTrue(engine.matchesWakePhrase("Ok Mikasa", "Hey Mikasa", WakeWordSensitivityLevel.MEDIUM))
        assertFalse(engine.matchesWakePhrase("Mikasa", "Hey Mikasa", WakeWordSensitivityLevel.MEDIUM))

        // High catches shorter / phonetic variants
        assertTrue(engine.matchesWakePhrase("Mikasha open YouTube", "Hey Mikasa", WakeWordSensitivityLevel.HIGH))
    }

    @Test
    fun `AndroidWakeWordService requires RECORD_AUDIO permission before starting foreground service`() {
        val shadowApp: ShadowApplication = shadowOf(application)
        shadowApp.denyPermissions(Manifest.permission.RECORD_AUDIO)

        var startedIntent: Intent? = null
        val wakeService = AndroidWakeWordService(
            context = context,
            startForegroundServiceAction = { startedIntent = it },
            stopServiceAction = {}
        )

        val deniedStart = wakeService.startListening()
        assertFalse(deniedStart)
        assertEquals(WakeWordStatus.MIC_PERMISSION_DENIED, wakeService.status.value)
        assertEquals(null, startedIntent)

        // Grant mic permission and verify testWakeWord triggers wake phrase flow
        shadowApp.grantPermissions(Manifest.permission.RECORD_AUDIO)
        val testMsg = wakeService.testWakeWord()
        assertTrue(testMsg.contains("Hey Mikasa"))
        assertEquals(WakeWordStatus.TRIGGERED, wakeService.status.value)
    }

    @Test
    fun `AppLauncherService dynamically discovers apps and disambiguates multiple matches via ContextManager`() = runBlocking {
        val shadowPm = shadowOf(context.packageManager)
        registerLaunchableApp(shadowPm, "com.example.notes.one", "Quick Notes", "QuickNotesActivity")
        registerLaunchableApp(shadowPm, "com.example.notes.two", "Work Notes", "WorkNotesActivity")
        registerLaunchableApp(shadowPm, "com.example.spotify", "Spotify", "SpotifyActivity")

        val launcher = AppLauncherService(context)
        val installed = launcher.getInstalledLaunchableApps()
        assertTrue(installed.any { it.packageName == "com.example.spotify" })

        val single = launcher.launchAppByName("Spotify")
        assertTrue(single is AppLaunchOutcome.Launched)
        assertEquals("com.example.spotify", (single as AppLaunchOutcome.Launched).packageName)

        val missing = launcher.launchAppByName("NonExistentAppXYZ")
        assertTrue(missing is AppLaunchOutcome.NotFound)

        val multi = launcher.launchAppByName("Notes")
        assertTrue(multi is AppLaunchOutcome.MultipleMatches)
        assertEquals(2, (multi as AppLaunchOutcome.MultipleMatches).candidates.size)

        // Test CommandRouter disambiguation turn
        val contextManager = ContextManager()
        val permManager = AndroidPermissionManager(context)
        val confirmationService = ActionConfirmationService()
        val memoryService = SessionMemoryService(context, MemoryStore(context, "test_disambig_mem.json"))
        val executor = CommandExecutor(
            permissionManager = permManager,
            appLauncherService = launcher,
            youTubeService = YouTubeService(context, launcher),
            mediaControlService = MediaControlService(context),
            locationService = LocationService(context, permManager),
            notificationAccessManager = NotificationAccessManager(permManager),
            confirmationService = confirmationService,
            memoryService = memoryService,
            flashlightService = FlashlightService(context),
            brightnessService = BrightnessService(context),
            networkInfoService = NetworkInfoService(context),
            deviceInfoService = DeviceInfoService(context),
            phoneActionService = PhoneActionService(context),
            contextManager = contextManager,
            preferredUserNameProvider = { "Avinash" }
        )
        val router = CommandRouter(
            commandExecutor = executor,
            contextManager = contextManager
        )

        val firstTurn = router.routeAndExecute("Open Notes")
        assertNotNull(firstTurn)
        assertTrue(firstTurn is CommandExecutionResult.ExecutedNatively)
        assertEquals(2, contextManager.state.value.pendingAppCandidates.size)

        val secondTurn = router.routeAndExecute("2")
        assertNotNull(secondTurn)
        assertTrue(secondTurn is CommandExecutionResult.ExecutedNatively)
        val secondText = (secondTurn as CommandExecutionResult.ExecutedNatively).message
        assertTrue(secondText.contains("Work Notes"))
        assertTrue(contextManager.state.value.pendingAppCandidates.isEmpty())
    }

    @Test
    fun `IntentParser parses structured JSON and new accessibility intents with safety confirmation`() = runBlocking {
        val parser = IntentParser()

        val jsonCmd = parser.parse("""{"intent": "OPEN_APP", "appName": "Calculator"}""")
        assertEquals(CommandIntent.OPEN_APP, jsonCmd.intent)
        assertEquals("Calculator", jsonCmd.targetEntity)

        val recents = parser.parse("Show recents apps")
        assertEquals(CommandIntent.RECENTS, recents.intent)

        val longPress = parser.parse("Long press on Settings")
        assertEquals(CommandIntent.LONG_PRESS, longPress.intent)
        assertEquals("Settings", longPress.targetEntity)

        val focusField = parser.parse("Focus text field")
        assertEquals(CommandIntent.FOCUS_FIELD, focusField.intent)

        val selectElem = parser.parse("Select Save button")
        assertEquals(CommandIntent.SELECT_ELEMENT, selectElem.intent)
        assertEquals("Save button", selectElem.targetEntity)

        // Verify LONG_PRESS triggers confirmation when confirmation toggle is enabled
        val confirmationService = ActionConfirmationService()
        val permManager = AndroidPermissionManager(context)
        val launcher = AppLauncherService(context)
        val memoryService = SessionMemoryService(context, MemoryStore(context, "test_json_confirm_mem.json"))
        val executor = CommandExecutor(
            permissionManager = permManager,
            appLauncherService = launcher,
            youTubeService = YouTubeService(context, launcher),
            mediaControlService = MediaControlService(context),
            locationService = LocationService(context, permManager),
            notificationAccessManager = NotificationAccessManager(permManager),
            confirmationService = confirmationService,
            memoryService = memoryService,
            flashlightService = FlashlightService(context),
            brightnessService = BrightnessService(context),
            networkInfoService = NetworkInfoService(context),
            deviceInfoService = DeviceInfoService(context),
            phoneActionService = PhoneActionService(context),
            isConfirmationEnabledProvider = { true }
        )
        val result = executor.execute(longPress)
        assertTrue(result is CommandExecutionResult.ConfirmationRequired)
    }

    @Test
    fun `SettingsScreen renders System Voice Test Wake Word sensitivity chips and Enable Accessibility button`() {
        var testVoiceClicked = false
        var stopSpeakingClicked = false
        var testWakeClicked = false
        var selectedSensitivity = 0.65f
        var enableAccessibilityClicked = false

        composeTestRule.setContent {
            MikasaAITheme(darkTheme = false) {
                SettingsScreen(
                    settings = AppSettings(
                        voiceEnabled = true,
                        voiceProvider = VoiceProviderType.SYSTEM,
                        wakeWordEnabled = true,
                        wakeWordSensitivity = selectedSensitivity
                    ),
                    geminiDiagnostics = GeminiConnectionDiagnostics(),
                    voiceRuntimeState = VoiceRuntimeState(
                        micPermission = MicPermissionState.GRANTED,
                        wakeWordStatus = WakeWordStatus.LISTENING,
                        isWakeWordActive = true
                    ),
                    elevenLabsDiagnostics = ElevenLabsDiagnostics(),
                    onBack = {},
                    onSaveApiKey = {},
                    onClearApiKey = {},
                    onTestGeminiConnection = {},
                    onModelChange = {},
                    onTemperatureChange = {},
                    onVoiceEnabledChange = {},
                    onVoiceLanguageChange = {},
                    onSelectVoiceId = {},
                    onPreviewVoice = {},
                    onSpeechSpeedPresetChange = {},
                    onSpeechSpeedChange = {},
                    onPitchChange = {},
                    onVolumeChange = {},
                    onAutoSpeakChange = {},
                    onHandsFreeChange = {},
                    onTestVoice = { testVoiceClicked = true },
                    onStopSpeaking = { stopSpeakingClicked = true },
                    onWakeWordSensitivityChange = { selectedSensitivity = it },
                    onWakePhraseChange = {},
                    onWakeWordSetupClick = {},
                    onTestWakeWord = { testWakeClicked = true },
                    isAccessibilityEnabled = false,
                    installedAppsCount = 14,
                    canWriteSettings = false,
                    hasFlashlightHardware = true,
                    onOpenAccessibilitySettings = { enableAccessibilityClicked = true },
                    onRefreshPermissions = {},
                    onDarkModeChange = {},
                    onAccentThemeChange = {},
                    onAnimationsChange = {},
                    onAssistantNameChange = {},
                    onPreferredUserNameChange = {},
                    onResponseStyleChange = {},
                    onMemoryEnabledChange = {},
                    onOpenMemory = {},
                    onOpenPermissions = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("test_voice_button"))
        composeTestRule.onNodeWithTag("test_voice_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(testVoiceClicked)

        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("stop_speaking_button"))
        composeTestRule.onNodeWithTag("stop_speaking_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(stopSpeakingClicked)

        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("wake_sensitivity_high"))
        composeTestRule.onNodeWithTag("wake_sensitivity_high").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(WakeWordSensitivityLevel.HIGH.score, selectedSensitivity, 0.01f)

        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("test_wake_word_button"))
        composeTestRule.onNodeWithTag("test_wake_word_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(testWakeClicked)

        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("enable_accessibility_button"))
        composeTestRule.onNodeWithTag("enable_accessibility_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(enableAccessibilityClicked)
    }

    @Test
    fun `MikasaViewModel initializes safely without NullPointerException on main thread`() {
        val vm = MikasaViewModel(application)
        assertNotNull(vm.smartControlSnapshot.value)
        assertNotNull(vm.settings.value)
        vm.refreshSmartControlSnapshot("Verified")
        assertEquals("Verified", vm.smartControlSnapshot.value.lastControlFeedback)
    }

    private fun registerLaunchableApp(
        shadowPm: org.robolectric.shadows.ShadowPackageManager,
        pkgName: String,
        label: String,
        activityName: String
    ) {
        val appInfo = ApplicationInfo().apply {
            packageName = pkgName
            nonLocalizedLabel = label
        }
        val actInfo = ActivityInfo().apply {
            packageName = pkgName
            name = "$pkgName.$activityName"
            applicationInfo = appInfo
            nonLocalizedLabel = label
        }
        val pkgInfo = PackageInfo().apply {
            packageName = pkgName
            applicationInfo = appInfo
            activities = arrayOf(actInfo)
        }
        shadowPm.installPackage(pkgInfo)

        val resolveInfo = ResolveInfo().apply {
            activityInfo = actInfo
            nonLocalizedLabel = label
        }
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkgName)
        }
        shadowPm.addResolveInfoForIntent(launcherIntent, resolveInfo)

        val globalLauncherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        shadowPm.addResolveInfoForIntent(globalLauncherIntent, resolveInfo)
    }
}

private class FakeSystemTtsService(
    available: Boolean
) : TextToSpeechService {
    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking
    private val _isPaused = MutableStateFlow(false)
    override val isPaused: StateFlow<Boolean> = _isPaused
    private val _isAvailable = MutableStateFlow(available)
    override val isAvailable: StateFlow<Boolean> = _isAvailable
    private val _canResume = MutableStateFlow(false)
    override val canResume: StateFlow<Boolean> = _canResume
    private val _availableVoices = MutableStateFlow(
        listOf(SystemVoiceProfile("en-in-female", "English (India) • Natural", "en-IN"))
    )
    override val availableVoices: StateFlow<List<SystemVoiceProfile>> = _availableVoices

    var lastSpokenText: String? = null

    override fun speak(text: String, onFinished: (() -> Unit)?) {
        lastSpokenText = text
        _isSpeaking.value = false
        onFinished?.invoke()
    }

    override fun stop() {
        _isSpeaking.value = false
    }

    override fun pause() = Unit
    override fun resume() = Unit
    override fun setVoice(voiceId: String) = Unit
    override fun setLanguage(language: VoiceLanguage) = Unit
    override fun setRate(rate: Float) = Unit
    override fun setPitch(pitch: Float) = Unit
    override fun setVolume(volume: Float) = Unit
    override fun refreshVoices() = Unit
    override fun release() = Unit
}

private class FakeSpeechService(
    private val available: Boolean
) : SpeechRecognitionService {
    private val _isListening = MutableStateFlow(false)
    override val isListening: StateFlow<Boolean> = _isListening
    private val _partialTranscript = MutableStateFlow("")
    override val partialTranscript: StateFlow<String> = _partialTranscript
    private val _rmsAmplitude = MutableStateFlow(0f)
    override val rmsAmplitude: StateFlow<Float> = _rmsAmplitude

    override fun isAvailable(): Boolean = available
    override fun startListening(
        language: VoiceLanguage,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) = Unit

    override fun stopListening() = Unit
    override fun cancel() = Unit
    override fun createFallbackRecognizerIntent(language: VoiceLanguage): Intent = Intent()
    override fun release() = Unit
}
