package com.example.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import com.example.utils.MikasaError
import com.example.utils.MikasaErrorCategory
import com.example.utils.MikasaLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Pure-JVM frame throttler & single in-flight lock preventing duplicate/overlapping
 * Gemini Vision API requests during live camera observation.
 */
class CameraFrameThrottler(
    private val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {
    private var lastTriggerMillis: Long = 0L
    private var inFlight: Boolean = false

    @Synchronized
    fun tryBeginAnalysis(ignoreThrottle: Boolean = false): Boolean {
        if (inFlight) return false
        val now = nowMillis()
        if (!ignoreThrottle && lastTriggerMillis > 0L && (now - lastTriggerMillis) < minIntervalMs) {
            return false
        }
        inFlight = true
        lastTriggerMillis = now
        return true
    }

    @Synchronized
    fun canCaptureAutoFrame(): Boolean {
        if (inFlight) return false
        val now = nowMillis()
        return lastTriggerMillis == 0L || (now - lastTriggerMillis) >= minIntervalMs
    }

    @Synchronized
    fun finishAnalysis() {
        inFlight = false
    }

    @Synchronized
    fun isInFlight(): Boolean = inFlight

    @Synchronized
    fun reset() {
        lastTriggerMillis = 0L
        inFlight = false
    }

    companion object {
        const val DEFAULT_MIN_INTERVAL_MS = 2500L
    }
}

data class CameraVisionState(
    val isCameraActive: Boolean = false,
    val isBackCamera: Boolean = true,
    val isAnalyzing: Boolean = false,
    val liveObserveEnabled: Boolean = false,
    val hasCameraPermission: Boolean = false,
    val isHardwareAvailable: Boolean = true,
    val pendingQuestion: String = "",
    val lastQuestion: String = "",
    val lastResponse: String = "",
    val lastFrameDimensions: String = "",
    val error: MikasaError? = null
)

/**
 * Manages camera hardware availability, permissions, executor lifecycle,
 * and ImageProxy -> PreprocessedImage frame conversion without holding UI references.
 */
class CameraVisionService(
    context: Context,
    private val imagePreprocessor: ImagePreprocessor = ImagePreprocessor(context)
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(
        CameraVisionState(
            hasCameraPermission = hasCameraPermissionNow(),
            isHardwareAvailable = hasCameraHardwareNow()
        )
    )
    val state: StateFlow<CameraVisionState> = _state.asStateFlow()

    val throttler = CameraFrameThrottler()
    private var cameraExecutor: ExecutorService? = null

    fun hasCameraHardwareNow(): Boolean {
        return runCatching {
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        }.getOrDefault(false)
    }

    fun hasCameraPermissionNow(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun refreshCapabilityState() {
        val hw = hasCameraHardwareNow()
        val perm = hasCameraPermissionNow()
        _state.value = _state.value.copy(
            isHardwareAvailable = hw,
            hasCameraPermission = perm,
            isCameraActive = if (!hw || !perm) false else _state.value.isCameraActive
        )
    }

    @Synchronized
    fun getOrCreateExecutor(): ExecutorService {
        val current = cameraExecutor
        if (current != null && !current.isShutdown) return current
        return Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mikasa-camera-worker").apply { isDaemon = true }
        }.also { cameraExecutor = it }
    }

    @Synchronized
    fun releaseResources() {
        throttler.reset()
        _state.value = _state.value.copy(
            isCameraActive = false,
            liveObserveEnabled = false,
            isAnalyzing = false
        )
        runCatching {
            cameraExecutor?.shutdownNow()
        }
        cameraExecutor = null
    }

    fun setCameraActive(active: Boolean) {
        refreshCapabilityState()
        if (active && (!_state.value.isHardwareAvailable || !_state.value.hasCameraPermission)) {
            val err = if (!_state.value.isHardwareAvailable) {
                MikasaError(
                    category = MikasaErrorCategory.CAMERA_ERROR,
                    userMessage = "Is device par camera hardware detect nahi hua."
                )
            } else {
                MikasaError(
                    category = MikasaErrorCategory.PERMISSION_ERROR,
                    userMessage = "Camera permission allow karo tabhi live preview chalega."
                )
            }
            _state.value = _state.value.copy(isCameraActive = false, error = err)
            return
        }
        _state.value = _state.value.copy(
            isCameraActive = active,
            liveObserveEnabled = if (!active) false else _state.value.liveObserveEnabled,
            error = null
        )
    }

    fun toggleLensFacing() {
        _state.value = _state.value.copy(
            isBackCamera = !_state.value.isBackCamera,
            error = null
        )
    }

    fun setLiveObserveEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(liveObserveEnabled = enabled, error = null)
    }

    fun setPendingQuestion(question: String) {
        _state.value = _state.value.copy(pendingQuestion = question.trim())
    }

    fun consumePendingQuestion(): String {
        val q = _state.value.pendingQuestion
        if (q.isNotBlank()) {
            _state.value = _state.value.copy(pendingQuestion = "")
        }
        return q
    }

    fun markAnalyzing(question: String) {
        _state.value = _state.value.copy(
            isAnalyzing = true,
            lastQuestion = question,
            error = null
        )
    }

    fun recordAnalysisSuccess(response: String, dimensions: String) {
        throttler.finishAnalysis()
        _state.value = _state.value.copy(
            isAnalyzing = false,
            lastResponse = response,
            lastFrameDimensions = dimensions,
            error = null
        )
    }

    fun recordAnalysisFailure(error: MikasaError) {
        throttler.finishAnalysis()
        _state.value = _state.value.copy(
            isAnalyzing = false,
            error = error
        )
    }

    fun recordCameraBindError(throwable: Throwable) {
        throttler.finishAnalysis()
        val msg = throwable.message.orEmpty().lowercase()
        val userMsg = if (msg.contains("camera_in_use") || msg.contains("in use") || msg.contains("busy")) {
            "Camera kisi aur app me use ho raha hai. Us app ko close karke dobara try karo."
        } else {
            "Camera start nahi ho paya. Camera permission aur hardware check karo."
        }
        _state.value = _state.value.copy(
            isCameraActive = false,
            liveObserveEnabled = false,
            error = MikasaError(
                category = MikasaErrorCategory.CAMERA_ERROR,
                userMessage = userMsg,
                developerMessage = throwable.message.orEmpty()
            )
        )
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    /**
     * Captures a single still frame via CameraX ImageCapture and converts it off-main-thread
     * into JPEG bytes + rotation degrees ready for ImagePreprocessor.
     */
    fun captureSingleFrame(
        imageCapture: ImageCapture,
        onCaptured: (jpegBytes: ByteArray, rotationDegrees: Int) -> Unit,
        onError: (MikasaError) -> Unit
    ) {
        val executor = getOrCreateExecutor()
        try {
            imageCapture.takePicture(
                executor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val bytes = extractJpegBytesFromProxy(image)
                            val rotation = image.imageInfo.rotationDegrees
                            if (bytes.isEmpty()) {
                                onError(
                                    MikasaError(
                                        category = MikasaErrorCategory.CAMERA_ERROR,
                                        userMessage = "Camera frame empty aaya, dobara try karo."
                                    )
                                )
                            } else {
                                onCaptured(bytes, rotation)
                            }
                        } catch (t: Throwable) {
                            MikasaLogger.e(TAG, "Frame extraction failed", t)
                            onError(
                                MikasaError.fromThrowable(
                                    t,
                                    MikasaErrorCategory.CAMERA_ERROR,
                                    "Camera frame process nahi ho paya."
                                )
                            )
                        } finally {
                            image.close()
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        MikasaLogger.e(TAG, "ImageCapture failed", exception)
                        onError(
                            MikasaError(
                                category = MikasaErrorCategory.CAMERA_ERROR,
                                userMessage = "Photo capture fail hua. Dobara try karo.",
                                developerMessage = exception.message.orEmpty()
                            )
                        )
                    }
                }
            )
        } catch (t: Throwable) {
            onError(
                MikasaError.fromThrowable(
                    t,
                    MikasaErrorCategory.CAMERA_ERROR,
                    "Camera capture start nahi ho paya."
                )
            )
        }
    }

    suspend fun preprocessCapturedFrame(bytes: ByteArray, rotationDegrees: Int): ImagePreprocessResult {
        return imagePreprocessor.preprocessBytes(bytes, rotationDegrees)
    }

    companion object {
        private const val TAG = "CameraVisionService"

        fun extractJpegBytesFromProxy(image: ImageProxy): ByteArray {
            if (image.format == ImageFormat.JPEG && image.planes.isNotEmpty()) {
                val buffer: ByteBuffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                return bytes
            }

            if (image.format == ImageFormat.YUV_420_888 && image.planes.size >= 3) {
                val yBuffer = image.planes[0].buffer
                val uBuffer = image.planes[1].buffer
                val vBuffer = image.planes[2].buffer
                val ySize = yBuffer.remaining()
                val uSize = uBuffer.remaining()
                val vSize = vBuffer.remaining()

                val nv21 = ByteArray(ySize + uSize + vSize)
                yBuffer.get(nv21, 0, ySize)
                vBuffer.get(nv21, ySize, vSize)
                uBuffer.get(nv21, ySize + vSize, uSize)

                val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
                val out = ByteArrayOutputStream()
                yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 82, out)
                return out.toByteArray()
            }

            return ByteArray(0)
        }
    }
}
