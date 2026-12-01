package com.example

import com.example.managers.VoiceActivityDetectorEngine
import com.example.services.AndroidTextToSpeechService
import com.example.services.GeminiLiveService
import com.example.types.AppSettings
import com.example.types.MikasaVoiceProfile
import com.example.types.VoiceLanguage
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState
import com.example.utils.EmotionalProsodyAnalyzer
import com.example.utils.LanguageDetector
import com.example.utils.SpeechTextNormalizer
import com.example.utils.StreamingSpeechBuffer
import com.example.utils.VoiceEmotionTone
import com.example.utils.VoiceTurnQueueController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceConversationUpgradeTest {

    @Test
    fun `streaming speech buffer emits completed sentences immediately while buffering tail`() {
        val buffer = StreamingSpeechBuffer(minSentenceChars = 15)

        val step1 = buffer.append("Haan Avinash, main ")
        assertTrue(step1.isEmpty())

        val step2 = buffer.append("ready hoon! Batao ")
        assertEquals(listOf("Haan Avinash, main ready hoon!"), step2)

        val step3 = buffer.append("aaj hum kya build karein? ")
        assertEquals(listOf("Batao aaj hum kya build karein?"), step3)

        val step4 = buffer.append("Done.")
        assertTrue(step4.isEmpty())
        assertEquals(listOf("Done."), buffer.flush())
        assertTrue(buffer.snapshot().isEmpty())
    }

    @Test
    fun `streaming speech buffer preserves abbreviations decimals and open fenced code blocks`() {
        val buffer = StreamingSpeechBuffer(minSentenceChars = 12)

        val abbrevChunk = buffer.append("Dr. Sharma tested version 3.14 yesterday. ")
        assertEquals(listOf("Dr. Sharma tested version 3.14 yesterday."), abbrevChunk)

        val openFence = buffer.append("Here is code:\n```kotlin\nval x = 1.0. ")
        assertTrue(openFence.isEmpty())

        val closedFence = buffer.append("\n```\nThat works nicely. ")
        assertEquals(1, closedFence.size)
        assertTrue(closedFence.first().contains("```kotlin"))
        assertTrue(closedFence.first().contains("That works nicely."))
    }

    @Test
    fun `emotional prosody analyzer applies subtle natural shifts for question happy calm serious`() {
        val curious = EmotionalProsodyAnalyzer.analyze("Kya tum ready ho?", 1.0f, 1.0f)
        assertEquals(VoiceEmotionTone.CURIOUS, curious.tone)
        assertTrue(curious.effectivePitch > 1.0f)

        val happy = EmotionalProsodyAnalyzer.analyze("Awesome, bilkul badhiya hai!", 1.0f, 1.0f)
        assertEquals(VoiceEmotionTone.HAPPY, happy.tone)
        assertTrue(happy.effectiveRate >= 1.0f)

        val empathetic = EmotionalProsodyAnalyzer.analyze("Koi baat nahi, take care, main samajh rahi hoon.", 1.0f, 1.0f)
        assertEquals(VoiceEmotionTone.CARING, empathetic.tone)
        assertTrue(empathetic.effectiveRate < 1.0f)

        val serious = EmotionalProsodyAnalyzer.analyze("Security warning: check permission.", 1.0f, 1.0f)
        assertEquals(VoiceEmotionTone.SERIOUS, serious.tone)
        assertTrue(serious.pauseAfterMs >= 130L)
    }

    @Test
    fun `turn queue controller invalidates earlier turns on rapid double requests and cancel`() {
        val controller = VoiceTurnQueueController()
        val turn1 = controller.beginTurn()
        assertTrue(controller.isTurnActive(turn1))

        val turn2 = controller.beginTurn()
        assertFalse(controller.isTurnActive(turn1))
        assertTrue(controller.isTurnActive(turn2))

        controller.cancelActiveTurn()
        assertFalse(controller.isTurnActive(turn2))
        assertEquals(0L, controller.currentTurnId())
    }

    @Test
    fun `vad engine ignores quiet noise and triggers playback barge-in after sustained speech frames`() {
        val vad = VoiceActivityDetectorEngine(
            minSpeechFrames = 3,
            playbackBargeInFrames = 3,
            triggerCooldownMs = 1000L
        )
        val silentFrame = ShortArray(320) { 120 }
        repeat(5) { idx ->
            val d = vad.processFrame(silentFrame, silentFrame.size, isPlaybackActive = true, nowMs = idx * 60L)
            assertFalse(d.speechTriggered)
            assertFalse(d.inSpeechSegment)
        }

        val loudSpeechFrame = ShortArray(320) { 3200 }
        val d1 = vad.processFrame(loudSpeechFrame, loudSpeechFrame.size, isPlaybackActive = true, nowMs = 2000L)
        val d2 = vad.processFrame(loudSpeechFrame, loudSpeechFrame.size, isPlaybackActive = true, nowMs = 2060L)
        val d3 = vad.processFrame(loudSpeechFrame, loudSpeechFrame.size, isPlaybackActive = true, nowMs = 2120L)
        assertFalse(d1.speechTriggered)
        assertFalse(d2.speechTriggered)
        assertTrue(d3.speechTriggered)

        // Within cooldown window, immediate next sustained frames should not re-trigger
        val d4 = vad.processFrame(loudSpeechFrame, loudSpeechFrame.size, isPlaybackActive = true, nowMs = 2200L)
        val d5 = vad.processFrame(loudSpeechFrame, loudSpeechFrame.size, isPlaybackActive = true, nowMs = 2260L)
        val d6 = vad.processFrame(loudSpeechFrame, loudSpeechFrame.size, isPlaybackActive = true, nowMs = 2320L)
        assertFalse(d4.speechTriggered)
        assertFalse(d5.speechTriggered)
        assertFalse(d6.speechTriggered)
    }

    @Test
    fun `pcm normalized amplitude accurately reflects silence versus spoken audio`() {
        val silentPcm = ByteArray(64) { 0 }
        assertEquals(0f, GeminiLiveService.computeNormalizedAmplitude(silentPcm), 0.0001f)

        // 16-bit little-endian sample = 6000 (0x70, 0x17)
        val activePcm = ByteArray(64)
        for (i in activePcm.indices step 2) {
            activePcm[i] = 0x70
            activePcm[i + 1] = 0x17
        }
        val amp = GeminiLiveService.computeNormalizedAmplitude(activePcm)
        assertTrue(amp in 0.4f..1.0f)
    }

    @Test
    fun `speech normalizer strips emojis markdown urls json and preserves natural hindi hinglish`() {
        val raw = "✨ Bilkul! **Main ready hai** 🚀 Check [Guide](https://example.com/docs) 👍"
        val spoken = SpeechTextNormalizer.normalizeForSpeech(raw)
        assertFalse(spoken.contains("✨"))
        assertFalse(spoken.contains("🚀"))
        assertFalse(spoken.contains("https://"))
        assertFalse(spoken.contains("**"))
        assertTrue(spoken.contains("Main ready hoon"))

        val respectful = SpeechTextNormalizer.normalizeForSpeech("Aap kaise hain?")
        assertTrue(respectful.contains("hain"))

        val jsonOnly = """{"intent": "OPEN_YOUTUBE", "query": "lofi"}"""
        assertFalse(SpeechTextNormalizer.hasSpeakableContent(jsonOnly))
        assertEquals("", SpeechTextNormalizer.normalizeForSpeech(jsonOnly))
    }

    @Test
    fun `language detector handles hindi english and hinglish auto detection`() {
        val hi = LanguageDetector.detect("नमस्ते अविनश, आज क्या प्लान है?", VoiceLanguage.AUTO)
        assertEquals("hi-IN", hi.localeTag)

        val en = LanguageDetector.detect("Please explain coroutine cancellation cleanly.", VoiceLanguage.AUTO)
        assertEquals("en-US", en.localeTag)

        val hinglish = LanguageDetector.detect("Haan yaar, aaj coding karte hain", VoiceLanguage.AUTO)
        assertEquals("en-IN", hinglish.localeTag)
    }

    @Test
    fun `barge-in setting and interrupted session state propagate cleanly`() {
        val defaults = AppSettings()
        assertTrue(defaults.interruptMikasaEnabled)
        assertTrue(defaults.toVoiceSettings().interruptMikasaEnabled)

        val disabled = defaults.copy(interruptMikasaEnabled = false)
        assertFalse(disabled.toVoiceSettings().interruptMikasaEnabled)

        val rt = VoiceRuntimeState(sessionState = VoiceSessionState.INTERRUPTED, bargeInEnabled = true)
        assertEquals(VoiceSessionState.INTERRUPTED, rt.sessionState)
        assertTrue(rt.sessionState.statusMessage.isNotBlank())
    }

    @Test
    fun `tts voice scorer ranks female hindi and english voices above male voices and avoids hid male bug`() {
        val hiFemaleA = AndroidTextToSpeechService.scoreVoiceName("hi-in-x-hia-local", "hi-IN")
        val hiFemaleC = AndroidTextToSpeechService.scoreVoiceName("hi-in-x-hic-local", "hi-IN")
        val hiMaleD = AndroidTextToSpeechService.scoreVoiceName("hi-in-x-hid-local", "hi-IN")
        val hiMaleB = AndroidTextToSpeechService.scoreVoiceName("hi-in-x-hib-local", "hi-IN")

        assertTrue("hi-in-x-hia-local must outrank hi-in-x-hid-local", hiFemaleA > hiMaleD)
        assertTrue("hi-in-x-hic-local must outrank hi-in-x-hib-local", hiFemaleC > hiMaleB)

        val enFemaleC = AndroidTextToSpeechService.scoreVoiceName("en-in-x-enc-local", "en-IN")
        val enMaleB = AndroidTextToSpeechService.scoreVoiceName("en-in-x-enb-local", "en-IN")
        assertTrue("en-in-x-enc-local must outrank en-in-x-enb-local", enFemaleC > enMaleB)

        MikasaVoiceProfile.entries.forEach { profile ->
            assertTrue(
                "Profile ${profile.name} pitch ${profile.pitch} should stay in natural range 0.95..1.06",
                profile.pitch in 0.95f..1.06f
            )
        }
    }
}
