package com.example.managers

import com.example.android.accessibility.SwipeDirection
import com.example.android.apps.AppLaunchOutcome
import com.example.android.apps.InstalledAppInfo
import com.example.android.device.BatteryDetails
import com.example.android.device.BrightnessOutcome
import com.example.android.device.BrightnessState
import com.example.android.device.DeviceDetails
import com.example.android.device.FlashlightOutcome
import com.example.android.device.NetworkStatusSummary
import com.example.android.device.StorageDetails
import com.example.android.media.AudioStreamTarget
import com.example.android.media.MediaControlOutcome
import com.example.android.media.VolumeSnapshot
import com.example.android.permissions.DetailedPermissionItem
import kotlinx.coroutines.flow.StateFlow

data class SmartphoneControlSnapshot(
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isAccessibilityEnabled: Boolean = false,
    val hasFlashlightHardware: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val brightnessState: BrightnessState = BrightnessState(50, false, false),
    val volumeSnapshot: VolumeSnapshot? = null,
    val batteryDetails: BatteryDetails? = null,
    val storageDetails: StorageDetails? = null,
    val networkStatus: NetworkStatusSummary? = null,
    val deviceDetails: DeviceDetails? = null,
    val permissionsSummary: List<DetailedPermissionItem> = emptyList(),
    val lastControlFeedback: String = ""
)

/**
 * Centralized coordinator uniting AppLauncher, Accessibility Automation, Quick Settings,
 * Flashlight, Volume, Brightness, Battery, Storage, Network, Device, and Permissions.
 */
class SmartphoneControlManager(
    val appLauncherManager: AppLauncherManager,
    val accessibilityAutomation: AccessibilityAutomationService,
    val quickSettingsManager: QuickSettingsManager,
    val flashlightManager: FlashlightManager,
    val volumeManager: VolumeManager,
    val brightnessManager: BrightnessManager,
    val batteryInformationManager: BatteryInformationManager,
    val storageInformationManager: StorageInformationManager,
    val networkInformationManager: NetworkInformationManager,
    val deviceInformationManager: DeviceInformationManager,
    val permissionManager: PermissionManager
) {
    val isTorchOn: StateFlow<Boolean> = flashlightManager.isTorchOn

    fun captureSnapshot(lastFeedback: String = ""): SmartphoneControlSnapshot {
        return SmartphoneControlSnapshot(
            installedApps = appLauncherManager.getInstalledApps(),
            isAccessibilityEnabled = accessibilityAutomation.isEnabled(),
            hasFlashlightHardware = flashlightManager.hasHardware(),
            isFlashlightOn = flashlightManager.isTorchOn.value,
            brightnessState = brightnessManager.getCurrentState(),
            volumeSnapshot = volumeManager.getSnapshot(),
            batteryDetails = batteryInformationManager.getDetails(),
            storageDetails = storageInformationManager.getDetails(),
            networkStatus = networkInformationManager.getStatus(),
            deviceDetails = deviceInformationManager.getDetails(),
            permissionsSummary = permissionManager.getPhonePermissionsDashboard(),
            lastControlFeedback = lastFeedback
        )
    }

    fun openApp(nameOrPackage: String): AppLaunchOutcome = appLauncherManager.openApp(nameOrPackage)
    fun openSystemSettings(): Boolean = appLauncherManager.openSettings()

    fun toggleFlashlight(enable: Boolean): FlashlightOutcome = flashlightManager.setEnabled(enable)
    fun adjustBrightness(increase: Boolean): BrightnessOutcome = brightnessManager.adjust(increase)
    fun setBrightnessPercent(percent: Int): BrightnessOutcome = brightnessManager.setPercent(percent)

    fun setVolumePercent(target: AudioStreamTarget, percent: Int): MediaControlOutcome =
        volumeManager.setPercent(target, percent)

    fun muteVolume(target: AudioStreamTarget): MediaControlOutcome = volumeManager.mute(target)
    fun unmuteVolume(target: AudioStreamTarget): MediaControlOutcome = volumeManager.unmute(target)

    fun openQuickSettings(target: QuickSettingTarget): QuickSettingsOutcome =
        quickSettingsManager.openSystemControlPanel(target)

    fun performSwipe(direction: SwipeDirection): Boolean = accessibilityAutomation.swipe(direction)
    fun performScroll(forward: Boolean): Boolean = accessibilityAutomation.scroll(forward)
    fun performScrollToEdge(toBottom: Boolean): Boolean = accessibilityAutomation.scrollToEdge(toBottom)
    fun performBack(): Boolean = accessibilityAutomation.goBack()
    fun performHome(): Boolean = accessibilityAutomation.goHome()
    fun performRecents(): Boolean = accessibilityAutomation.openRecents()
    fun readVisibleScreen(): List<String> = accessibilityAutomation.readVisibleLabels()
}
