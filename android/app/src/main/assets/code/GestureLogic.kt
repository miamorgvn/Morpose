package com.gesturecam

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.hypot

enum class Gesture(val label: String) {
    NONE(""),
    THUMB_UP("Jempol"),
    THUMB_DOWN("Jempol bawah"),
    LOVE("Love"),
    METAL("Metal")
}

/** pts = 21 titik landmark dalam koordinat piksel gambar kamera. */
data class HandData(
    val pts: List<PointF>,
    val isLeft: Boolean,
    val fingers: Int,
    val gesture: Gesture
)

data class FrameResult(
    val hands: List<HandData>,
    val rain: Boolean,
    val love: Boolean,
    val disco: Boolean,
    val imgW: Int,
    val imgH: Int
)

object GestureLogic {

    // ====== Angka sensitivitas. Kalau gestur susah kedeteksi, ubah di sini ======
    private const val EXTEND_RATIO = 1.10f       // jari dianggap lurus kalau ujungnya lebih jauh dari pergelangan
    private const val THUMB_OUT_RATIO = 0.62f    // jempol dianggap keluar
    private const val THUMB_VERTICAL_RATIO = 0.35f
    private const val PINCH_RATIO = 0.30f        // jempol+telunjuk nempel (finger heart)
    private const val HEART_INDEX_RATIO = 0.70f  // love dua tangan: ujung telunjuk ketemu
    private const val HEART_THUMB_RATIO = 0.90f  // love dua tangan: ujung jempol ketemu
    // ============================================================================

    private fun dist(a: PointF, b: PointF) = hypot(a.x - b.x, a.y - b.y)

    private fun fingerUp(p: List<PointF>, tip: Int, pip: Int) =
        dist(p[tip], p[0]) > dist(p[pip], p[0]) * EXTEND_RATIO

    private fun handSize(p: List<PointF>) = dist(p[0], p[9]).coerceAtLeast(1f)

    private fun thumbOut(p: List<PointF>): Boolean {
        val hs = handSize(p)
        return dist(p[4], p[5]) > hs * THUMB_OUT_RATIO &&
            dist(p[4], p[17]) > dist(p[3], p[17]) * 1.05f
    }

    /** raw = pasangan (21 titik piksel, apakah tangan kiri user). */
    fun analyze(raw: List<Pair<List<PointF>, Boolean>>, imgW: Int, imgH: Int): FrameResult {
        val hands = ArrayList<HandData>()

        for ((p, isLeft) in raw) {
            if (p.size < 21) continue
            val hs = handSize(p)
            val thumb = thumbOut(p)
            val idx = fingerUp(p, 8, 6)
            val mid = fingerUp(p, 12, 10)
            val ring = fingerUp(p, 16, 14)
            val pinky = fingerUp(p, 20, 18)
            val count = listOf(thumb, idx, mid, ring, pinky).count { it }

            var g = Gesture.NONE
            if (idx && pinky && !mid && !ring) {
                g = Gesture.METAL
            } else if (!mid && !ring && !pinky && dist(p[4], p[8]) < hs * PINCH_RATIO) {
                g = Gesture.LOVE
            } else if (thumb && !idx && !mid && !ring && !pinky) {
                val dy = p[4].y - p[2].y
                val dx = abs(p[4].x - p[2].x)
                if (dy > 0 && dy > dx && dy > hs * THUMB_VERTICAL_RATIO) g = Gesture.THUMB_DOWN
                else if (dy < 0 && -dy > dx && -dy > hs * THUMB_VERTICAL_RATIO) g = Gesture.THUMB_UP
            }
            hands.add(HandData(p, isLeft, count, g))
        }

        // Love dua tangan (bentuk hati): ujung telunjuk ketemu di atas, ujung jempol ketemu di bawah
        var twoHandHeart = false
        if (hands.size == 2) {
            val a = hands[0].pts
            val b = hands[1].pts
            val hs = (handSize(a) + handSize(b)) / 2f
            if (dist(a[8], b[8]) < hs * HEART_INDEX_RATIO && dist(a[4], b[4]) < hs * HEART_THUMB_RATIO) {
                twoHandHeart = true
                for (i in hands.indices) {
                    if (hands[i].gesture == Gesture.NONE) hands[i] = hands[i].copy(gesture = Gesture.LOVE)
                }
            }
        }

        val rain = hands.any { it.gesture == Gesture.THUMB_DOWN }
        val disco = hands.any { it.gesture == Gesture.METAL }
        val love = twoHandHeart || hands.any { it.gesture == Gesture.LOVE }
        return FrameResult(hands, rain, love, disco, imgW, imgH)
    }
}
