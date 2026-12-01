package com.example

import com.example.services.GeminiLiveService
import com.example.services.IntentParser
import com.example.types.AppSettings
import com.example.types.CommandIntent
import com.example.types.MikasaVoiceProfile
import com.example.types.VoiceProviderType
import com.example.types.VoiceSettings
import com.example.utils.SpeechTextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSpeechAndImageGenTest {

    private val parser = IntentParser()

    @Test
    fun `all five mikasa voice profiles have distinct metadata and valid presets`() {
        val profiles = MikasaVoiceProfile.entries
        assertEquals(5, profiles.size)
        assertEquals(5, profiles.map { it.title }.toSet().size)
        assertEquals(5, profiles.map { it.subtitle }.toSet().size)

        profiles.forEach { profile ->
            assertTrue("Pitch out of range for ${profile.name}", profile.pitch in 0.7f..1.5f)
            assertTrue("Rate out of range for ${profile.name}", profile.rate in 0.7f..1.5f)
            assertTrue("Blank liveVoiceName for ${profile.name}", profile.liveVoiceName.isNotBlank())
        }
    }

    @Test
    fun `intent parser classifies image and wallpaper prompts without breaking coding or youtube`() {
        val imagePrompts = listOf(
            "Generate an image of sunset",
            "Give me a cool wallpaper",
            "Wallpaper banao cyberpunk style",
            "Image banao",
            "Draw a cute anime cat"
        )
        imagePrompts.forEach { prompt ->
            val parsed = parser.parse(prompt)
            assertEquals("Expected GENERATE_IMAGE for '$prompt'", CommandIntent.GENERATE_IMAGE, parsed.intent)
        }

        assertEquals(CommandIntent.CODING_HELP, parser.parse("Write Kotlin code").intent)
        assertEquals(CommandIntent.PLAY_YOUTUBE, parser.parse("Open YouTube").intent)
    }

    @Test
    fun `gemini live buildBidiUrl trims api key and builds wss endpoint`() {
        val url = GeminiLiveService.buildBidiUrl("  AIzaTestKey1234567890  ")
        assertTrue(url.startsWith("wss://generativelanguage.googleapis.com/ws/"))
        assertTrue(url.contains("BidiGenerateContent"))
        assertTrue(url.endsWith("?key=AIzaTestKey1234567890"))
    }

    @Test
    fun `speech text normalizer strips emojis markdown and urls cleanly`() {
        assertEquals("Hey Avinash", SpeechTextNormalizer.normalizeForSpeech("Hey Avinash 👋😊"))

        val cleaned = SpeechTextNormalizer.normalizeForSpeech(
            "See [Guide](https://example.com) and **notes** https://openai.com 🚀\n```kotlin\nval x = 1\n```"
        )
        assertFalse(cleaned.contains("https://"))
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("🚀"))
        assertFalse(cleaned.contains("```"))
        assertTrue(cleaned.contains("Guide"))
        assertTrue(cleaned.contains("Code screen par diya gaya hai."))

        val hinglish = SpeechTextNormalizer.normalizeForSpeech("Main ready hai aur aap kaise hain?")
        assertTrue(hinglish.contains("Main ready hoon"))
        assertTrue(hinglish.contains("aap kaise hain?"))
    }

    @Test
    fun `app settings and voice settings use expected voice and speech defaults`() {
        val appDefaults = AppSettings()
        val voiceDefaults = VoiceSettings()

        assertEquals(VoiceProviderType.SYSTEM, appDefaults.voiceProvider)
        assertEquals(MikasaVoiceProfile.SOFT_GIRLFRIEND, appDefaults.selectedVoiceProfile)
        assertEquals(1.02f, appDefaults.voicePitch, 0.001f)
        assertEquals("", appDefaults.selectedTtsEngine)
        assertFalse(appDefaults.geminiLiveEnabled)

        assertEquals(VoiceProviderType.SYSTEM, voiceDefaults.voiceProvider)
        assertEquals(MikasaVoiceProfile.SOFT_GIRLFRIEND, voiceDefaults.selectedVoiceProfile)
        assertEquals(1.02f, voiceDefaults.pitch, 0.001f)
        assertEquals("", voiceDefaults.selectedTtsEngine)
        assertFalse(voiceDefaults.geminiLiveEnabled)
    }
}
