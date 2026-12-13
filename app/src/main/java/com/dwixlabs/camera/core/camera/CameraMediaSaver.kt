package com.dwixlabs.camera.core.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageProxy
import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraLook
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.FilterAdjustments
import com.dwixlabs.camera.domain.model.PhotoResolutionOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CameraMediaSaver @Inject constructor() {

    private val fileNameFormat = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)

    suspend fun saveCapturedPhoto(
        context: Context,
        imageProxy: ImageProxy,
        aspectRatio: CameraAspectRatio,
        resolution: PhotoResolutionOption,
        filter: CameraFilterPreset,
        adjustments: FilterAdjustments,
        mirrorHorizontally: Boolean,
        look: CameraLook = CameraLook.None,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val buffer = imageProxy.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)

            val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: error("Failed to decode captured image")

            val oriented = applyTransform(
                bitmap = rawBitmap,
                rotationDegrees = imageProxy.imageInfo.rotationDegrees.toFloat(),
                mirror = mirrorHorizontally,
            )
            if (oriented !== rawBitmap) rawBitmap.recycle()

            val cropped = cropToAspect(oriented, aspectRatio)
            if (cropped !== oriented) oriented.recycle()

            val scaled = scaleToMaxEdge(cropped, resolution.maxLongEdgePx)
            if (scaled !== cropped) cropped.recycle()

            val filtered = ImageFilterProcessor.applyToBitmap(
                source = scaled,
                preset = filter,
                adjustments = adjustments,
                extraColorMatrix = CuteLookEngine.colorMatrixOrNull(look),
            )
            if (filtered !== scaled) scaled.recycle()

            // Efek overlay (sparkle/hearts/polaroid/...) digambar in-place bila bitmap mutable.
            val processed = CuteLookEngine.applyEffect(filtered, look)
            if (processed !== filtered) filtered.recycle()

            val uri = insertPhotoIntoMediaStore(context, processed)
            processed.recycle()
            uri
        }
    }

    fun buildVideoContentValues(): ContentValues {
        val timestamp = synchronized(fileNameFormat) { fileNameFormat.format(Date()) }
        return ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "DWIX_VID_$timestamp.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/DWIXCamera")
            }
        }
    }

    private fun insertPhotoIntoMediaStore(context: Context, bitmap: Bitmap): Uri {
        val timestamp = synchronized(fileNameFormat) { fileNameFormat.format(Date()) }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "DWIX_IMG_$timestamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/DWIXCamera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore insert failed")

        resolver.openOutputStream(uri)?.use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream)) {
                error("JPEG compression failed")
            }
        } ?: error("Unable to open MediaStore output stream")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }

    private fun applyTransform(bitmap: Bitmap, rotationDegrees: Float, mirror: Boolean): Bitmap {
        if (rotationDegrees == 0f && !mirror) return bitmap
        val matrix = Matrix().apply {
            if (rotationDegrees != 0f) postRotate(rotationDegrees)
            if (mirror) postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** Center-crop ke rasio bingkai preview (1:1, 4:5, 4:3, 9:16) supaya hasil foto == yang terlihat. */
    private fun cropToAspect(bitmap: Bitmap, ratio: CameraAspectRatio): Bitmap {
        val target = ratio.ratioFloat // lebar / tinggi
        val current = bitmap.width.toFloat() / bitmap.height.toFloat()
        if (abs(current - target) < 0.005f) return bitmap
        val newW: Int
        val newH: Int
        if (current > target) {
            newH = bitmap.height
            newW = (bitmap.height * target).roundToInt().coerceIn(1, bitmap.width)
        } else {
            newW = bitmap.width
            newH = (bitmap.width / target).roundToInt().coerceIn(1, bitmap.height)
        }
        val x = (bitmap.width - newW) / 2
        val y = (bitmap.height - newH) / 2
        return Bitmap.createBitmap(bitmap, x, y, newW, newH)
    }

    private fun scaleToMaxEdge(bitmap: Bitmap, maxEdge: Int?): Bitmap {
        if (maxEdge == null) return bitmap
        val longEdge = maxOf(bitmap.width, bitmap.height)
        if (longEdge <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / longEdge.toFloat()
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
