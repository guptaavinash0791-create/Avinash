package com.example.managers

import com.example.android.permissions.AndroidPermissionManager
import com.example.android.permissions.AndroidPermissionState
import com.example.android.permissions.DetailedPermissionItem
import com.example.android.permissions.PermissionDomain

/**
 * Single-responsibility manager for Phone Permissions dashboard checks, sequential runtime
 * permission requests, and official Android Settings deep links.
 */
class PermissionManager(
    private val androidPermissionManager: AndroidPermissionManager
) {
    fun getPhonePermissionsDashboard(): List<DetailedPermissionItem> {
        return androidPermissionManager.getPhonePermissionsDashboard()
    }

    fun getCoreOverview(): List<DetailedPermissionItem> {
        return androidPermissionManager.getAllPermissionsOverview()
    }

    fun getMissingRuntimePermissions(): List<String> {
        return androidPermissionManager.collectMissingRuntimePermissions()
    }

    fun requestAllAvailableRuntimePermissions(
        launchMultiple: (Array<String>) -> Unit
    ): Boolean {
        val missing = getMissingRuntimePermissions()
        if (missing.isEmpty()) return false
        launchMultiple(missing.toTypedArray())
        return true
    }

    fun getFirstMissingSpecialPermissionItem(): DetailedPermissionItem? {
        return getPhonePermissionsDashboard().firstOrNull { item ->
            item.requiresSystemSettingsSetup &&
                item.runtimePermissions.isEmpty() &&
                item.state != AndroidPermissionState.GRANTED &&
                item.state != AndroidPermissionState.NOT_AVAILABLE
        }
    }

    fun openSettings(domain: PermissionDomain): Boolean {
        return androidPermissionManager.openPermissionSettings(domain)
    }

    fun openSettingsForItem(item: DetailedPermissionItem): Boolean {
        return androidPermissionManager.openPermissionSettingsForItem(item)
    }

    fun isAccessibilityEnabled(): Boolean = androidPermissionManager.isAccessibilityServiceEnabled()
    fun isNotificationAccessEnabled(): Boolean = androidPermissionManager.isNotificationAccessEnabled()
    fun isBatteryOptimizationIgnored(): Boolean = androidPermissionManager.isBatteryOptimizationIgnored()
}
