package com.arnote.app.ui.ar

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.util.Log
import android.view.PixelCopy
import android.view.View
import com.google.ar.core.Frame
import io.github.sceneview.ar.ARSceneView
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

object ArFrameUtil {

    private const val TAG = "ArFrameUtil"

    /**
     * Best-effort capture of the current AR scene as a JPEG.
     *
     * Preferred path: pull the raw YUV frame out of ARCore via `frame.acquireCameraImage()`
     * and encode it to JPEG. This always produces a real camera image regardless of how
     * SceneView composites its GL surface.
     *
     * Fallback path: `PixelCopy` on the Activity window — this is what older code used,
     * but for a SurfaceView-backed GL scene it often returns an all-black bitmap (the
     * GL contents are not part of the window composition on some devices).
     */
    suspend fun captureJpeg(view: ARSceneView, quality: Int = 85): ByteArray {
        val frame = view.frame
        if (frame != null) {
            val cam = runCatching { captureCameraJpeg(frame, quality) }
                .onFailure { Log.w(TAG, "acquireCameraImage failed", it) }
                .getOrNull()
            if (cam != null && cam.isNotEmpty()) {
                Log.d(TAG, "captureJpeg via cameraImage: ${cam.size} bytes")
                return cam
            }
        } else {
            Log.w(TAG, "view.frame == null, falling back to PixelCopy")
        }

        val bitmap = pixelCopy(view) ?: run {
            Log.w(TAG, "pixelCopy returned null")
            return ByteArray(0)
        }
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        bitmap.recycle()
        val bytes = stream.toByteArray()
        Log.d(TAG, "captureJpeg via pixelCopy fallback: ${bytes.size} bytes")
        return bytes
    }

    private fun captureCameraJpeg(frame: Frame, quality: Int): ByteArray {
        val image: Image = frame.acquireCameraImage()
        try {
            val nv21 = yuv420ToNv21(image)
            val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), quality, out)
            val landscape = out.toByteArray()
            // ARCore returns the camera image in sensor orientation (usually landscape).
            // Rotate 90° clockwise so the scene looks upright when opened in an image viewer.
            return rotateJpegClockwise90(landscape, quality)
        } finally {
            image.close()
        }
    }

    /** Convert a YUV_420_888 Image to a tightly-packed NV21 byte array. */
    private fun yuv420ToNv21(image: Image): ByteArray {
        val w = image.width
        val h = image.height
        val ySize = w * h
        val uvSize = w * h / 4
        val nv21 = ByteArray(ySize + uvSize * 2)

        val planes = image.planes
        val yBuffer = planes[0].buffer.duplicate()
        val uBuffer = planes[1].buffer.duplicate()
        val vBuffer = planes[2].buffer.duplicate()

        // --- Y plane ---
        val yRowStride = planes[0].rowStride
        val yPixelStride = planes[0].pixelStride
        var pos = 0
        if (yPixelStride == 1 && yRowStride == w) {
            yBuffer.position(0)
            yBuffer.get(nv21, 0, ySize)
            pos = ySize
        } else {
            for (row in 0 until h) {
                var col = 0
                yBuffer.position(row * yRowStride)
                while (col < w) {
                    nv21[pos++] = yBuffer.get()
                    // skip remaining pixelStride-1 bytes if present
                    if (yPixelStride > 1 && col < w - 1) {
                        yBuffer.position(yBuffer.position() + (yPixelStride - 1))
                    }
                    col++
                }
            }
        }

        // --- VU interleaved (NV21 = Y then VUVUVU...) ---
        val uvRowStride = planes[1].rowStride
        val uvPixelStride = planes[1].pixelStride
        for (row in 0 until h / 2) {
            for (col in 0 until w / 2) {
                val uvIndex = row * uvRowStride + col * uvPixelStride
                nv21[pos++] = vBuffer.get(uvIndex)
                nv21[pos++] = uBuffer.get(uvIndex)
            }
        }
        return nv21
    }

    private fun rotateJpegClockwise90(jpeg: ByteArray, quality: Int): ByteArray {
        val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        return try {
            val m = Matrix().apply { postRotate(90f) }
            val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            val out = ByteArrayOutputStream()
            rotated.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (rotated !== src) rotated.recycle()
            src.recycle()
            out.toByteArray()
        } catch (t: Throwable) {
            Log.w(TAG, "rotate failed, keeping original orientation", t)
            src.recycle()
            jpeg
        }
    }

    fun captureJpegOrEmpty(view: ARSceneView): ByteArray =
        try {
            kotlinx.coroutines.runBlocking { captureJpeg(view) }
        } catch (_: Throwable) { ByteArray(0) }

    private suspend fun pixelCopy(view: View): Bitmap? = suspendCoroutine { cont ->
        val width = view.width
        val height = view.height
        if (width <= 0 || height <= 0) { cont.resume(null); return@suspendCoroutine }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val window = (view.context as? android.app.Activity)?.window ?: run {
            cont.resume(null); return@suspendCoroutine
        }
        try {
            PixelCopy.request(window, bmp, { result ->
                cont.resume(if (result == PixelCopy.SUCCESS) bmp else null)
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        } catch (_: Throwable) {
            cont.resume(null)
        }
    }
}
