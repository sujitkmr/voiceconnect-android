package com.voiceconnect.simple

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.FaceDetector
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Test hook: emulators have no real face, so CI passes the check without the camera. */
object FaceCheckConfig {
    @Volatile var fake = false
}

/**
 * Live front-camera preview that looks for one real face, entirely on the phone.
 * Uses Android's built-in face detector, so no extra library or download is needed.
 * Frames are only held in memory for a moment: nothing is saved, uploaded or shown anywhere else.
 * Calls [onFace] after a face is seen in 3 frames in a row.
 */
@Composable
fun FaceCamera(modifier: Modifier, onLooking: (Boolean) -> Unit, onFace: () -> Unit, onError: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = androidx.compose.runtime.remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val done = AtomicBoolean(false)
        var hits = 0
        var last = 0L
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val provider = runCatching { future.get() }.getOrElse { onError("Camera not available"); return@addListener }
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(executor) { image ->
                try {
                    val now = System.currentTimeMillis()
                    if (done.get() || now - last < 250) return@setAnalyzer
                    last = now
                    val found = image.toBitmap().let { b -> hasFace(b, image.imageInfo.rotationDegrees).also { b.recycle() } }
                    hits = if (found) hits + 1 else 0
                    ContextCompat.getMainExecutor(ctx).execute { onLooking(hits > 0) }
                    if (hits >= 3 && done.compareAndSet(false, true)) ContextCompat.getMainExecutor(ctx).execute { onFace() }
                } catch (t: Throwable) {
                    Log.w("SimpleCall", "face check frame failed: ${t.message}")
                } finally {
                    image.close()
                }
            }
            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(owner, selector, preview, analysis)
            }.onFailure { onError("Couldn't open the camera: ${it.message}") }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            done.set(true)
            runCatching { future.get().unbindAll() }
            executor.shutdown()
        }
    }
    AndroidView({ previewView }, modifier)
}

/** Upright, small, RGB_565 copy (what android.media.FaceDetector needs), then look for one face. */
private fun hasFace(src: Bitmap, rotation: Int): Boolean {
    val w = 320
    val scale = w.toFloat() / maxOf(src.width, src.height)
    val m = Matrix().apply { postScale(scale, scale); postRotate(rotation.toFloat()) }
    val upright = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    val evenW = upright.width and 1.inv()
    val small = upright.copy(Bitmap.Config.RGB_565, false).let {
        if (it.width == evenW) it else Bitmap.createBitmap(it, 0, 0, evenW, it.height).also { _ -> it.recycle() }
    }
    upright.recycle()
    return try {
        val faces = arrayOfNulls<FaceDetector.Face>(1)
        val n = FaceDetector(small.width, small.height, 1).findFaces(small, faces)
        n > 0 && faces[0]!!.let { it.confidence() >= 0.4f && it.eyesDistance() >= small.width * 0.08f }
    } finally {
        small.recycle()
    }
}
