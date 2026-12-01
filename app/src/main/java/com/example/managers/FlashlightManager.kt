package com.example.managers

import com.example.android.device.FlashlightOutcome
import com.example.android.device.FlashlightService
import kotlinx.coroutines.flow.StateFlow

/**
 * Modular manager for device torch hardware via CameraManager.
 */
class FlashlightManager(
    private val flashlightService: FlashlightService
) {
    val isTorchOn: StateFlow<Boolean> = flashlightService.isTorchEnabled

    fun hasHardware(): Boolean = flashlightService.hasFlashHardware()
    fun turnOn(): FlashlightOutcome = flashlightService.setFlashlight(true)
    fun turnOff(): FlashlightOutcome = flashlightService.setFlashlight(false)
    fun setEnabled(enable: Boolean): FlashlightOutcome = flashlightService.setFlashlight(enable)
}
