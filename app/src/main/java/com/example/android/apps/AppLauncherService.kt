package com.example.android.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val isLaunchable: Boolean = true
)

sealed interface AppLaunchOutcome {
    data class Launched(val appName: String, val packageName: String = "") : AppLaunchOutcome
    data class MultipleMatches(
        val requestedName: String,
        val candidates: List<InstalledAppInfo>
    ) : AppLaunchOutcome
    data class NotFound(val requestedName: String) : AppLaunchOutcome
    data class Failed(val reason: String) : AppLaunchOutcome
}

/**
 * Dynamically resolves installed launchable apps via Android PackageManager without hardcoding package names.
 * Supports exact/partial matching, multiple-match disambiguation, and direct package launch.
 */
class AppLauncherService(
    private val context: Context
) {
    fun getInstalledLaunchableApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolvedApps = runCatching {
            pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())

        val seenPackages = mutableSetOf<String>()
        return resolvedApps
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isEmpty() || !seenPackages.add(pkg)) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                val launchable = pm.getLaunchIntentForPackage(pkg) != null
                InstalledAppInfo(
                    appName = label,
                    packageName = pkg,
                    isLaunchable = launchable
                )
            }
            .sortedBy { it.appName.lowercase() }
    }

    fun launchAppByPackage(packageName: String, displayNameOverride: String? = null): AppLaunchOutcome {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return AppLaunchOutcome.NotFound(cleanPkg)
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(cleanPkg)
            ?: return AppLaunchOutcome.NotFound(displayNameOverride ?: cleanPkg)
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val label = displayNameOverride?.takeIf { it.isNotBlank() }
            ?: runCatching {
                val appInfo = pm.getApplicationInfo(cleanPkg, 0)
                pm.getApplicationLabel(appInfo).toString()
            }.getOrDefault(cleanPkg)

        return runCatching {
            context.startActivity(launchIntent)
            AppLaunchOutcome.Launched(appName = label, packageName = cleanPkg)
        }.getOrElse {
            AppLaunchOutcome.Failed("$label launch nahi ho paya.")
        }
    }

    fun launchAppByName(appQuery: String): AppLaunchOutcome {
        val cleanQuery = appQuery.trim()
        if (cleanQuery.isEmpty()) return AppLaunchOutcome.NotFound(appQuery)

        if (cleanQuery.equals("settings", ignoreCase = true) ||
            cleanQuery.equals("phone settings", ignoreCase = true)
        ) {
            return if (openSystemSettings()) {
                AppLaunchOutcome.Launched("Settings", "com.android.settings")
            } else {
                AppLaunchOutcome.Failed("Settings open nahi ho paya.")
            }
        }

        val installedApps = getInstalledLaunchableApps().filter { it.isLaunchable }

        // 1. Exact label or exact package match
        val exactMatches = installedApps.filter { app ->
            app.appName.equals(cleanQuery, ignoreCase = true) ||
                app.packageName.equals(cleanQuery, ignoreCase = true)
        }
        if (exactMatches.size == 1) {
            val target = exactMatches.first()
            return launchAppByPackage(target.packageName, target.appName)
        }
        if (exactMatches.size > 1) {
            return AppLaunchOutcome.MultipleMatches(cleanQuery, exactMatches.take(5))
        }

        // 2. Partial label or package name match
        val partialMatches = installedApps.filter { app ->
            app.appName.contains(cleanQuery, ignoreCase = true) ||
                app.packageName.contains(cleanQuery, ignoreCase = true)
        }

        if (partialMatches.size == 1) {
            val target = partialMatches.first()
            return launchAppByPackage(target.packageName, target.appName)
        }
        if (partialMatches.size > 1) {
            return AppLaunchOutcome.MultipleMatches(cleanQuery, partialMatches.take(5))
        }

        // 3. Common alias resolution (e.g., Chrome, Play Store, Gallery, Calculator)
        val aliasCandidates = appAliases[cleanQuery.lowercase()].orEmpty()
        if (aliasCandidates.isNotEmpty()) {
            val aliasMatches = installedApps.filter { app ->
                aliasCandidates.any { alias ->
                    app.appName.contains(alias, ignoreCase = true) ||
                        app.packageName.contains(alias, ignoreCase = true)
                }
            }
            if (aliasMatches.size == 1) {
                val target = aliasMatches.first()
                return launchAppByPackage(target.packageName, target.appName)
            }
            if (aliasMatches.size > 1) {
                return AppLaunchOutcome.MultipleMatches(cleanQuery, aliasMatches.take(5))
            }
        }

        return AppLaunchOutcome.NotFound(cleanQuery)
    }

    private companion object {
        val appAliases = mapOf(
            "chrome" to listOf("com.android.chrome", "chrome"),
            "browser" to listOf("chrome", "browser", "firefox", "brave", "edge"),
            "play store" to listOf("com.android.vending", "play store"),
            "gallery" to listOf("photos", "gallery"),
            "calculator" to listOf("calculator"),
            "camera" to listOf("camera"),
            "clock" to listOf("clock", "deskclock"),
            "calendar" to listOf("calendar"),
            "gmail" to listOf("com.google.android.gm", "gmail"),
            "youtube" to listOf("com.google.android.youtube", "youtube"),
            "whatsapp" to listOf("com.whatsapp", "whatsapp")
        )
    }

    fun openSystemSettings(): Boolean {
        val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openMaps(query: String? = null): Boolean {
        val uri = if (query.isNullOrBlank()) {
            Uri.parse("geo:0,0?q=")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(query)}")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openWhatsAppCompose(recipientName: String?, messageText: String?): Boolean {
        val fullText = buildString {
            if (!recipientName.isNullOrBlank()) {
                append("To $recipientName: ")
            }
            if (!messageText.isNullOrBlank()) {
                append(messageText)
            }
        }.trim()

        val whatsAppApp = getInstalledLaunchableApps().firstOrNull {
            it.appName.contains("WhatsApp", ignoreCase = true)
        }
        val whatsAppPkg = whatsAppApp?.packageName

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, fullText.ifBlank { "Hi!" })
            if (whatsAppPkg != null) {
                setPackage(whatsAppPkg)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            if (whatsAppPkg != null) {
                context.startActivity(sendIntent)
            } else {
                val chooser = Intent.createChooser(sendIntent, "Send message via").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            true
        }.getOrDefault(false)
    }
}
