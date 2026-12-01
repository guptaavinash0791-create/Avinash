package com.example.managers

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Pure-JVM adaptive Voice Activity Detector (VAD) with separate thresholds for idle listening
 * vs playback-active barge-in so transient noises do not accidentally interrupt TTS.
 */
class VoiceActivityDetectorEngine(
    private val minSpeechFrames: Int = 3,
    private val playbackBargeInFrames: Int = 4,
    private val triggerCooldownMs: Long = 1400L
) {
    private var adaptiveNoiseFloor: Double = 320.0
    private var consecutiveSpeechFrames: Int = 0
    private var lastTriggerMs: Long = 0L

    fun reset() {
        adaptiveNoiseFloor = 320.0
        consecutiveSpeechFrames = 0
    }

    fun processFrame(
        samples: ShortArray,
        length: Int,
        isPlaybackActive: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): VadDecision {
        val rms = computeFrameRms(samples, length)
        val normalized = normalizeRms(rms)

        // When playback is active, demand noticeably stronger sustained voice energy than background floor
        val multiplier = if (isPlaybackActive) 2.9 else 2.0
        val floorBaseline = if (isPlaybackActive) 1350.0 else 650.0
        val effectiveThreshold = maxOf(floorBaseline, adaptiveNoiseFloor * multiplier)
        val requiredFrames = if (isPlaybackActive) playbackBargeInFrames else minSpeechFrames

        return if (rms >= effectiveThreshold) {
            consecutiveSpeechFrames += 1
            val cooldownElapsed = (nowMs - lastTriggerMs) >= triggerCooldownMs
            val triggered = consecutiveSpeechFrames >= requiredFrames && cooldownElapsed
            if (triggered) {
                lastTriggerMs = nowMs
                consecutiveSpeechFrames = 0
            }
            VadDecision(
                rms = rms,
                normalizedAmplitude = normalized,
                speechTriggered = triggered,
                inSpeechSegment = true
            )
        } else {
            consecutiveSpeechFrames = 0
            // Slowly adapt ambient noise floor during silence
            if (!isPlaybackActive || rms < adaptiveNoiseFloor * 1.4) {
                adaptiveNoiseFloor = (adaptiveNoiseFloor * 0.92 + rms * 0.08).coerceIn(180.0, 1800.0)
            }
            VadDecision(
                rms = rms,
                normalizedAmplitude = normalized,
                speechTriggered = false,
                inSpeechSegment = false
            )
        }
    }

    data class VadDecision(
        val rms: Double,
        val normalizedAmplitude: Float,
        val speechTriggered: Boolean,
        val inSpeechSegment: Boolean
    )

    companion object {
        fun computeFrameRms(samples: ShortArray, length: Int): Double {
            if (length <= 0 || samples.isEmpty()) return 0.0
            val count = length.coerceAtMost(samples.size)
            var sumSquares = 0.0
            for (i in 0 until count) {
                val s = samples[i].toDouble()
                sumSquares += s * s
            }
            return sqrt(sumSquares / count)
        }

        fun normalizeRms(rms: Double): Float {
            return (rms / 5500.0).toFloat().coerceIn(0f, 1f)
        }
    }
}

/**
 * Hardware Acoustic-Echo-Canceled (AEC) barge-in monitor for hands-free interruption during TTS playback.
 *
 * Honest Android hardware guard: acoustic barge-in during speaker TTS ONLY runs when the device's
 * AudioRecord + AcousticEchoCanceler is genuinely supported (`AcousticEchoCanceler.isAvailable()`).
 * On devices without hardware AEC, Mikasa skips passive speaker-loop mic monitoring to prevent
 * self-echo interruptions and relies on tap-to-interrupt (always active) or Gemini Live's native AEC pipeline.
 */
class AcousticBargeInMonitor(
    context: Context
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val vadEngine = VoiceActivityDetectorEngine()

    private val lock = Any()
    private var monitorJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null

    fun isHardwareAecSupported(): Boolean {
        return runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false)
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startIfSupported(onBargeInDetected: () -> Unit): Boolean {
        if (!hasMicPermission() || !isHardwareAecSupported()) {
            return false
        }
        stop()
        vadEngine.reset()

        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)
        val frameSamples = 960 // 60ms frame

        val recorder = synchronized(lock) {
            runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            }.getOrNull().also { audioRecord = it }
        } ?: return false

        val aec = runCatching {
            AcousticEchoCanceler.create(recorder.audioSessionId)?.apply {
                enabled = true
            }
        }.getOrNull()
        if (aec == null || !aec.enabled) {
            runCatching { aec?.release() }
            stop()
            return false
        }
        synchronized(lock) {
            echoCanceler = aec
        }

        monitorJob = scope.launch {
            val buffer = ShortArray(frameSamples)
            try {
                // Allow TTS playback start settle time so initial click doesn't self-trigger
                delay(280L)
                synchronized(lock) {
                    runCatching { recorder.startRecording() }
                }
                while (isActive) {
                    val read = runCatching { recorder.read(buffer, 0, frameSamples) }.getOrDefault(-1)
                    if (read <= 0) {
                        delay(35L)
                        continue
                    }
                    val decision = vadEngine.processFrame(
                        samples = buffer,
                        length = read,
                        isPlaybackActive = true
                    )
                    if (decision.speechTriggered) {
                        onBargeInDetected()
                        break
                    }
                }
            } finally {
                releaseHardwareLocked()
            }
        }
        return true
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        releaseHardwareLocked()
    }

    private fun releaseHardwareLocked() {
        synchronized(lock) {
            runCatching { echoCanceler?.release() }
            echoCanceler = null
            runCatching { audioRecord?.stop() }
            runCatching { audioRecord?.release() }
            audioRecord = null
        }
    }
}
