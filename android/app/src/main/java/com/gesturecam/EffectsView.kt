package com.gesturecam

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lapisan di atas preview kamera: menggambar kerangka tangan, label jari,
 * dan efek (hujan+petir, spam love, disko+laser).
 */
class EffectsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** 0.5 .. 2.0, diatur dari slider "Ukuran". */
    var effectScale = 1f

    private companion object {
        const val HOLD_MS = 350L
        val CONNECTIONS = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 4,
            0 to 5, 5 to 6, 6 to 7, 7 to 8,
            5 to 9, 9 to 10, 10 to 11, 11 to 12,
            9 to 13, 13 to 14, 14 to 15, 15 to 16,
            13 to 17, 17 to 18, 18 to 19, 19 to 20,
            0 to 17
        )
        val HEART_COLORS = intArrayOf(
            0xFFFF1744.toInt(), 0xFFFF4081.toInt(), 0xFFF50057.toInt(),
            0xFFFF80AB.toInt(), 0xFFE91E63.toInt()
        )
    }

    private class Drop(var x: Float, var y: Float, val speed: Float, val len: Float)

    private class Heart(
        val x: Float, var y: Float, val vy: Float, val size: Float,
        val color: Int, val sway: Float, val phase: Float, var life: Float
    )

    private var hands: List<HandData> = emptyList()
    private var imgW = 1
    private var imgH = 1

    private var rainUntil = 0L
    private var loveUntil = 0L
    private var discoUntil = 0L
    private var lastFrameMs = 0L

    private val drops = ArrayList<Drop>()
    private val hearts = ArrayList<Heart>()
    private var flash = 0f
    private var bolt: List<PointF>? = null
    private var boltUntil = 0L
    private var nextBoltAt = 0L

    /** Partikel disesuaikan dengan luas view: HP layar kecil & jendela mini pakai jumlah lebih sedikit. */
    private val maxDrops: Int
        get() = (450f * areaFactor()).toInt().coerceIn(100, 450)
    private val maxHearts: Int
        get() = (250f * areaFactor()).toInt().coerceIn(60, 250)

    private fun areaFactor(): Float {
        val a = width.toFloat() * height.toFloat()
        val ref = 1080f * 2280f          // layar referensi dalam piksel
        return if (a <= 1f) 1f else (a / ref).coerceIn(0.4f, 1f)
    }

    private val dp = resources.displayMetrics.density

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(60, 255, 90)
        textSize = 15f * dp
        isFakeBoldText = true
        setShadowLayer(3f * dp, 0f, 0f, Color.BLACK)
    }
    private val gesturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(80, 230, 255)
        textSize = 13f * dp
        isFakeBoldText = true
        setShadowLayer(3f * dp, 0f, 0f, Color.BLACK)
    }
    private val boltPath = Path()
    private val heartPath = Path()

    fun update(r: FrameResult) {
        val now = SystemClock.uptimeMillis()
        hands = r.hands
        imgW = max(1, r.imgW)
        imgH = max(1, r.imgH)
        if (r.rain) rainUntil = now + HOLD_MS
        if (r.love) loveUntil = now + HOLD_MS
        if (r.disco) discoUntil = now + HOLD_MS
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f
        else ((now - lastFrameMs) / 1000f).coerceIn(0.001f, 0.1f)
        lastFrameMs = now

        val w = width.toFloat()
        val h = height.toFloat()
        val rainOn = now < rainUntil
        val loveOn = now < loveUntil
        val discoOn = now < discoUntil

        if (discoOn) drawDisco(canvas, now, w, h)
        drawRain(canvas, now, dt, w, h, rainOn)
        drawHearts(canvas, dt, w, h, loveOn)
        drawHands(canvas)

        if (isShown && windowVisibility == VISIBLE &&
            (rainOn || loveOn || discoOn || drops.isNotEmpty() || hearts.isNotEmpty() || flash > 0f)
        ) {
            postInvalidateOnAnimation()
        }
    }

    // ---------------------------------------------------------------- HUJAN + PETIR
    private fun drawRain(canvas: Canvas, now: Long, dt: Float, w: Float, h: Float, on: Boolean) {
        if (on) {
            if (drops.size < maxDrops) {
                repeat(7) {
                    drops.add(
                        Drop(
                            Random.nextFloat() * w,
                            -Random.nextFloat() * h * 0.15f,
                            (550f + Random.nextFloat() * 450f) * dp,
                            (14f + Random.nextFloat() * 18f) * dp * effectScale
                        )
                    )
                }
            }
            if (now >= nextBoltAt) {
                bolt = makeBolt(w, h)
                boltUntil = now + 230
                flash = 0.65f
                nextBoltAt = now + 900 + Random.nextInt(1600)
            }
        }

        if (drops.isNotEmpty()) {
            linePaint.color = Color.argb(170, 190, 215, 255)
            linePaint.strokeWidth = 1.6f * dp * effectScale
            val it = drops.iterator()
            while (it.hasNext()) {
                val d = it.next()
                d.y += d.speed * dt
                if (d.y - d.len > h) {
                    it.remove()
                    continue
                }
                canvas.drawLine(d.x - d.len * 0.1f, d.y - d.len, d.x, d.y, linePaint)
            }
        }

        if (flash > 0f) {
            fillPaint.color = Color.argb((flash * 255).toInt().coerceIn(0, 255), 255, 255, 255)
            canvas.drawRect(0f, 0f, w, h, fillPaint)
            flash = max(0f, flash - dt * 3.2f)
        }

        val b = bolt
        if (b != null) {
            if (now < boltUntil && b.size > 1) {
                boltPath.reset()
                boltPath.moveTo(b[0].x, b[0].y)
                for (i in 1 until b.size) boltPath.lineTo(b[i].x, b[i].y)
                linePaint.color = Color.argb(110, 170, 200, 255)
                linePaint.strokeWidth = 12f * dp * effectScale
                canvas.drawPath(boltPath, linePaint)
                linePaint.color = Color.WHITE
                linePaint.strokeWidth = 3.5f * dp * effectScale
                canvas.drawPath(boltPath, linePaint)
            } else {
                bolt = null
            }
        }
    }

    private fun makeBolt(w: Float, h: Float): List<PointF> {
        val pts = ArrayList<PointF>()
        var x = w * (0.2f + 0.6f * Random.nextFloat())
        var y = 0f
        pts.add(PointF(x, y))
        while (y < h * 0.65f) {
            y += h * (0.04f + 0.05f * Random.nextFloat())
            x += (Random.nextFloat() - 0.5f) * w * 0.14f
            pts.add(PointF(x, y))
        }
        return pts
    }

    // ---------------------------------------------------------------- SPAM LOVE
    private fun drawHearts(canvas: Canvas, dt: Float, w: Float, h: Float, on: Boolean) {
        if (on && hearts.size < maxHearts) {
            repeat(2) {
                val size = (18f + Random.nextFloat() * 30f) * dp * effectScale
                hearts.add(
                    Heart(
                        x = Random.nextFloat() * w,
                        y = h + size,
                        vy = (130f + Random.nextFloat() * 220f) * dp,
                        size = size,
                        color = HEART_COLORS[Random.nextInt(HEART_COLORS.size)],
                        sway = (8f + Random.nextFloat() * 22f) * dp,
                        phase = Random.nextFloat() * 6.28f,
                        life = 1f
                    )
                )
            }
        }
        if (hearts.isEmpty()) return

        val it = hearts.iterator()
        while (it.hasNext()) {
            val ht = it.next()
            ht.y -= ht.vy * dt
            ht.life -= dt * 0.2f
            if (ht.life <= 0f || ht.y < -ht.size) {
                it.remove()
                continue
            }
            val alpha = (min(1f, ht.life * 1.6f) * 255).toInt().coerceIn(0, 255)
            fillPaint.color = (ht.color and 0x00FFFFFF) or (alpha shl 24)
            val cx = ht.x + sin(ht.phase + (1f - ht.life) * 7f) * ht.sway
            buildHeart(cx, ht.y, ht.size)
            canvas.drawPath(heartPath, fillPaint)
        }
    }

    private fun buildHeart(cx: Float, cy: Float, s: Float) {
        heartPath.reset()
        heartPath.moveTo(cx, cy + s * 0.35f)
        heartPath.cubicTo(cx - s * 0.95f, cy - s * 0.1f, cx - s * 0.5f, cy - s * 0.85f, cx, cy - s * 0.35f)
        heartPath.cubicTo(cx + s * 0.5f, cy - s * 0.85f, cx + s * 0.95f, cy - s * 0.1f, cx, cy + s * 0.35f)
        heartPath.close()
    }

    // ---------------------------------------------------------------- DISKO + LASER
    private fun hsv(hue: Float, alpha: Int): Int =
        Color.HSVToColor(alpha, floatArrayOf(((hue % 360f) + 360f) % 360f, 0.9f, 1f))

    private fun drawDisco(canvas: Canvas, now: Long, w: Float, h: Float) {
        val t = now / 1000f
        val hue = (t * 90f) % 360f

        fillPaint.color = hsv(hue, 55)
        canvas.drawRect(0f, 0f, w, h, fillPaint)

        for (i in 0 until 5) {
            val cx = w * (0.5f + 0.45f * sin(t * (0.8f + i * 0.37f) + i))
            val cy = h * (0.5f + 0.4f * cos(t * (0.6f + i * 0.29f) + i * 2f))
            fillPaint.color = hsv(hue + i * 72f, 70)
            canvas.drawCircle(cx, cy, 90f * dp * effectScale, fillPaint)
        }

        val len = hypot(w, h)
        for (i in 0 until 10) {
            val fromTop = i < 5
            val ox = w * ((i % 5) / 4f)
            val oy = if (fromTop) 0f else h
            val base = if (fromTop) PI.toFloat() / 2f else -PI.toFloat() / 2f
            val ang = base + sin(t * (1.2f + i * 0.35f) + i * 1.7f) * 0.95f
            val ex = ox + cos(ang) * len
            val ey = oy + sin(ang) * len
            val c = hue * 1.5f + i * 36f

            linePaint.color = hsv(c, 70)
            linePaint.strokeWidth = 12f * dp * effectScale
            canvas.drawLine(ox, oy, ex, ey, linePaint)
            linePaint.color = hsv(c, 235)
            linePaint.strokeWidth = 3.2f * dp * effectScale
            canvas.drawLine(ox, oy, ex, ey, linePaint)
        }
    }

    // ---------------------------------------------------------------- TANGAN
    private fun drawHands(canvas: Canvas) {
        if (hands.isEmpty() || width == 0 || height == 0) return
        // Preview memakai FILL_CENTER: gambar diperbesar sampai menutup layar lalu dipotong tengahnya.
        val sc = max(width / imgW.toFloat(), height / imgH.toFloat())
        val offX = (width - imgW * sc) / 2f
        val offY = (height - imgH * sc) / 2f
        // di jendela mini, kerangka tangan diskalakan agar tetap proporsional
        val sk = (width / (320f * dp)).coerceIn(0.55f, 1f)

        for (hd in hands) {
            val p = hd.pts
            linePaint.color = Color.argb(200, 255, 255, 255)
            linePaint.strokeWidth = 2f * dp * sk
            for ((a, b) in CONNECTIONS) {
                canvas.drawLine(
                    offX + p[a].x * sc, offY + p[a].y * sc,
                    offX + p[b].x * sc, offY + p[b].y * sc, linePaint
                )
            }
            fillPaint.color = Color.rgb(255, 40, 40)
            for (pt in p) {
                canvas.drawCircle(offX + pt.x * sc, offY + pt.y * sc, 3.5f * dp * sk, fillPaint)
            }

            // Label hanya digambar kalau view cukup lebar; clamp-nya dijaga agar
            // tidak pernah min > max (dulu bisa crash IllegalArgumentException saat view sempit).
            if (width >= 260f * dp) {
                val wx = (offX + p[0].x * sc).coerceIn(8f * dp, max(8f * dp, width - 120f * dp))
                val wy = (offY + p[0].y * sc + 30f * dp).coerceIn(30f * dp, max(30f * dp, height - 40f * dp))
                val side = if (hd.isLeft) "Kiri" else "Kanan"
                canvas.drawText("$side: ${hd.fingers} jari", wx, wy, textPaint)
                if (hd.gesture != Gesture.NONE) {
                    canvas.drawText(hd.gesture.label, wx, wy + 18f * dp, gesturePaint)
                }
            }
        }
    }
}
