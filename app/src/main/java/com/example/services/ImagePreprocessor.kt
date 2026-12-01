package com.example.services

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import com.example.types.InlineImagePart
import com.example.utils.MikasaError
import com.example.utils.MikasaErrorCategory
import com.example.utils.MikasaLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class PreprocessedImage(
    val mimeType: String,
    val base64Data: String,
    val width: Int,
    val height: Int,
    val byteSize: Int
) {
    fun toInlineImagePart(): InlineImagePart = InlineImagePart(
        mimeType = mimeType,
        base64Data = base64Data
    )
}

sealed interface ImagePreprocessResult {
    data class Success(val image: PreprocessedImage) : ImagePreprocessResult
    data class Failure(val error: MikasaError) : ImagePreprocessResult
}

/**
 * Off-main-thread image decoding, orientation fix, downscaling (max 1024px),
 * and JPEG compression for Gemini multimodal inlineData payloads.
 */
class ImagePreprocessor(context: Context) {
    private val contentResolver: ContentResolver = context.applicationContext.contentResolver

    suspend fun preprocessUri(
        uriString: String,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): ImagePreprocessResult = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) {
            return@withContext ImagePreprocessResult.Failure(
                MikasaError(
                    category = MikasaErrorCategory.CAMERA_ERROR,
                    userMessage = "Selected image path valid nahi hai."
                )
            )
        }
        try {
            val uri = Uri.parse(uriString)
            val rawBytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext ImagePreprocessResult.Failure(
                    MikasaError(
                        category = MikasaErrorCategory.PERMISSION_ERROR,
                        userMessage = "Photo read nahi ho payi. Dobara photo select karo."
                    )
                )
            val rotationDegrees = readExifRotationIfJpeg(rawBytes)
            preprocessBytesInternal(
                bytes = rawBytes,
                rotationDegrees = rotationDegrees,
                maxDimension = maxDimension,
                jpegQuality = jpegQuality
            )
        } catch (se: SecurityException) {
            MikasaLogger.w(TAG, "Permission missing reading image URI", null)
            ImagePreprocessResult.Failure(
                MikasaError(
                    category = MikasaErrorCategory.PERMISSION_ERROR,
                    userMessage = "Photo read karne ki permission expire ho gayi. Photo dobara attach karo.",
                    developerMessage = se.message.orEmpty()
                )
            )
        } catch (t: Throwable) {
            MikasaLogger.e(TAG, "Failed preprocessing URI image", t)
            ImagePreprocessResult.Failure(
                MikasaError(
                    category = MikasaErrorCategory.UNKNOWN_ERROR,
                    userMessage = "Image process karne me error aayi. Doosri photo try karo.",
                    developerMessage = t.message.orEmpty()
                )
            )
        }
    }

    suspend fun preprocessBytes(
        bytes: ByteArray,
        rotationDegrees: Int = 0,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): ImagePreprocessResult = withContext(Dispatchers.IO) {
        preprocessBytesInternal(bytes, rotationDegrees, maxDimension, jpegQuality)
    }

    private fun preprocessBytesInternal(
        bytes: ByteArray,
        rotationDegrees: Int,
        maxDimension: Int,
        jpegQuality: Int
    ): ImagePreprocessResult {
        if (bytes.isEmpty()) {
            return ImagePreprocessResult.Failure(
                MikasaError(
                    category = MikasaErrorCategory.CAMERA_ERROR,
                    userMessage = "Image empty hai, kuch capture nahi hua."
                )
            )
        }

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return ImagePreprocessResult.Failure(
                    MikasaError(
                        category = MikasaErrorCategory.CAMERA_ERROR,
                        userMessage = "Image format readable nahi hai."
                    )
                )
            }

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return ImagePreprocessResult.Failure(
                    MikasaError(
                        category = MikasaErrorCategory.CAMERA_ERROR,
                        userMessage = "Image decode fail hui."
                    )
                )

            val rotated = rotateBitmapIfNeeded(decoded, rotationDegrees)
            if (rotated !== decoded) decoded.recycle()

            val scaled = scaleDownIfNeeded(rotated, maxDimension)
            if (scaled !== rotated) rotated.recycle()

            val outStream = ByteArrayOutputStream()
            val clampedQuality = jpegQuality.coerceIn(50, 90)
            scaled.compress(Bitmap.CompressFormat.JPEG, clampedQuality, outStream)
            val outWidth = scaled.width
            val outHeight = scaled.height
            scaled.recycle()

            val compressedBytes = outStream.toByteArray()
            val base64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)

            ImagePreprocessResult.Success(
                PreprocessedImage(
                    mimeType = "image/jpeg",
                    base64Data = base64,
                    width = outWidth,
                    height = outHeight,
                    byteSize = compressedBytes.size
                )
            )
        } catch (oom: OutOfMemoryError) {
            MikasaLogger.e(TAG, "OOM while preprocessing image", oom)
            ImagePreprocessResult.Failure(
                MikasaError(
                    category = MikasaErrorCategory.CAMERA_ERROR,
                    userMessage = "Image bahut badi hai, memory limit cross ho gayi."
                )
            )
        } catch (t: Throwable) {
            MikasaLogger.e(TAG, "Failed preprocessing image bytes", t)
            ImagePreprocessResult.Failure(
                MikasaError(
                    category = MikasaErrorCategory.CAMERA_ERROR,
                    userMessage = "Image ready nahi ho payi. Dobara try karo.",
                    developerMessage = t.message.orEmpty()
                )
            )
        }
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
        val normalized = ((rotationDegrees % 360) + 360) % 360
        if (normalized == 0) return bitmap
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetWidth = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    /**
     * Lightweight JPEG APP1/TIFF Orientation parser so EXIF rotation works without adding androidx.exifinterface dependency.
     */
    private fun readExifRotationIfJpeg(data: ByteArray): Int {
        if (data.size < 12 || (data[0] != 0xFF.toByte() || data[1] != 0xD8.toByte())) return 0
        var offset = 2
        while (offset + 4 < data.size) {
            if (data[offset] != 0xFF.toByte()) break
            val marker = data[offset + 1].toInt() and 0xFF
            if (marker == 0xD9 || marker == 0xDA) break
            val segmentLength = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
            if (segmentLength < 2 || offset + 2 + segmentLength > data.size) break
            if (marker == 0xE1 && segmentLength > 8) {
                val exifHeaderMatches =
                    data[offset + 4] == 'E'.code.toByte() &&
                        data[offset + 5] == 'x'.code.toByte() &&
                        data[offset + 6] == 'i'.code.toByte() &&
                        data[offset + 7] == 'f'.code.toByte()
                if (exifHeaderMatches) {
                    return parseTiffOrientation(data, offset + 10, offset + 2 + segmentLength)
                }
            }
            offset += 2 + segmentLength
        }
        return 0
    }

    private fun parseTiffOrientation(data: ByteArray, tiffStart: Int, limit: Int): Int {
        if (tiffStart + 8 > limit) return 0
        val littleEndian = when {
            data[tiffStart] == 'I'.code.toByte() && data[tiffStart + 1] == 'I'.code.toByte() -> true
            data[tiffStart] == 'M'.code.toByte() && data[tiffStart + 1] == 'M'.code.toByte() -> false
            else -> return 0
        }
        fun readU16(pos: Int): Int {
            if (pos + 2 > limit) return 0
            val b0 = data[pos].toInt() and 0xFF
            val b1 = data[pos + 1].toInt() and 0xFF
            return if (littleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
        }
        fun readU32(pos: Int): Int {
            if (pos + 4 > limit) return 0
            val b0 = data[pos].toInt() and 0xFF
            val b1 = data[pos + 1].toInt() and 0xFF
            val b2 = data[pos + 2].toInt() and 0xFF
            val b3 = data[pos + 3].toInt() and 0xFF
            return if (littleEndian) {
                (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
            } else {
                (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
            }
        }
        val ifdOffset = readU32(tiffStart + 4)
        val ifdPos = tiffStart + ifdOffset
        if (ifdPos + 2 > limit) return 0
        val entryCount = readU16(ifdPos)
        for (i in 0 until entryCount) {
            val entryPos = ifdPos + 2 + i * 12
            if (entryPos + 12 > limit) break
            val tag = readU16(entryPos)
            if (tag == 0x0112) {
                val orientation = readU16(entryPos + 8)
                return when (orientation) {
                    3 -> 180
                    6 -> 90
                    8 -> 270
                    else -> 0
                }
            }
        }
        return 0
    }

    companion object {
        private const val TAG = "ImagePreprocessor"
        const val DEFAULT_MAX_DIMENSION = 1024
        const val DEFAULT_JPEG_QUALITY = 82

        fun computeInSampleSize(rawWidth: Int, rawHeight: Int, maxDimension: Int): Int {
            var inSampleSize = 1
            if (rawHeight > maxDimension || rawWidth > maxDimension) {
                var halfHeight = rawHeight / 2
                var halfWidth = rawWidth / 2
                while ((halfHeight / inSampleSize) >= maxDimension && (halfWidth / inSampleSize) >= maxDimension) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize.coerceAtLeast(1)
        }
    }
}
