package com.example.managers

import com.example.android.device.BrightnessOutcome
import com.example.android.device.BrightnessService
import com.example.android.device.BrightnessState

/**
 * Modular manager for reading and adjusting screen brightness via Settings.System.
 */
class BrightnessManager(
    private val brightnessService: BrightnessService
) {
    fun canWriteSettings(): Boolean = brightnessService.canWriteSettings()
    fun getCurrentState(): BrightnessState = brightnessService.getCurrentBrightnessState()
    fun getCurrentPercent(): Int = brightnessService.getCurrentBrightnessPercent()
    fun adjust(increase: Boolean): BrightnessOutcome = brightnessService.adjustBrightness(increase)
    fun setPercent(percent: Int): BrightnessOutcome = brightnessService.setBrightnessPercent(percent)
}
