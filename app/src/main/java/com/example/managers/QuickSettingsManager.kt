package com.example.managers

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.example.android.accessibility.MikasaAccessibilityService
import com.example.android.permissions.AndroidPermissionManager

sealed interface QuickSettingsOutcome {
    data class Executed(val message: String) : QuickSettingsOutcome
    data class AccessibilityRequired(val message: String) : QuickSettingsOutcome
    data class RestrictedWithPanel(val message: String, val panelOpened: Boolean) : QuickSettingsOutcome
}

enum class QuickSettingTarget {
    QUICK_SETTINGS_PANEL,
    NOTIFICATION_SHADE,
    INTERNET_PANEL,
    WIFI_SETTINGS,
    BLUETOOTH_SETTINGS,
    LOCATION_SETTINGS,
    AIRPLANE_SETTINGS,
    VOLUME_PANEL
}

/**
 * Executes officially supported Quick Settings and System Settings Panel operations,
 * and clearly explains Android platform restrictions where silent toggling is disallowed.
 */
class QuickSettingsManager(
    private val context: Context,
    private val permissionManager: AndroidPermissionManager
) {
    fun openQuickSettingsPanel(): QuickSettingsOutcome {
        if (!permissionManager.isAccessibilityServiceEnabled()) {
            return QuickSettingsOutcome.AccessibilityRequired(
                "Enable Mikasa Accessibility Service in Android Settings to expand the Quick Settings panel automatically."
            )
        }
        val ok = MikasaAccessibilityService.getInstance()?.performQuickSettingsPanel() == true
        return if (ok) {
            QuickSettingsOutcome.Executed("Opened Quick Settings panel.")
        } else {
            QuickSettingsOutcome.AccessibilityRequired(
                "Accessibility service is not connected yet. Open Accessibility settings and toggle Mikasa ON."
            )
        }
    }

    fun openNotificationShade(): QuickSettingsOutcome {
        if (!permissionManager.isAccessibilityServiceEnabled()) {
            return QuickSettingsOutcome.AccessibilityRequired(
                "Enable Mikasa Accessibility Service in Android Settings to pull down the notification shade."
            )
        }
        val ok = MikasaAccessibilityService.getInstance()?.performNotificationsPanel() == true
        return if (ok) {
            QuickSettingsOutcome.Executed("Opened notification shade.")
        } else {
            QuickSettingsOutcome.AccessibilityRequired(
                "Accessibility service is not connected yet. Please enable Mikasa Accessibility."
            )
        }
    }

    fun openSystemControlPanel(target: QuickSettingTarget): QuickSettingsOutcome {
        return when (target) {
            QuickSettingTarget.QUICK_SETTINGS_PANEL -> openQuickSettingsPanel()
            QuickSettingTarget.NOTIFICATION_SHADE -> openNotificationShade()
            QuickSettingTarget.INTERNET_PANEL -> {
                val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    launchAction(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) ||
                        launchAction(Settings.ACTION_WIFI_SETTINGS)
                } else {
                    launchAction(Settings.ACTION_WIFI_SETTINGS)
                }
                QuickSettingsOutcome.RestrictedWithPanel(
                    message = "Android restricts apps from silently toggling Wi-Fi or Mobile Data. Opened the official Internet Quick Panel for you.",
                    panelOpened = opened
                )
            }
            QuickSettingTarget.WIFI_SETTINGS -> {
                val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    launchAction(Settings.Panel.ACTION_WIFI) || launchAction(Settings.ACTION_WIFI_SETTINGS)
                } else {
                    launchAction(Settings.ACTION_WIFI_SETTINGS)
                }
                QuickSettingsOutcome.RestrictedWithPanel(
                    message = "Android 10+ does not allow apps to toggle Wi-Fi silently. Opened Wi-Fi Settings Panel so you can toggle it with one tap.",
                    panelOpened = opened
                )
            }
            QuickSettingTarget.BLUETOOTH_SETTINGS -> {
                val opened = launchAction(Settings.ACTION_BLUETOOTH_SETTINGS)
                QuickSettingsOutcome.RestrictedWithPanel(
                    message = "Opened Bluetooth Settings so you can manage Bluetooth connections safely.",
                    panelOpened = opened
                )
            }
            QuickSettingTarget.LOCATION_SETTINGS -> {
                val opened = launchAction(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                QuickSettingsOutcome.RestrictedWithPanel(
                    message = "Android protects Location Services from silent app toggles. Opened Location Settings for you.",
                    panelOpened = opened
                )
            }
            QuickSettingTarget.AIRPLANE_SETTINGS -> {
                val opened = launchAction(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
                QuickSettingsOutcome.RestrictedWithPanel(
                    message = "Android restricts apps from changing Airplane Mode directly. Opened Airplane Mode Settings for you.",
                    panelOpened = opened
                )
            }
            QuickSettingTarget.VOLUME_PANEL -> {
                val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    launchAction(Settings.Panel.ACTION_VOLUME) || launchAction(Settings.ACTION_SOUND_SETTINGS)
                } else {
                    launchAction(Settings.ACTION_SOUND_SETTINGS)
                }
                QuickSettingsOutcome.Executed(
                    if (opened) "Opened Android Volume panel." else "Unable to open Volume panel."
                )
            }
        }
    }

    private fun launchAction(action: String): Boolean {
        return runCatching {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
