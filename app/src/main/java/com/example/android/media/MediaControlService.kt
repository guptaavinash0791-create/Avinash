package com.example.android.media

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import kotlin.math.roundToInt

enum class AudioStreamTarget(val androidStream: Int, val label: String) {
    MEDIA(AudioManager.STREAM_MUSIC, "Media"),
    RINGTONE(AudioManager.STREAM_RING, "Ringtone"),
    NOTIFICATION(AudioManager.STREAM_NOTIFICATION, "Notification")
}

data class StreamVolumeLevel(
    val target: AudioStreamTarget,
    val current: Int,
    val max: Int,
    val percent: Int,
    val isMuted: Boolean
)

data class VolumeSnapshot(
    val media: StreamVolumeLevel,
    val ringtone: StreamVolumeLevel,
    val notification: StreamVolumeLevel
)

enum class MediaAction {
    PLAY,
    PAUSE,
    NEXT,
    PREVIOUS,
    STOP,
    VOLUME_UP,
    VOLUME_DOWN,
    VOLUME_MUTE,
    VOLUME_UNMUTE,
    VOLUME_FULL
}

sealed interface MediaControlOutcome {
    data class Executed(val message: String) : MediaControlOutcome
    data class Failed(val reason: String) : MediaControlOutcome
}

class MediaControlService(
    context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun execute(
        action: MediaAction,
        streamTarget: AudioStreamTarget = AudioStreamTarget.MEDIA
    ): MediaControlOutcome {
        val am = audioManager ?: return MediaControlOutcome.Failed("Audio service unavailable.")
        return when (action) {
            MediaAction.PLAY -> dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY, "Resuming media playback.")
            MediaAction.PAUSE -> dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_PAUSE, "Pausing media playback.")
            MediaAction.NEXT -> dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT, "Skipped to the next track.")
            MediaAction.PREVIOUS -> dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Went back to the previous track.")
            MediaAction.STOP -> dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_STOP, "Stopped media playback.")
            MediaAction.VOLUME_UP -> adjustVolume(am, streamTarget, AudioManager.ADJUST_RAISE, "${streamTarget.label} volume increased.")
            MediaAction.VOLUME_DOWN -> adjustVolume(am, streamTarget, AudioManager.ADJUST_LOWER, "${streamTarget.label} volume decreased.")
            MediaAction.VOLUME_MUTE -> muteOrUnmute(am, streamTarget, mute = true)
            MediaAction.VOLUME_UNMUTE -> muteOrUnmute(am, streamTarget, mute = false)
            MediaAction.VOLUME_FULL -> setFullVolume(am, streamTarget)
        }
    }

    fun setStreamVolumePercent(
        streamTarget: AudioStreamTarget,
        percent: Int,
        showUi: Boolean = true
    ): MediaControlOutcome {
        val am = audioManager ?: return MediaControlOutcome.Failed("Audio service unavailable.")
        val clamped = percent.coerceIn(0, 100)
        return runCatching {
            val maxVol = am.getStreamMaxVolume(streamTarget.androidStream).coerceAtLeast(1)
            val targetLevel = ((clamped / 100f) * maxVol).roundToInt().coerceIn(0, maxVol)
            val flags = if (showUi) AudioManager.FLAG_SHOW_UI else 0
            am.setStreamVolume(streamTarget.androidStream, targetLevel, flags)
            MediaControlOutcome.Executed("${streamTarget.label} volume set to $clamped percent.")
        }.getOrElse { err ->
            if (err is SecurityException) {
                MediaControlOutcome.Failed("Android Do Not Disturb policy blocked changing ${streamTarget.label} volume.")
            } else {
                MediaControlOutcome.Failed("Unable to adjust ${streamTarget.label} volume.")
            }
        }
    }

    fun getVolumeSnapshot(): VolumeSnapshot {
        return VolumeSnapshot(
            media = readStream(AudioStreamTarget.MEDIA),
            ringtone = readStream(AudioStreamTarget.RINGTONE),
            notification = readStream(AudioStreamTarget.NOTIFICATION)
        )
    }

    private fun readStream(target: AudioStreamTarget): StreamVolumeLevel {
        val am = audioManager ?: return StreamVolumeLevel(target, 0, 15, 0, false)
        return runCatching {
            val max = am.getStreamMaxVolume(target.androidStream).coerceAtLeast(1)
            val current = am.getStreamVolume(target.androidStream).coerceIn(0, max)
            val pct = ((current.toFloat() / max.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            val muted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.isStreamMute(target.androidStream)
            } else {
                current == 0
            }
            StreamVolumeLevel(target, current, max, pct, muted)
        }.getOrDefault(StreamVolumeLevel(target, 0, 15, 0, false))
    }

    private fun muteOrUnmute(
        am: AudioManager,
        streamTarget: AudioStreamTarget,
        mute: Boolean
    ): MediaControlOutcome {
        return runCatching {
            val dir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            } else {
                AudioManager.ADJUST_TOGGLE_MUTE
            }
            am.adjustStreamVolume(streamTarget.androidStream, dir, AudioManager.FLAG_SHOW_UI)
            val stateLabel = if (mute) "muted" else "unmuted"
            MediaControlOutcome.Executed("${streamTarget.label} volume $stateLabel.")
        }.getOrElse { err ->
            if (err is SecurityException) {
                MediaControlOutcome.Failed("Do Not Disturb access is required to mute or unmute ${streamTarget.label} volume.")
            } else {
                MediaControlOutcome.Failed("Unable to change ${streamTarget.label} mute state.")
            }
        }
    }

    private fun setFullVolume(
        am: AudioManager,
        streamTarget: AudioStreamTarget
    ): MediaControlOutcome {
        return runCatching {
            val maxVol = am.getStreamMaxVolume(streamTarget.androidStream)
            am.setStreamVolume(streamTarget.androidStream, maxVol, AudioManager.FLAG_SHOW_UI)
            MediaControlOutcome.Executed("${streamTarget.label} volume set to 100 percent ($maxVol/$maxVol).")
        }.getOrElse { err ->
            if (err is SecurityException) {
                MediaControlOutcome.Failed("Do Not Disturb access blocked changing ${streamTarget.label} volume.")
            } else {
                MediaControlOutcome.Failed("Unable to set ${streamTarget.label} volume to full.")
            }
        }
    }

    private fun dispatchMediaKey(
        am: AudioManager,
        keyCode: Int,
        successMessage: String
    ): MediaControlOutcome {
        return runCatching {
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            MediaControlOutcome.Executed(successMessage)
        }.getOrElse {
            MediaControlOutcome.Failed("Media control could not be dispatched.")
        }
    }

    private fun adjustVolume(
        am: AudioManager,
        streamTarget: AudioStreamTarget,
        direction: Int,
        successMessage: String
    ): MediaControlOutcome {
        return runCatching {
            am.adjustStreamVolume(streamTarget.androidStream, direction, AudioManager.FLAG_SHOW_UI)
            MediaControlOutcome.Executed(successMessage)
        }.getOrElse { err ->
            if (err is SecurityException) {
                MediaControlOutcome.Failed("Do Not Disturb access is required to adjust ${streamTarget.label} volume.")
            } else {
                MediaControlOutcome.Failed("Unable to adjust ${streamTarget.label} volume.")
            }
        }
    }
}
