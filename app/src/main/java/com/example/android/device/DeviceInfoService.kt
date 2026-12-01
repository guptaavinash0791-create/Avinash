package com.example.android.device

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import java.util.Locale

data class BatteryDetails(
    val levelPercent: Int,
    val isCharging: Boolean,
    val chargingSource: String,
    val temperatureCelsius: Float?,
    val healthLabel: String,
    val summaryText: String
)

data class StorageDetails(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val usedPercent: Int,
    val totalFormatted: String,
    val availableFormatted: String,
    val usedFormatted: String,
    val summaryText: String
)

data class DeviceDetails(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val availableRamMb: Long,
    val totalRamMb: Long,
    val uptimeFormatted: String,
    val summaryText: String
)

/**
 * Reads safe battery, internal storage, RAM, uptime, and device info without restricted hardware IDs.
 */
class DeviceInfoService(
    private val context: Context
) {
    fun getBatteryDetails(): BatteryDetails {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intentStatus = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val levelFromManager = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        }.getOrDefault(-1)

        val level = if (levelFromManager in 0..100) {
            levelFromManager
        } else {
            val rawLevel = intentStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intentStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (rawLevel >= 0 && scale > 0) ((rawLevel * 100f) / scale).toInt() else -1
        }

        val status = intentStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val plugged = intentStatus?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        val chargingSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> if (isCharging) "Charging" else "On Battery"
        }

        val rawTemp = intentStatus?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (rawTemp != Int.MIN_VALUE && rawTemp > -200 && rawTemp < 1500) {
            rawTemp / 10f
        } else null

        val healthCode = intentStatus?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
            else -> "Unknown"
        }

        val summary = if (level in 0..100) {
            buildString {
                append("Your phone battery is at $level percent")
                if (status == BatteryManager.BATTERY_STATUS_FULL) {
                    append(" and fully charged")
                } else if (isCharging) {
                    append(" and charging ($chargingSource)")
                }
                if (tempC != null) {
                    append(", temperature ${String.format(Locale.US, "%.1f", tempC)}°C")
                }
                if (healthLabel != "Unknown") {
                    append(", health $healthLabel")
                }
                append(".")
            }
        } else {
            "Battery information is currently unavailable on this device."
        }

        return BatteryDetails(
            levelPercent = level,
            isCharging = isCharging,
            chargingSource = chargingSource,
            temperatureCelsius = tempC,
            healthLabel = healthLabel,
            summaryText = summary
        )
    }

    fun getBatterySummary(): String = getBatteryDetails().summaryText

    fun getStorageDetails(): StorageDetails {
        return runCatching {
            val dataDir = Environment.getDataDirectory()
            val stat = StatFs(dataDir.path)
            val total = stat.totalBytes.coerceAtLeast(1L)
            val available = stat.availableBytes.coerceIn(0L, total)
            val used = (total - available).coerceAtLeast(0L)
            val usedPct = ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            val totalStr = formatBytes(total)
            val availStr = formatBytes(available)
            val usedStr = formatBytes(used)
            StorageDetails(
                totalBytes = total,
                availableBytes = available,
                usedBytes = used,
                usedPercent = usedPct,
                totalFormatted = totalStr,
                availableFormatted = availStr,
                usedFormatted = usedStr,
                summaryText = "Internal storage: $availStr free out of $totalStr total ($usedPct% used)."
            )
        }.getOrElse {
            StorageDetails(
                totalBytes = 0L,
                availableBytes = 0L,
                usedBytes = 0L,
                usedPercent = 0,
                totalFormatted = "Unavailable",
                availableFormatted = "Unavailable",
                usedFormatted = "Unavailable",
                summaryText = "Unable to read internal storage details."
            )
        }
    }

    fun getDeviceDetails(): DeviceDetails {
        val manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercase() } ?: "Android"
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Device"
        val androidVersion = Build.VERSION.RELEASE ?: "Android"
        val sdkInt = Build.VERSION.SDK_INT

        val (availMb, totalMb) = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            if (am != null) {
                am.getMemoryInfo(memInfo)
                (memInfo.availMem / (1024L * 1024L)) to (memInfo.totalMem / (1024L * 1024L))
            } else {
                0L to 0L
            }
        }.getOrDefault(0L to 0L)

        val uptimeStr = formatUptime(SystemClock.elapsedRealtime())
        val deviceTitle = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
        val ramText = if (totalMb > 0) ", available RAM ${availMb}MB of ${totalMb}MB" else ""
        val summary = "$deviceTitle running Android $androidVersion (SDK $sdkInt)$ramText, uptime $uptimeStr. ${getBatterySummary()}"

        return DeviceDetails(
            manufacturer = manufacturer,
            model = model,
            androidVersion = androidVersion,
            sdkInt = sdkInt,
            availableRamMb = availMb,
            totalRamMb = totalMb,
            uptimeFormatted = uptimeStr,
            summaryText = summary
        )
    }

    fun getDeviceSummary(): String = getDeviceDetails().summaryText

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) {
                String.format(Locale.US, "%.1f GB", gb)
            } else {
                val mb = bytes / (1024.0 * 1024.0)
                String.format(Locale.US, "%.0f MB", mb)
            }
        }

        fun formatUptime(millis: Long): String {
            val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
            val days = totalSeconds / 86400L
            val hours = (totalSeconds % 86400L) / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            return when {
                days > 0 -> "${days}d ${hours}h ${minutes}m"
                hours > 0 -> "${hours}h ${minutes}m"
                else -> "${minutes}m"
            }
        }
    }
}
