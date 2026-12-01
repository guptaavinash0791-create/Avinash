package com.example.managers

import com.example.android.device.NetworkInfoService
import com.example.android.device.NetworkStatusSummary

/**
 * Modular manager for reading Wi-Fi, mobile network, network type, and internet validation.
 */
class NetworkInformationManager(
    private val networkInfoService: NetworkInfoService
) {
    fun getStatus(): NetworkStatusSummary = networkInfoService.getNetworkStatus()
    fun getSummary(): String = networkInfoService.getNetworkStatus().summaryText
}
