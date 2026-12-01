package com.example.managers

import com.example.android.media.AudioStreamTarget
import com.example.android.media.MediaAction
import com.example.android.media.MediaControlOutcome
import com.example.android.media.MediaControlService
import com.example.android.media.VolumeSnapshot

/**
 * Modular manager for Media, Ringtone, and Notification volume control via AudioManager.
 */
class VolumeManager(
    private val mediaControlService: MediaControlService
) {
    fun getSnapshot(): VolumeSnapshot = mediaControlService.getVolumeSnapshot()

    fun increase(target: AudioStreamTarget = AudioStreamTarget.MEDIA): MediaControlOutcome =
        mediaControlService.execute(MediaAction.VOLUME_UP, target)

    fun decrease(target: AudioStreamTarget = AudioStreamTarget.MEDIA): MediaControlOutcome =
        mediaControlService.execute(MediaAction.VOLUME_DOWN, target)

    fun mute(target: AudioStreamTarget = AudioStreamTarget.MEDIA): MediaControlOutcome =
        mediaControlService.execute(MediaAction.VOLUME_MUTE, target)

    fun unmute(target: AudioStreamTarget = AudioStreamTarget.MEDIA): MediaControlOutcome =
        mediaControlService.execute(MediaAction.VOLUME_UNMUTE, target)

    fun setPercent(target: AudioStreamTarget, percent: Int, showUi: Boolean = true): MediaControlOutcome =
        mediaControlService.setStreamVolumePercent(target, percent, showUi)
}
