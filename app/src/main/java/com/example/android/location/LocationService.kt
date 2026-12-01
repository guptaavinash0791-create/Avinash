package com.example.android.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.android.permissions.AndroidPermissionManager
import com.example.android.permissions.AndroidPermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

sealed interface LocationLookupResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val readablePlace: String?
    ) : LocationLookupResult

    data class PermissionRequired(val message: String) : LocationLookupResult
    data class Unavailable(val message: String) : LocationLookupResult
}

/**
 * Retrieves current device location on demand only when authorized.
 * Never persists or stores coordinates permanently.
 */
class LocationService(
    private val context: Context,
    private val permissionManager: AndroidPermissionManager
) {
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): LocationLookupResult {
        val fineGranted = permissionManager.checkPermission(Manifest.permission.ACCESS_FINE_LOCATION) == AndroidPermissionState.GRANTED
        val coarseGranted = permissionManager.checkPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == AndroidPermissionState.GRANTED

        if (!fineGranted && !coarseGranted) {
            return LocationLookupResult.PermissionRequired("Location permission allow karo.")
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return LocationLookupResult.Unavailable("Location service is device par available nahi hai.")

        val provider = when {
            fineGranted && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }

        val location: Location? = if (provider != null) {
            withTimeoutOrNull(8_000L) {
                suspendCancellableCoroutine { cont ->
                    val cancellationSignal: android.os.CancellationSignal? = null
                    LocationManagerCompat.getCurrentLocation(
                        lm,
                        provider,
                        cancellationSignal,
                        ContextCompat.getMainExecutor(context),
                        androidx.core.util.Consumer<Location?> { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    )
                }
            } ?: getBestLastKnownLocation(lm, fineGranted)
        } else {
            getBestLastKnownLocation(lm, fineGranted)
        }

        if (location == null) {
            return LocationLookupResult.Unavailable(
                "Abhi GPS/Network location fix nahi mil paya. Device location ON karke dobara try karo."
            )
        }

        val placeLabel = resolvePlaceLabel(location.latitude, location.longitude)
        return LocationLookupResult.Success(
            latitude = location.latitude,
            longitude = location.longitude,
            readablePlace = placeLabel
        )
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(lm: LocationManager, fineGranted: Boolean): Location? {
        val providers = buildList {
            if (fineGranted) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        return providers
            .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    private suspend fun resolvePlaceLabel(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            @Suppress("DEPRECATION")
            val addresses = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull() ?: return@runCatching null
            listOfNotNull(addr.subLocality, addr.locality, addr.adminArea)
                .distinct()
                .joinToString(", ")
                .ifBlank { null }
        }.getOrNull()
    }
}
