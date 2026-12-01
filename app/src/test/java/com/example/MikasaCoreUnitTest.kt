package com.example

import com.example.services.CommandRouter
import com.example.services.GeminiService
import com.example.services.Phase2WakeWordService
import com.example.types.AIErrorType
import com.example.types.AIRequestConfig
import com.example.types.AIStreamEvent
import com.example.types.CommandActionStatus
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.SpeechSpeedPreset
import com.example.types.WakeWordStatus
import com.example.utils.Constants
import com.example.utils.Helpers
import com.example.utils.MarkdownBlock
import com.example.utils.MarkdownParser
import com.example.utils.VoiceTextCleaner
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MikasaCoreUnitTest {

    private val parser = com.example.services.IntentParser()
    private val router = CommandRouter()

    @Test
    fun `unsupported close app returns honest unavailable message and reminder routes in phase 4`() {
        val reminder = router.route("Mujhe kal 7 baje padhai yaad dilana") as CommandExecutionResult.HandledByAI
        assertEquals(CommandIntent.CREATE_REMINDER, reminder.intent)
        assertEquals(CommandActionStatus.SUPPORTED, reminder.actionStatus)

        val closeApp = router.route("Close YouTube") as CommandExecutionResult.UnsupportedInPhase1
        assertEquals(CommandIntent.CLOSE_SUPPORTED_APP, closeApp.intent)
        assertEquals(CommandActionStatus.UNSUPPORTED, closeApp.actionStatus)
        assertTrue(closeApp.message.contains(Constants.UNSUPPORTED_COMMAND_MESSAGE))
    }

    @Test
    fun `intent parser classifies phase 3 phone and media commands accurately`() {
        val insta = parser.parse("Instagram kholo aur reel chalao")
        assertEquals(CommandIntent.OPEN_INSTAGRAM, insta.intent)

        val yt = parser.parse("Open YouTube")
        assertEquals(CommandIntent.PLAY_YOUTUBE, yt.intent)

        val music = parser.parse("Play Arijit Singh songs")
        assertEquals(CommandIntent.MEDIA_PLAY, music.intent)

        val wa = parser.parse("WhatsApp par Rahul ko message bhejo")
        assertEquals(CommandIntent.SEND_WHATSAPP_MESSAGE, wa.intent)
        assertEquals("Rahul", wa.targetEntity)
        assertTrue(wa.intent.requiresConfirmation)
    }

    @Test
    fun `coding help routes to AI handler with SUPPORTED status`() {
        val result = router.route("Kotlin me palindrome function likho")
        assertTrue(result is CommandExecutionResult.HandledByAI)
        val handled = result as CommandExecutionResult.HandledByAI
        assertEquals(CommandIntent.CODING_HELP, handled.intent)
        assertEquals(CommandActionStatus.SUPPORTED, handled.actionStatus)
    }

    @Test
    fun `missing api key emits localized setup prompt`() = runBlocking {
        val service = GeminiService()
        val events = service.streamChatReply(
            history = emptyList(),
            userPrompt = "Hello Mikasa",
            config = AIRequestConfig("gemini-2.5-flash", 0.7f, 512, "System"),
            apiKey = ""
        ).toList()

        assertEquals(1, events.size)
        val err = events.first() as AIStreamEvent.Error
        assertEquals(AIErrorType.MISSING_API_KEY, err.type)
        assertEquals(Constants.ERROR_MISSING_API_KEY, err.userFriendlyMessage)
    }

    @Test
    fun `sensitive data detector catches api keys and passwords`() {
        assertTrue(Helpers.containsSensitiveData("My key is AIzaSyDummyKeyValue1234567890"))
        assertTrue(Helpers.containsSensitiveData("password: mySecretPass123"))
        assertFalse(Helpers.containsSensitiveData("Mujhe morning 7 baje study karna pasand hai"))
    }

    @Test
    fun `markdown parser extracts headings bullets and code blocks`() {
        val sample = """
            ## Kotlin Sample
            - Fast
            - Safe

            ```kotlin
            fun greet() = println("Hi Avinash")
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parse(sample)
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.text == "Kotlin Sample" })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem && it.text == "Fast" })
        val codeBlock = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().first()
        assertEquals("kotlin", codeBlock.language)
        assertTrue(codeBlock.code.contains("Hi Avinash"))
    }

    @Test
    fun `voice text cleaner strips emojis markdown urls and code fences`() {
        val raw = "Good morning Avinash 😊!! Check **this** `code` at https://example.com\n```kotlin\nval x = 1\n```"
        val cleaned = VoiceTextCleaner.cleanForSpeech(raw)

        assertFalse(cleaned.contains("😊"))
        assertFalse(cleaned.contains("https://"))
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("```"))
        assertTrue(cleaned.startsWith("Good morning Avinash"))
    }

    @Test
    fun `wake word service remains honest about phase 3 native requirement`() {
        val wakeService = Phase2WakeWordService()
        assertFalse(wakeService.isSupportedInCurrentPhase)
        assertFalse(wakeService.startListening())
        wakeService.setWakePhrase("Hey Mikasa")
        val info = wakeService.requestSetupInfo()
        assertEquals(WakeWordStatus.UNSUPPORTED_BACKGROUND, wakeService.status.value)
        assertTrue(info.contains("Phase 3"))
    }

    @Test
    fun `speech speed preset maps rates properly`() {
        assertEquals(SpeechSpeedPreset.SLOW, SpeechSpeedPreset.fromRate(0.8f))
        assertEquals(SpeechSpeedPreset.NORMAL, SpeechSpeedPreset.fromRate(1.0f))
        assertEquals(SpeechSpeedPreset.FAST, SpeechSpeedPreset.fromRate(1.25f))
    }
}
