package com.example.managers

import com.example.android.device.DeviceDetails
import com.example.android.device.DeviceInfoService

/**
 * Modular manager for reading device manufacturer, model, Android OS, SDK, RAM, and uptime.
 */
class DeviceInformationManager(
    private val deviceInfoService: DeviceInfoService
) {
    fun getDetails(): DeviceDetails = deviceInfoService.getDeviceDetails()
    fun getSummary(): String = deviceInfoService.getDeviceSummary()
}
