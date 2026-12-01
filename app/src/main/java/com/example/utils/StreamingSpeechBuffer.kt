package com.example.utils

import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight conversational emotion/prosody cue derived from sentence punctuation and phrasing.
 * Adjustments are intentionally subtle so Android TTS stays warm and natural without exaggerated pitch swings.
 */
enum class VoiceEmotionTone(
    val pitchOffset: Float,
    val rateOffset: Float,
    val pauseAfterMs: Long
) {
    NEUTRAL(pitchOffset = 0.0f, rateOffset = 0.0f, pauseAfterMs = 110L),
    HAPPY(pitchOffset = 0.03f, rateOffset = 0.03f, pauseAfterMs = 120L),
    SAD(pitchOffset = -0.03f, rateOffset = -0.04f, pauseAfterMs = 180L),
    EXCITED(pitchOffset = 0.05f, rateOffset = 0.05f, pauseAfterMs = 100L),
    CALM(pitchOffset = -0.01f, rateOffset = -0.02f, pauseAfterMs = 150L),
    CURIOUS(pitchOffset = 0.02f, rateOffset = 0.01f, pauseAfterMs = 140L),
    CONFIDENT(pitchOffset = 0.0f, rateOffset = 0.01f, pauseAfterMs = 130L),
    CARING(pitchOffset = 0.01f, rateOffset = -0.02f, pauseAfterMs = 160L),
    SERIOUS(pitchOffset = -0.03f, rateOffset = -0.03f, pauseAfterMs = 150L),
    PLAYFUL(pitchOffset = 0.04f, rateOffset = 0.03f, pauseAfterMs = 110L),
    SURPRISED(pitchOffset = 0.06f, rateOffset = 0.04f, pauseAfterMs = 90L),
    MOTIVATIONAL(pitchOffset = 0.03f, rateOffset = 0.02f, pauseAfterMs = 130L)
}

data class VoiceProsodySpec(
    val tone: VoiceEmotionTone,
    val effectivePitch: Float,
    val effectiveRate: Float,
    val pauseAfterMs: Long
)

object EmotionalProsodyAnalyzer {

    private val happyMarkers = Regex("""(?i)\b(great|awesome|badhiya|shabash|yay|welcome|happy|congrats|perfect|amazing|bilkul|zaroor|wah|lovely|mast)\b""")
    private val sadMarkers = Regex("""(?i)\b(sorry|maaf|chinta|pareshan|sad|upset|tension|disappointed|hurt|ronaa|takleef)\b""")
    private val excitedMarkers = Regex("""(?i)\b(wow|incredible|amazing|fantastic|omg|super|bhai|fire|let's go|dhamaal)\b""")
    private val calmMarkers = Regex("""(?i)\b(relax|breathe|aram|shanti|peace|calm|quiet|take care|rest|sab theek)\b""")
    private val confidentMarkers = Regex("""(?i)\b(definitely|surely|guarantee|expert|obviously|certain|trust|master|pakka)\b""")
    private val caringMarkers = Regex("""(?i)\b(samajh sakti|samajh rahi|meri fikar|khayal|take care|support|always here|tere sath)\b""")
    private val seriousMarkers = Regex("""(?i)\b(warning|careful|security|error|failed|caution|important|dhyan|alert|never|authorized|permission)\b""")
    private val playfulMarkers = Regex("""(?i)\b(haha|lol|funny|majak|joke|mastii|prank|cute|chutkule)\b""")
    private val surprisedMarkers = Regex("""(?i)\b(really|kya|sach mein|unbelievable|arey|ohh|whoa)\b""")
    private val motivationalMarkers = Regex("""(?i)\b(you can do it|believe|jeet|success|champion|mehnat|goal|unstoppable|koshish)\b""")

    fun analyze(
        sentence: String,
        basePitch: Float,
        baseRate: Float
    ): VoiceProsodySpec {
        val trimmed = sentence.trim()
        val tone = when {
            trimmed.endsWith("?") -> VoiceEmotionTone.CURIOUS
            surprisedMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.SURPRISED
            excitedMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.EXCITED
            happyMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.HAPPY
            sadMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.SAD
            caringMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.CARING
            calmMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.CALM
            seriousMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.SERIOUS
            playfulMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.PLAYFUL
            motivationalMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.MOTIVATIONAL
            confidentMarkers.containsMatchIn(trimmed) -> VoiceEmotionTone.CONFIDENT
            trimmed.endsWith("!") -> VoiceEmotionTone.EXCITED
            else -> VoiceEmotionTone.NEUTRAL
        }
        return VoiceProsodySpec(
            tone = tone,
            effectivePitch = (basePitch + tone.pitchOffset).coerceIn(0.65f, 1.45f),
            effectiveRate = (baseRate + tone.rateOffset).coerceIn(0.65f, 1.55f),
            pauseAfterMs = tone.pauseAfterMs
        )
    }
}

/**
 * Pure-Kotlin incremental sentence extractor for streamed LLM responses.
 *
 * Buffers token deltas as they arrive and emits complete, natural sentences immediately
 * so TTS can start speaking the opening sentence while remaining sentences are still streaming.
 * Safely defers fenced code blocks and avoids breaking abbreviations (`Dr.`, `e.g.`) or decimals (`3.14`).
 */
class StreamingSpeechBuffer(
    private val minSentenceChars: Int = 18,
    private val maxClauseRunChars: Int = 150
) {
    private val pending = StringBuilder()

    fun append(deltaText: String): List<String> {
        if (deltaText.isEmpty()) return emptyList()
        pending.append(deltaText)
        return drainCompletedSegments(flushAll = false)
    }

    fun flush(): List<String> {
        return drainCompletedSegments(flushAll = true)
    }

    fun clear() {
        pending.clear()
    }

    fun snapshot(): String = pending.toString()

    private fun drainCompletedSegments(flushAll: Boolean): List<String> {
        val emitted = mutableListOf<String>()
        while (pending.isNotEmpty()) {
            val current = pending.toString()
            // Wait until an open fenced code block closes unless flushing at stream end
            val fenceCount = countCodeFences(current)
            if (!flushAll && fenceCount % 2 == 1) {
                break
            }

            if (flushAll) {
                val remainder = current.trim()
                pending.clear()
                if (remainder.isNotBlank()) {
                    emitted.add(remainder)
                }
                break
            }

            val splitIndex = findNaturalSplitIndex(current)
            if (splitIndex <= 0) {
                break
            }

            val slice = current.substring(0, splitIndex).trim()
            pending.delete(0, splitIndex)
            if (slice.isNotBlank()) {
                emitted.add(slice)
            }
        }
        return emitted
    }

    private fun findNaturalSplitIndex(text: String): Int {
        var inCodeFence = false
        var i = 0
        while (i < text.length) {
            if (text.startsWith("```", startIndex = i)) {
                inCodeFence = !inCodeFence
                i += 3
                continue
            }
            if (!inCodeFence) {
                val ch = text[i]
                // Double newline paragraph boundary
                if (ch == '\n' && i + 1 < text.length && text[i + 1] == '\n') {
                    val candidate = text.substring(0, i).trim()
                    if (candidate.length >= minSentenceChars) {
                        return i + 2
                    }
                }
                // Sentence-ending punctuation followed by whitespace or newline
                if ((ch == '.' || ch == '!' || ch == '?' || ch == '।') &&
                    i + 1 < text.length &&
                    text[i + 1].isWhitespace()
                ) {
                    if (ch == '.' && isDecimalOrAbbreviation(text, i)) {
                        i++
                        continue
                    }
                    val candidate = text.substring(0, i + 1).trim()
                    if (candidate.length >= minSentenceChars) {
                        return i + 1
                    }
                }
                // Long clause fallback on comma/semicolon so long unpunctuated streams don't stall TTS
                if ((ch == ',' || ch == ';' || ch == '\n') &&
                    i >= maxClauseRunChars &&
                    i + 1 < text.length &&
                    text[i + 1].isWhitespace()
                ) {
                    return i + 1
                }
            }
            i++
        }
        return -1
    }

    private fun isDecimalOrAbbreviation(text: String, dotIndex: Int): Boolean {
        val prev = text.getOrNull(dotIndex - 1)
        val next = text.getOrNull(dotIndex + 1)
        if (prev != null && prev.isDigit() && next != null && next.isDigit()) {
            return true
        }
        // Look back at the word ending at dotIndex
        var wordStart = dotIndex - 1
        while (wordStart >= 0 && text[wordStart].isLetterOrDigit()) {
            wordStart--
        }
        val token = text.substring(wordStart + 1, dotIndex + 1).lowercase(Locale.US)
        if (token in ABBREVIATIONS) return true
        // Single-letter initials or e.g. / i.e.
        if (token.length == 2 && token[0].isLetter() && dotIndex >= 2 && text[dotIndex - 2] == '.') {
            return true
        }
        return false
    }

    private fun countCodeFences(text: String): Int {
        var count = 0
        var idx = 0
        while (true) {
            val found = text.indexOf("```", startIndex = idx)
            if (found < 0) break
            count++
            idx = found + 3
        }
        return count
    }

    companion object {
        private val ABBREVIATIONS = setOf(
            "dr.", "mr.", "mrs.", "ms.", "prof.", "sr.", "jr.", "vs.", "etc.", "eg.", "ie.", "no.", "st."
        )
    }
}

/**
 * Monotonic speech turn token guard so rapid double-requests or interrupts
 * never allow stale queued chunks or callbacks from a cancelled turn to speak.
 */
class VoiceTurnQueueController {
    private val generator = AtomicLong(0L)

    @Volatile
    private var activeTurnId: Long = 0L

    fun beginTurn(): Long {
        val next = generator.incrementAndGet()
        activeTurnId = next
        return next
    }

    fun cancelActiveTurn() {
        generator.incrementAndGet()
        activeTurnId = 0L
    }

    fun currentTurnId(): Long = activeTurnId

    fun isTurnActive(turnId: Long): Boolean = turnId > 0L && activeTurnId == turnId
}
