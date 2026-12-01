package com.example.android.device

import android.content.Context
import android.provider.Settings
import kotlin.math.roundToInt

sealed interface BrightnessOutcome {
    data class Updated(val levelPercent: Int, val summary: String) : BrightnessOutcome
    data class PermissionRequired(val reason: String) : BrightnessOutcome
    data class Failed(val reason: String) : BrightnessOutcome
}

data class BrightnessState(
    val levelPercent: Int,
    val isAutomaticMode: Boolean,
    val canWriteSettings: Boolean
)

/**
 * Reads and adjusts system screen brightness via Settings.System when Settings.System.canWrite() is granted.
 * Requests official ACTION_MANAGE_WRITE_SETTINGS flow when permission is missing.
 */
class BrightnessService(
    private val context: Context,
    private val canWriteSettingsProvider: () -> Boolean = {
        runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
    }
) {
    fun canWriteSettings(): Boolean {
        return runCatching { canWriteSettingsProvider() }.getOrDefault(false)
    }

    fun getCurrentBrightnessState(): BrightnessState {
        return runCatching {
            val resolver = context.contentResolver
            val mode = Settings.System.getInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val raw = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val percent = ((raw.coerceIn(0, 255) / 255f) * 100f).roundToInt().coerceIn(1, 100)
            BrightnessState(
                levelPercent = percent,
                isAutomaticMode = mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                canWriteSettings = canWriteSettings()
            )
        }.getOrElse {
            BrightnessState(levelPercent = 50, isAutomaticMode = false, canWriteSettings = canWriteSettings())
        }
    }

    fun getCurrentBrightnessPercent(): Int = getCurrentBrightnessState().levelPercent

    fun setBrightnessPercent(targetPercent: Int): BrightnessOutcome {
        if (!canWriteSettings()) {
            return BrightnessOutcome.PermissionRequired(
                "Brightness change karne ke liye Modify System Settings permission chahiye."
            )
        }
        val clampedPercent = targetPercent.coerceIn(5, 100)
        return runCatching {
            val resolver = context.contentResolver
            val currentMode = Settings.System.getInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            if (currentMode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
                Settings.System.putInt(
                    resolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
            }
            val systemValue = ((clampedPercent / 100f) * 255f).roundToInt().coerceIn(13, 255)
            val written = Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, systemValue)
            if (!written) {
                BrightnessOutcome.Failed("System brightness update nahi ho paya.")
            } else {
                BrightnessOutcome.Updated(
                    levelPercent = clampedPercent,
                    summary = "Brightness adjusted to $clampedPercent percent."
                )
            }
        }.getOrElse {
            BrightnessOutcome.Failed("Brightness update karne me error aaya.")
        }
    }

    fun adjustBrightness(increase: Boolean, step: Int = 45): BrightnessOutcome {
        if (!canWriteSettings()) {
            return BrightnessOutcome.PermissionRequired(
                "Brightness change karne ke liye Modify System Settings permission chahiye."
            )
        }

        return runCatching {
            val resolver = context.contentResolver
            val currentMode = Settings.System.getInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            if (currentMode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
                Settings.System.putInt(
                    resolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
            }
            val current = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val next = if (increase) {
                (current + step).coerceIn(15, 255)
            } else {
                (current - step).coerceIn(15, 255)
            }
            val written = Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, next)
            if (!written) {
                BrightnessOutcome.Failed("System brightness update nahi ho paya.")
            } else {
                val percent = ((next / 255f) * 100f).toInt().coerceIn(5, 100)
                val msg = if (increase) {
                    "Brightness increased to $percent percent."
                } else {
                    "Brightness decreased to $percent percent."
                }
                BrightnessOutcome.Updated(percent, msg)
            }
        }.getOrElse {
            BrightnessOutcome.Failed("Brightness update karne me error aaya.")
        }
    }
}
