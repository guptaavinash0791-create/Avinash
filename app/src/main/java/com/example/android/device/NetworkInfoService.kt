package com.example.android.device

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

data class NetworkStatusSummary(
    val isConnected: Boolean,
    val isWifi: Boolean,
    val isCellular: Boolean,
    val hasValidatedInternet: Boolean,
    val networkTypeLabel: String = "Offline",
    val wifiStatusLabel: String = "Disconnected",
    val mobileNetworkStatusLabel: String = "Disconnected",
    val summaryText: String
)

/**
 * Reads live connectivity & transport status via Android ConnectivityManager.
 */
class NetworkInfoService(
    private val context: Context
) {
    fun getNetworkStatus(): NetworkStatusSummary {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatusSummary(
                isConnected = false,
                isWifi = false,
                isCellular = false,
                hasValidatedInternet = false,
                networkTypeLabel = "Unavailable",
                wifiStatusLabel = "Unavailable",
                mobileNetworkStatusLabel = "Unavailable",
                summaryText = "Network service is currently unavailable."
            )

        return runCatching {
            val activeNetwork = cm.activeNetwork
            val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
            if (caps == null) {
                NetworkStatusSummary(
                    isConnected = false,
                    isWifi = false,
                    isCellular = false,
                    hasValidatedInternet = false,
                    networkTypeLabel = "Offline",
                    wifiStatusLabel = "Disconnected",
                    mobileNetworkStatusLabel = "Disconnected",
                    summaryText = "No active Wi-Fi or mobile internet connection detected."
                )
            } else {
                val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val transportLabel = when {
                    isWifi && isVpn -> "Wi-Fi (VPN)"
                    isWifi -> "Wi-Fi"
                    isCellular && isVpn -> "Mobile Data (VPN)"
                    isCellular -> "Mobile Data"
                    isEthernet -> "Ethernet"
                    else -> "Active Network"
                }
                val message = when {
                    hasInternet && validated -> "$transportLabel is connected with active internet."
                    hasInternet -> "$transportLabel is connected, but internet validation is limited."
                    else -> "$transportLabel is active without internet access."
                }
                NetworkStatusSummary(
                    isConnected = hasInternet,
                    isWifi = isWifi,
                    isCellular = isCellular,
                    hasValidatedInternet = validated,
                    networkTypeLabel = transportLabel,
                    wifiStatusLabel = if (isWifi) "Connected" else "Off / Inactive",
                    mobileNetworkStatusLabel = if (isCellular) "Connected" else "Inactive",
                    summaryText = message
                )
            }
        }.getOrElse {
            NetworkStatusSummary(
                isConnected = false,
                isWifi = false,
                isCellular = false,
                hasValidatedInternet = false,
                networkTypeLabel = "Error",
                wifiStatusLabel = "Unknown",
                mobileNetworkStatusLabel = "Unknown",
                summaryText = "Unable to read network status."
            )
        }
    }
}
