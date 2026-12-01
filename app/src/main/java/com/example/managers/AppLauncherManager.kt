package com.example.managers

import com.example.android.apps.AppLaunchOutcome
import com.example.android.apps.AppLauncherService
import com.example.android.apps.InstalledAppInfo

/**
 * Modular manager for discovering and launching installed Android apps by voice or UI.
 */
class AppLauncherManager(
    private val appLauncherService: AppLauncherService
) {
    fun getInstalledApps(): List<InstalledAppInfo> = appLauncherService.getInstalledLaunchableApps()

    fun openApp(nameOrPackage: String): AppLaunchOutcome {
        val clean = nameOrPackage.trim()
        if (clean.contains(".") && !clean.contains(" ")) {
            return appLauncherService.launchAppByPackage(clean)
        }
        return appLauncherService.launchAppByName(clean)
    }

    fun openSettings(): Boolean = appLauncherService.openSystemSettings()
}
