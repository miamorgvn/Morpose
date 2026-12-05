package com.gesturecam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.nio.ByteBuffer

class HandTracker(
    context: Context,
    model: ByteBuffer,
    private val onOutput: (FrameResult) -> Unit
) {
    /** true = kamera depan (gambar sudah dicerminkan sebelum dikirim ke sini). */
    @Volatile
    var isFront = true

    @Volatile private var imgW = 1
    @Volatile private var imgH = 1
    private var lastTs = 0L
    private val landmarker: HandLandmarker

    init {
        val base = BaseOptions.builder().setModelAssetBuffer(model).build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(2)
            .setMinHandDetectionConfidence(0.5f)
            .setMinHandPresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setResultListener { result, _ -> handle(result) }
            .setErrorListener { e -> Log.e("HandTracker", "MediaPipe error", e) }
            .build()
        landmarker = HandLandmarker.createFromOptions(context, options)
    }

    @Synchronized
    fun detect(bitmap: Bitmap, timestampMs: Long) {
        imgW = bitmap.width
        imgH = bitmap.height
        val ts = if (timestampMs <= lastTs) lastTs + 1 else timestampMs
        lastTs = ts
        landmarker.detectAsync(BitmapImageBuilder(bitmap).build(), ts)
    }

    private fun handle(result: HandLandmarkerResult) {
        val w = imgW
        val h = imgH
        val raw = ArrayList<Pair<List<PointF>, Boolean>>()
        val landmarks = result.landmarks()
        val handedness = result.handedness()
        for (i in landmarks.indices) {
            val pts = landmarks[i].map { PointF(it.x() * w, it.y() * h) }
            val name = handedness.getOrNull(i)?.firstOrNull()?.categoryName() ?: "Left"
            // MediaPipe menganggap gambar sudah mirror (selfie). Kamera belakang tidak mirror -> dibalik.
            val isLeft = if (isFront) name == "Left" else name == "Right"
            raw.add(Pair(pts, isLeft))
        }
        onOutput(GestureLogic.analyze(raw, w, h))
    }

    fun close() {
        try {
            landmarker.close()
        } catch (e: Exception) {
            Log.w("HandTracker", "close: ${e.message}")
        }
    }
}
