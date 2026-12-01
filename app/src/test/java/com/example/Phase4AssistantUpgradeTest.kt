package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
import com.example.android.permissions.PermissionDomain
import com.example.android.phone.PhoneActionService
import com.example.domain.commands.ActionConfirmationService
import com.example.domain.commands.CommandExecutor
import com.example.services.CommandRouter
import com.example.services.ContextManager
import com.example.services.IntentParser
import com.example.services.MemoryStore
import com.example.services.SessionMemoryService
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.CommandSafetyTier
import com.example.types.MemoryType
import com.example.types.VoiceLanguage
import com.example.utils.LanguageDetector
import com.example.utils.SpeechTextNormalizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4AssistantUpgradeTest {

    private lateinit var context: Context
    private lateinit var contextManager: ContextManager
    private lateinit var confirmationService: ActionConfirmationService
    private lateinit var memoryService: SessionMemoryService
    private var phoneControlEnabled = true
    private var mediaControlEnabled = true
    private var canWriteSettings = false
    private lateinit var commandRouter: CommandRouter

    @Before
    fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        contextManager = ContextManager()
        confirmationService = ActionConfirmationService()
        memoryService = SessionMemoryService(context, MemoryStore(context, "test_phase4_upgrade_mem.json"))
        memoryService.clearMemories()
        phoneControlEnabled = true
        mediaControlEnabled = true
        canWriteSettings = false

        val permManager = AndroidPermissionManager(context, canWriteSettingsProvider = { canWriteSettings })
        val appLauncher = AppLauncherService(context)
        val executor = CommandExecutor(
            permissionManager = permManager,
            appLauncherService = appLauncher,
            youTubeService = YouTubeService(context, appLauncher),
            mediaControlService = MediaControlService(context),
            locationService = LocationService(context, permManager),
            notificationAccessManager = NotificationAccessManager(permManager),
            confirmationService = confirmationService,
            memoryService = memoryService,
            flashlightService = FlashlightService(context),
            brightnessService = BrightnessService(context, canWriteSettingsProvider = { canWriteSettings }),
            networkInfoService = NetworkInfoService(context),
            deviceInfoService = deviceInfoService(context),
            phoneActionService = PhoneActionService(context),
            contextManager = contextManager,
            isPhoneControlEnabledProvider = { phoneControlEnabled },
            isMediaControlEnabledProvider = { mediaControlEnabled },
            preferredUserNameProvider = { "Avinash" }
        )
        commandRouter = CommandRouter(
            commandExecutor = executor,
            contextManager = contextManager
        )
    }

    private fun deviceInfoService(ctx: Context) = DeviceInfoService(ctx)

    @Test
    fun `SpeechTextNormalizer fixes singular hai vs hain without breaking plural or respectful forms`() {
        assertEquals("Kaise hai?", SpeechTextNormalizer.normalizeForSpeech("Kaise hai?"))
        assertEquals("Sab theek hai.", SpeechTextNormalizer.normalizeForSpeech("Sab theek hai."))
        assertEquals("Ye kya hai?", SpeechTextNormalizer.normalizeForSpeech("Ye kya hai?"))
        assertEquals("Main tumhari help karti hoon.", SpeechTextNormalizer.normalizeForSpeech("Main tumhari help karti hoon."))

        // Respectful & plural "hain" preserved
        assertEquals("Aap kaise hain?", SpeechTextNormalizer.normalizeForSpeech("Aap kaise hain?"))
        assertEquals("Parents ghar par hain.", SpeechTextNormalizer.normalizeForSpeech("Parents ghar par hain."))
        assertEquals("Woh log ready hain.", SpeechTextNormalizer.normalizeForSpeech("Woh log ready hain."))

        // Grammar error corrections
        assertEquals("Main ready hoon.", SpeechTextNormalizer.normalizeForSpeech("Main ready hai."))
        assertEquals("Ye kya hai?", SpeechTextNormalizer.normalizeForSpeech("Ye kya hain?"))
        assertEquals("Sab theek hai.", SpeechTextNormalizer.normalizeForSpeech("Sab theek hain."))

        // Emoji + pause smoothing without losing visible meaning
        val warm = SpeechTextNormalizer.normalizeForSpeech("Bilkul Avinash 😊 Main help karti hoon!")
        assertFalse(warm.contains("😊"))
        assertTrue(warm.contains("Bilkul Avinash,"))
        assertTrue(warm.contains("main help karti hoon"))
    }

    @Test
    fun `LanguageDetector accurately identifies scripts and reports honest ElevenLabs support`() {
        val bn = LanguageDetector.detect("হ্যালো অবিনাশ", VoiceLanguage.AUTO)
        assertEquals("bn-IN", bn.localeTag)
        assertEquals(null, bn.elevenLabsLanguageCode) // Honest: not claiming ElevenLabs native support when unverified

        val ta = LanguageDetector.detect("வணக்கம் நண்பா", VoiceLanguage.AUTO)
        assertEquals("ta-IN", ta.localeTag)
        assertEquals("ta", ta.elevenLabsLanguageCode)

        val other = LanguageDetector.detect("Hello", VoiceLanguage.OTHER, "es-ES")
        assertEquals("es-ES", other.localeTag)
        assertEquals("es", other.elevenLabsLanguageCode)
    }

    @Test
    fun `IntentParser strips Hey Mikasa prefix and maps hardware, phone, swipe, and memory intents`() {
        val parser = IntentParser()

        val insta = parser.parse("Hey Mikasa, Instagram kholo.")
        assertEquals(CommandIntent.OPEN_INSTAGRAM, insta.intent)
        assertEquals(CommandSafetyTier.SAFE, insta.intent.safetyTier)

        val flashOn = parser.parse("Flashlight on karo.")
        assertEquals(CommandIntent.FLASHLIGHT_ON, flashOn.intent)

        val flashOff = parser.parse("Flashlight off karo.")
        assertEquals(CommandIntent.FLASHLIGHT_OFF, flashOff.intent)

        val brightDown = parser.parse("Brightness thodi kam kar do")
        assertEquals(CommandIntent.BRIGHTNESS_DOWN, brightDown.intent)

        val wifi = parser.parse("WiFi connected hai kya?")
        assertEquals(CommandIntent.NETWORK_INFO, wifi.intent)

        val battery = parser.parse("Battery kitni hai?")
        assertEquals(CommandIntent.BATTERY_INFO, battery.intent)

        val swipe = parser.parse("Screen par neeche swipe karo.")
        assertEquals(CommandIntent.SCREEN_SWIPE, swipe.intent)

        val call = parser.parse("Rahul ko call karo")
        assertEquals(CommandIntent.PHONE_CALL, call.intent)
        assertEquals("Rahul", call.targetEntity)
        assertEquals(CommandSafetyTier.CONFIRM_REQUIRED, call.intent.safetyTier)

        val memQuery = parser.parse("What do you remember about me?")
        assertEquals(CommandIntent.SEARCH_MEMORY, memQuery.intent)
    }

    @Test
    fun `ContextManager resolves YouTube follow-up music command cleanly`() = runBlocking {
        // Opening YouTube sets active context
        val ytResult = commandRouter.routeAndExecute("Open YouTube")
        assertTrue(ytResult is CommandExecutionResult.ExecutedNatively)
        assertTrue(contextManager.isYouTubeContextActive())

        // Next turn "Play my music" resolves to YouTubeMusic context
        val musicResult = commandRouter.routeAndExecute("Play my music")
        assertTrue(musicResult is CommandExecutionResult.ExecutedNatively)
        assertTrue((musicResult as CommandExecutionResult.ExecutedNatively).message.contains("YouTube", ignoreCase = true))
    }

    @Test
    fun `Brightness, Swipe, Flashlight, Network, Call confirmation, and Toggles handle Android restrictions honestly`() = runBlocking {
        // Brightness requires WRITE_SETTINGS when denied, and executes when granted
        canWriteSettings = false
        val brightRes = commandRouter.routeAndExecute("Brightness kam karo")
        assertTrue(brightRes is CommandExecutionResult.PermissionRequired)
        assertEquals(PermissionDomain.WRITE_SETTINGS.name, (brightRes as CommandExecutionResult.PermissionRequired).permissionDomainName)

        canWriteSettings = true
        val brightGrantedRes = commandRouter.routeAndExecute("Brightness kam karo")
        assertTrue(brightGrantedRes is CommandExecutionResult.ExecutedNatively)

        // Swipe requires Accessibility permission
        val swipeRes = commandRouter.routeAndExecute("Screen par neeche swipe karo")
        assertTrue(swipeRes is CommandExecutionResult.PermissionRequired)
        assertEquals(PermissionDomain.ACCESSIBILITY.name, (swipeRes as CommandExecutionResult.PermissionRequired).permissionDomainName)

        // Flashlight on Robolectric (no flash hardware) returns honest unsupported instead of faking success
        val flashRes = commandRouter.routeAndExecute("Flashlight on karo")
        assertTrue(flashRes is CommandExecutionResult.UnsupportedInPhase1)

        // Network & Battery execute cleanly
        val netRes = commandRouter.routeAndExecute("Internet connected hai?")
        assertTrue(netRes is CommandExecutionResult.ExecutedNatively)

        val batRes = commandRouter.routeAndExecute("Battery kitni hai?")
        assertTrue(batRes is CommandExecutionResult.ExecutedNatively)

        // Volume full executes cleanly
        val volRes = commandRouter.routeAndExecute("Volume full kar do")
        assertTrue(volRes is CommandExecutionResult.ExecutedNatively)

        // Call requires confirmation first
        val callRes = commandRouter.routeAndExecute("Rahul ko call karo")
        assertTrue(callRes is CommandExecutionResult.ConfirmationRequired)
        assertTrue((callRes as CommandExecutionResult.ConfirmationRequired).promptMessage.contains("Rahul ko call"))
        confirmationService.cancelPending()

        // Missing app gives honest personalized reply
        val missingApp = commandRouter.routeAndExecute("Open NonExistentApp99")
        assertTrue(missingApp is CommandExecutionResult.UnsupportedInPhase1)
        assertTrue((missingApp as CommandExecutionResult.UnsupportedInPhase1).message.contains("Avinash"))

        // Settings toggle disables Phone & Media controls cleanly
        phoneControlEnabled = false
        val blockedOpen = commandRouter.routeAndExecute("Open WhatsApp")
        assertTrue(blockedOpen is CommandExecutionResult.UnsupportedInPhase1)

        mediaControlEnabled = false
        val blockedVol = commandRouter.routeAndExecute("Volume badhao")
        assertTrue(blockedVol is CommandExecutionResult.UnsupportedInPhase1)

        // Memory query returns saved facts
        memoryService.addMemory(MemoryType.USER_PREFERENCE, "User prefers Hinglish.")
        val memRes = commandRouter.routeAndExecute("What do you remember about me?") as CommandExecutionResult.ExecutedNatively
        assertTrue(memRes.message.contains("Hinglish"))
    }
}
