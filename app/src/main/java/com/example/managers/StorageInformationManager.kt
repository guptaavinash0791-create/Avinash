package com.example.managers

import com.example.android.device.DeviceInfoService
import com.example.android.device.StorageDetails

/**
 * Modular manager for reading internal storage total, available, and used space via StatFs.
 */
class StorageInformationManager(
    private val deviceInfoService: DeviceInfoService
) {
    fun getDetails(): StorageDetails = deviceInfoService.getStorageDetails()
    fun getSummary(): String = deviceInfoService.getStorageDetails().summaryText
}
