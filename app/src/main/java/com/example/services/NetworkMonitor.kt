package com.example.services

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.math.min

/**
 * Monitors active internet availability via Android ConnectivityManager.
 */
class NetworkMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkOnlineNow())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private var callbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = checkOnlineNow()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkOnlineNow()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isOnline.value = hasInternetCapability(networkCapabilities)
        }
    }

    init {
        registerSafely()
    }

    fun checkOnlineNow(): Boolean {
        val cm = connectivityManager ?: return true
        return try {
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            hasInternetCapability(caps)
        } catch (_: Throwable) {
            true
        }
    }

    private fun hasInternetCapability(caps: NetworkCapabilities): Boolean {
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun registerSafely() {
        if (callbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
            callbackRegistered = true
        }
    }

    fun unregister() {
        if (!callbackRegistered) return
        runCatching {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
            callbackRegistered = false
        }
    }
}

/**
 * Pure-JVM exponential backoff policy for transient Gemini / network failures.
 * Never swallows coroutine CancellationException and never retries auth/model/bad-request errors.
 */
object BackoffPolicy {
    fun computeDelayMs(
        attemptIndex: Int,
        baseDelayMs: Long = 500L,
        maxDelayMs: Long = 4000L
    ): Long {
        if (attemptIndex <= 0) return baseDelayMs.coerceAtMost(maxDelayMs)
        val multiplier = 1L shl attemptIndex.coerceAtMost(6)
        return min(baseDelayMs * multiplier, maxDelayMs)
    }

    fun isRetryableHttpStatus(statusCode: Int?): Boolean {
        if (statusCode == null) return false
        return statusCode == 408 || statusCode == 429 || statusCode in 500..599
    }

    fun isRetryableThrowable(throwable: Throwable): Boolean {
        if (throwable is CancellationException) return false
        return throwable is SocketTimeoutException || throwable is IOException
    }

    suspend fun delayForAttempt(
        attemptIndex: Int,
        baseDelayMs: Long = 500L,
        maxDelayMs: Long = 4000L
    ) {
        currentCoroutineContext().ensureActive()
        delay(computeDelayMs(attemptIndex, baseDelayMs, maxDelayMs))
        currentCoroutineContext().ensureActive()
    }
}
