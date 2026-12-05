package com.gesturecam

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.content.res.Resources
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val Int.dp: Int get() = (this * Resources.getSystem().displayMetrics.density).toInt()
private val Float.dp: Float get() = this * Resources.getSystem().displayMetrics.density

class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var effects: EffectsView
    private lateinit var status: TextView
    private lateinit var cameraWindow: FrameLayout
    private lateinit var codeView: CodeBackgroundView
    private lateinit var miniBar: View
    private lateinit var minimizeBtn: TextView
    private lateinit var bottomBar: View

    private var tracker: HandTracker? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    @Volatile private var front = true
    @Volatile private var destroyed = false
    private var minimized = false

    // Bitmap/buffer dipakai ulang antar frame: tanpa alokasi per frame -> tanpa jeda GC.
    private var frameBitmap: Bitmap? = null
    private var uprightBitmap: Bitmap? = null
    private var uprightCanvas: Canvas? = null
    private var rowBuf: ByteArray? = null
    private var packedBuf: ByteArray? = null

    private val miniOutline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, 14.dp.toFloat())
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                prepareAndStart()
            } else {
                status.text = "Izin kamera ditolak. Buka Pengaturan > Aplikasi > GestureCam > Izin, lalu aktifkan Kamera."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        effects = findViewById(R.id.effectsView)
        status = findViewById(R.id.statusText)
        cameraWindow = findViewById(R.id.cameraWindow)
        codeView = findViewById(R.id.codeView)
        miniBar = findViewById(R.id.miniBar)
        minimizeBtn = findViewById(R.id.minimizeBtn)
        bottomBar = findViewById(R.id.bottomBar)

        effects.effectScale = 1f
        findViewById<SeekBar>(R.id.sizeSeek).setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    effects.effectScale = 0.5f + progress / 100f   // 0.5x .. 2.0x
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            }
        )

        findViewById<Button>(R.id.switchBtn).setOnClickListener { flipCamera() }
        findViewById<View>(R.id.miniFlipBtn).setOnClickListener { flipCamera() }
        findViewById<View>(R.id.miniRestoreBtn).setOnClickListener { setMinimized(false) }
        minimizeBtn.setOnClickListener { setMinimized(true) }

        setupWindowDrag()

        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) prepareAndStart() else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // ---------------------------------------------------------------- MINIMIZE
    /** Depan <-> belakang; efek dan deteksi tetap jalan. */
    private fun flipCamera() {
        front = !front
        tracker?.isFront = front
        bindCamera()
    }

    /** True = kamera jadi jendela kecil yang bisa digeser di atas background kode. */
    private fun setMinimized(m: Boolean) {
        minimized = m
        if (m) {
            val dm = resources.displayMetrics
            val winW = (dm.widthPixels * 0.42f).toInt().coerceIn(220, dm.widthPixels)
            val winH = min(winW * 4 / 3, (dm.heightPixels * 0.52f).toInt())

            val p = FrameLayout.LayoutParams(winW, winH, Gravity.START or Gravity.BOTTOM)
            p.leftMargin = 12.dp
            p.bottomMargin = 12.dp
            cameraWindow.layoutParams = p
            cameraWindow.translationX = 0f
            cameraWindow.translationY = 0f
            cameraWindow.clipToOutline = true
            cameraWindow.outlineProvider = miniOutline
            cameraWindow.elevation = 12f.dp
            cameraWindow.foreground = GradientDrawable().apply {
                setStroke((1.4f.dp).toInt(), 0xFF555555.toInt())
                cornerRadius = 14.dp.toFloat()
            }

            codeView.visibility = View.VISIBLE
            codeView.resetAnimation()
            miniBar.visibility = View.VISIBLE
            minimizeBtn.visibility = View.GONE
            bottomBar.visibility = View.GONE
            status.visibility = View.GONE
        } else {
            cameraWindow.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            cameraWindow.translationX = 0f
            cameraWindow.translationY = 0f
            cameraWindow.clipToOutline = false
            cameraWindow.outlineProvider = ViewOutlineProvider.BACKGROUND
            cameraWindow.elevation = 0f
            cameraWindow.foreground = null

            codeView.visibility = View.GONE
            miniBar.visibility = View.GONE
            minimizeBtn.visibility = View.VISIBLE
            bottomBar.visibility = View.VISIBLE
            status.visibility = View.VISIBLE
        }
        cameraWindow.requestLayout()
    }

    /** Geser jendela mini dengan jari; ketuk (tanpa geser) untuk kembali fullscreen. */
    private fun setupWindowDrag() {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startTx = 0f
        var startTy = 0f
        var moved = false
        var downAt = 0L

        cameraWindow.setOnTouchListener { v, e ->
            if (!minimized) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startTx = v.translationX
                    startTy = v.translationY
                    moved = false
                    downAt = SystemClock.uptimeMillis()
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) moved = true
                    if (moved) {
                        val parent = v.parent as View
                        // posisi layout (tanpa translation) -> batas pergeseran agar tidak keluar layar
                        val minX = -v.left.toFloat()
                        val maxX = (parent.width - v.left - v.width).toFloat()
                        val minY = -v.top.toFloat()
                        val maxY = (parent.height - v.top - v.height).toFloat()
                        v.translationX = (startTx + dx).coerceIn(minX, max(maxX, minX))
                        v.translationY = (startTy + dy).coerceIn(minY, max(maxY, minY))
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && SystemClock.uptimeMillis() - downAt < 400L) setMinimized(false)
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    // ---------------------------------------------------------------- MODEL + KAMERA
    /** Siapkan model (unduh kalau belum ada) di thread terpisah, lalu nyalakan kamera. */
    private fun prepareAndStart() {
        status.visibility = View.VISIBLE
        status.text = "Menyiapkan model deteksi tangan..."
        Thread {
            try {
                val model = ModelProvider.load(applicationContext) { msg ->
                    runOnUiThread { if (!destroyed) status.text = msg }
                }
                val t = HandTracker(applicationContext, model) { result ->
                    runOnUiThread { effects.update(result) }
                }
                t.isFront = front
                runOnUiThread {
                    if (destroyed) {
                        t.close()
                        return@runOnUiThread
                    }
                    tracker = t
                    status.text = "Siap! Tunjukkan tangan ke kamera."
                    status.postDelayed({ status.visibility = View.GONE }, 4000)
                    bindCamera()
                }
            } catch (e: Exception) {
                Log.e("GestureCam", "prepare gagal", e)
                runOnUiThread {
                    if (!destroyed) {
                        status.text = "Gagal menyiapkan model: ${e.message}\n" +
                            "Pastikan internet nyala saat pertama kali buka app, lalu buka ulang."
                    }
                }
            }
        }.start()
    }

    private fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                // resolusi kecil (480x640) supaya deteksi ringan di HP kelas bawah;
                // ResolutionSelector = API pengganti setTargetResolution yang deprecated
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(480, 640),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            )
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { proxy -> analyze(proxy) }

                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA
                else CameraSelector.DEFAULT_BACK_CAMERA

                provider.unbindAll()
                provider.bindToLifecycle(this, selector, preview, analysis)
            } catch (e: Exception) {
                Log.e("GestureCam", "bindCamera gagal", e)
                status.visibility = View.VISIBLE
                status.text = "Gagal membuka kamera: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /**
     * Jalur frame hemat alokasi: buffer kamera disalin ke bitmap yang dipakai ulang
     * (menangani row stride), lalu dirotasi/dicerminkan dengan Canvas yang sama.
     * Dulu: toBitmap() + Bitmap.createBitmap(matrix) tiap frame = 2 alokasi besar
     * per frame di 480x640 (~2,4 MB) -> GC berdeg-deg dan frame drop di HP kecil.
     */
    private fun analyze(proxy: ImageProxy) {
        try {
            val t = tracker
            if (t == null || destroyed) return
            if (proxy.format != PixelFormat.RGBA_8888) return

            val w = proxy.width
            val h = proxy.height
            val plane = proxy.planes[0]
            val rowStride = plane.rowStride
            val rowLen = w * 4

            // 1) isi frameBitmap (dipakai ulang) dari buffer kamera
            val fb = ensureBitmap(frameBitmap, w, h)
            frameBitmap = fb
            if (fb == null) return
            val buffer = plane.buffer
            buffer.rewind()
            if (rowStride == rowLen) {
                fb.copyPixelsFromBuffer(buffer)
            } else {
                val total = rowStride * h
                var rb = rowBuf
                if (rb == null || rb.size < total) rb = ByteArray(total)
                rowBuf = rb
                val avail = min(total, buffer.remaining())
                buffer.get(rb, 0, avail)
                var pb = packedBuf
                if (pb == null || pb.size < rowLen * h) pb = ByteArray(rowLen * h)
                packedBuf = pb
                var y = 0
                while (y < h) {
                    System.arraycopy(rb, y * rowStride, pb, y * rowLen, rowLen)
                    y++
                }
                fb.copyPixelsFromBuffer(ByteBuffer.wrap(pb))
            }

            // 2) rotasi + mirror ke uprightBitmap (dipakai ulang), urutan sama seperti versi lama
            val rot = proxy.imageInfo.rotationDegrees
            val swap = rot == 90 || rot == 270
            val uw = if (swap) h else w
            val uh = if (swap) w else h
            val ub = ensureBitmap(uprightBitmap, uw, uh)
            uprightBitmap = ub
            if (ub == null) return
            val uc = uprightCanvas ?: Canvas(ub).also { uprightCanvas = it }
            uc.setBitmap(ub)
            uc.drawColor(Color.BLACK, PorterDuff.Mode.SRC)
            uc.save()
            uc.rotate(rot.toFloat(), uw / 2f, uh / 2f)
            if (front) uc.scale(-1f, 1f, uw / 2f, uh / 2f)   // cerminkan seperti preview kamera depan
            uc.drawBitmap(fb, 0f, 0f, null)
            uc.restore()

            t.detect(ub, SystemClock.uptimeMillis())
        } catch (e: Exception) {
            Log.e("GestureCam", "analyze: ${e.message}")
        } finally {
            proxy.close()
        }
    }

    private fun ensureBitmap(cur: Bitmap?, w: Int, h: Int): Bitmap? {
        if (cur != null && cur.width == w && cur.height == h && !cur.isRecycled) return cur
        return try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            Log.e("GestureCam", "gagal alokasi bitmap ${w}x${h}: ${e.message}")
            null
        }
    }

    override fun onDestroy() {
        destroyed = true
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        analysisExecutor.shutdown()
        try {
            analysisExecutor.awaitTermination(500, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        }
        tracker?.close()
        super.onDestroy()
    }
}
