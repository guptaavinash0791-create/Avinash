package com.example.managers

import com.example.android.device.BatteryDetails
import com.example.android.device.DeviceInfoService

/**
 * Modular manager for reading battery level, charging state, temperature, and health.
 */
class BatteryInformationManager(
    private val deviceInfoService: DeviceInfoService
) {
    fun getDetails(): BatteryDetails = deviceInfoService.getBatteryDetails()
    fun getSummary(): String = deviceInfoService.getBatterySummary()
}
