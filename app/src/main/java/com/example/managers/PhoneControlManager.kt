package com.example.managers

import com.example.android.apps.AppLaunchOutcome
import com.example.android.apps.AppLauncherService
import com.example.android.apps.YouTubeActionOutcome
import com.example.android.apps.YouTubeService
import com.example.android.device.BrightnessOutcome
import com.example.android.device.BrightnessService
import com.example.android.device.DeviceInfoService
import com.example.android.device.FlashlightOutcome
import com.example.android.device.FlashlightService
import com.example.android.device.NetworkInfoService
import com.example.android.media.MediaAction
import com.example.android.media.MediaControlOutcome
import com.example.android.media.MediaControlService
import com.example.android.phone.PhoneActionService

/**
 * Single-responsibility manager uniting native Android phone, app, media, flashlight,
 * brightness, network, and device info controls.
 */
class PhoneControlManager(
    val appLauncherService: AppLauncherService,
    val youTubeService: YouTubeService,
    val mediaControlService: MediaControlService,
    val flashlightService: FlashlightService,
    val brightnessService: BrightnessService,
    val phoneActionService: PhoneActionService,
    val networkInfoService: NetworkInfoService,
    val deviceInfoService: DeviceInfoService
) {
    fun openApp(name: String): AppLaunchOutcome = appLauncherService.launchAppByName(name)
    fun openYouTube(): YouTubeActionOutcome = youTubeService.openYouTube()
    fun toggleFlashlight(enable: Boolean): FlashlightOutcome = flashlightService.setFlashlight(enable)
    fun adjustBrightness(increase: Boolean): BrightnessOutcome = brightnessService.adjustBrightness(increase)
    fun performMediaAction(action: MediaAction): MediaControlOutcome = mediaControlService.execute(action)
}
