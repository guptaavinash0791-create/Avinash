package com.example.android.device

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface FlashlightOutcome {
    data class Toggled(val enabled: Boolean, val summary: String) : FlashlightOutcome
    data class Unsupported(val reason: String) : FlashlightOutcome
    data class Failed(val reason: String) : FlashlightOutcome
}

/**
 * Controls device camera torch using Android CameraManager.setTorchMode (API 23+).
 * Tracks real-time torch state via TorchCallback and never fakes success when flash hardware is absent.
 */
class FlashlightService(
    private val context: Context
) {
    private val _isTorchEnabled = MutableStateFlow(false)
    val isTorchEnabled: StateFlow<Boolean> = _isTorchEnabled.asStateFlow()

    private val cameraManager: CameraManager? =
        runCatching { context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager }.getOrNull()

    private var callbackRegistered = false
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            _isTorchEnabled.value = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            _isTorchEnabled.value = false
        }
    }

    init {
        registerTorchObserver()
    }

    private fun registerTorchObserver() {
        if (callbackRegistered || !hasFlashHardware()) return
        runCatching {
            cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            callbackRegistered = true
        }
    }

    fun unregisterTorchObserver() {
        if (!callbackRegistered) return
        runCatching {
            cameraManager?.unregisterTorchCallback(torchCallback)
        }
        callbackRegistered = false
    }

    fun hasFlashHardware(): Boolean {
        return runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        }.getOrDefault(false)
    }

    fun setFlashlight(enable: Boolean): FlashlightOutcome {
        if (!hasFlashHardware()) {
            _isTorchEnabled.value = false
            return FlashlightOutcome.Unsupported(
                "Flashlight hardware is not available on this device."
            )
        }
        val cm = cameraManager
            ?: return FlashlightOutcome.Failed("Camera service is unavailable.")

        return runCatching {
            val flashCameraId = cm.cameraIdList.firstOrNull { id ->
                val characteristics = cm.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (flashCameraId == null) {
                _isTorchEnabled.value = false
                return FlashlightOutcome.Unsupported("No flash unit detected on this device.")
            }
            cm.setTorchMode(flashCameraId, enable)
            _isTorchEnabled.value = enable
            if (enable) {
                FlashlightOutcome.Toggled(true, "Flashlight is now on.")
            } else {
                FlashlightOutcome.Toggled(false, "Flashlight is now off.")
            }
        }.getOrElse { err ->
            FlashlightOutcome.Failed("Flashlight control failed: ${err.message ?: "Camera is in use"}")
        }
    }
}
