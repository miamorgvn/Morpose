package com.gesturecam

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Background gaya "VS Code" untuk mode kamera minimize:
 * editor gelap dengan nomor baris, syntax highlighting Kotlin,
 * animasi ngetik, minimap, dan status bar — memutar source code
 * asli aplikasi ini dari folder assets/code (berkas Kotlin).
 */
class CodeBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private companion object {
        val BG = Color.parseColor("#1E1E1E")
        val BG_TAB_BAR = Color.parseColor("#252526")
        val BG_TAB_ACTIVE = Color.parseColor("#1E1E1E")
        val BG_ACTIVITY = Color.parseColor("#333333")
        val BG_STATUS = Color.parseColor("#007ACC")
        val BG_LINE_HL = Color.parseColor("#2A2D2E")
        val BORDER = Color.parseColor("#3C3C3C")
        val C_LINENO = Color.parseColor("#858585")
        val C_DEFAULT = Color.parseColor("#D4D4D4")
        val C_KW_CONTROL = Color.parseColor("#C586C0")
        val C_KW_DECL = Color.parseColor("#569CD6")
        val C_STRING = Color.parseColor("#CE9178")
        val C_COMMENT = Color.parseColor("#6A9955")
        val C_NUMBER = Color.parseColor("#B5CEA8")
        val C_ANNOTATION = Color.parseColor("#DCDCAA")
        val C_TYPE = Color.parseColor("#4EC9B0")
        val C_FUN = Color.parseColor("#DCDCAA")
        val C_CURSOR = Color.parseColor("#AEAFAD")
        val C_TAB_DOT = Color.parseColor("#A19E9C")
        val C_ACTIVITY_ICON = Color.parseColor("#8A8A8A")
        val C_MM_SEEN = Color.parseColor("#6E7681")
        val C_MM_REST = Color.parseColor("#444C56")

        const val CHARS_PER_SEC = 430f

        val KW_CONTROL = hashSetOf(
            "if", "else", "for", "while", "return", "when", "do", "break", "continue",
            "try", "catch", "finally", "throw", "in", "is", "as"
        )
        val KW_DECL = hashSetOf(
            "package", "import", "class", "fun", "val", "var", "object", "interface",
            "override", "private", "public", "internal", "protected", "suspend", "data",
            "sealed", "enum", "companion", "this", "super", "null", "true", "false",
            "lateinit", "inline", "operator", "typealias", "by", "get", "set", "vararg",
            "out", "open", "abstract", "final", "const", "external", "init", "constructor",
            "expect", "actual", "where", "field", "it"
        )
    }

    /** Baris kode: teks + daftar potongan berwarna [start, len, warna, ...]. */
    private class Line(val text: String, val seg: IntArray)

    private class SourceFile(val name: String, val lines: List<Line>, val totalChars: Int)

    private var files: List<SourceFile> = emptyList()
    private var fileIdx = 0
    private var typed = 0f
    private var lastFrameNs = 0L
    private var scroll = 0f
    private var aggregated = false
    private var blinkStart = 0L

    private val dp = resources.displayMetrics.density

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private val fill = Paint()
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var codeTextSize = 12f * dp
    private var lineH = 1f
    private var gutterW = 1f
    private var codeTop = 0f
    private var codeBottom = 0f
    private var tabH = 0f
    private var statusH = 0f
    private var actW = 0f

    private val tmpRect = RectF()

    init {
        Thread {
            val f = loadAssets()
            if (f.isNotEmpty()) {
                files = f
                postInvalidateOnAnimation()
            }
        }.start()
    }

    private fun loadAssets(): List<SourceFile> {
        val out = ArrayList<SourceFile>()
        try {
            val names = context.assets.list("code")?.filter { it.endsWith(".kt") }?.sorted() ?: emptyList()
            for (n in names) {
                val src = context.assets.open("code/$n").use { it.readBytes().decodeToString() }
                out.add(SourceFile(n, highlight(src), src.length))
            }
        } catch (_: Exception) {
        }
        return out
    }

    // ---------------------------------------------------------------- HIGHLIGHTING
    /** Tokenizer sederhana: warna per karakter lalu dipadatkan menjadi potongan. */
    private fun highlight(src: String): List<Line> {
        val lines = ArrayList<Line>()
        var inBlock = false
        for (raw in src.lineSequence()) {
            val text = raw.trimEnd('\r')
            val n = text.length
            val colors = IntArray(n) { C_DEFAULT }
            var i = 0

            // blok komentar yang belum ditutup dari baris sebelumnya
            if (inBlock) {
                val end = text.indexOf("*/")
                if (end < 0) {
                    for (k in 0 until n) colors[k] = C_COMMENT
                    lines.add(Line(text, runsOf(colors)))
                    continue
                }
                for (k in 0..end + 1) colors[k] = C_COMMENT
                inBlock = false
                i = end + 2
            }

            while (i < n) {
                val c = text[i]
                when {
                    c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                        for (k in i until n) colors[k] = C_COMMENT
                        i = n
                    }
                    c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                        val end = text.indexOf("*/", i + 2)
                        if (end < 0) {
                            for (k in i until n) colors[k] = C_COMMENT
                            i = n
                            inBlock = true
                        } else {
                            for (k in i..end + 1) colors[k] = C_COMMENT
                            i = end + 2
                        }
                    }
                    c == '"' -> {
                        var j = i + 1
                        while (j < n && text[j] != '"') {
                            if (text[j] == '\\') j++
                            j++
                        }
                        val stop = min(j + 1, n)
                        for (k in i until stop) colors[k] = C_STRING
                        i = stop
                    }
                    c == '\'' -> {
                        var j = i + 1
                        while (j < n && text[j] != '\'') {
                            if (text[j] == '\\') j++
                            j++
                        }
                        val stop = min(j + 1, n)
                        for (k in i until stop) colors[k] = C_STRING
                        i = stop
                    }
                    c.isDigit() -> {
                        var j = i + 1
                        while (j < n && (text[j].isDigit() || text[j] == '.' ||
                            text[j] == '_' || text[j] == 'f' || text[j] == 'F' ||
                            text[j] == 'L' || (text[j] == 'x' && j == i + 1 && text[i] == '0'))
                        ) j++
                        for (k in i until j) colors[k] = C_NUMBER
                        i = j
                    }
                    c == '@' -> {
                        var j = i + 1
                        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                        for (k in i until j) colors[k] = C_ANNOTATION
                        i = j
                    }
                    c.isLetter() || c == '_' -> {
                        var j = i
                        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                        val word = text.substring(i, j)
                        val next = if (j < n) text[j] else ' '
                        val wc = when {
                            word in KW_CONTROL -> C_KW_CONTROL
                            word in KW_DECL -> C_KW_DECL
                            word[0].isUpperCase() -> C_TYPE
                            next == '(' -> C_FUN
                            else -> C_DEFAULT
                        }
                        if (wc != C_DEFAULT) for (k in i until j) colors[k] = wc
                        i = j
                    }
                    else -> i++
                }
            }
            lines.add(Line(text, runsOf(colors)))
        }
        return lines
    }

    /** Padatkan warna per karakter menjadi potongan (hanya yang tidak default). */
    private fun runsOf(colors: IntArray): IntArray {
        val out = ArrayList<Int>(8)
        var i = 0
        while (i < colors.size) {
            val c = colors[i]
            if (c == C_DEFAULT) { i++; continue }
            var j = i
            while (j < colors.size && colors[j] == c) j++
            out.add(i); out.add(j - i); out.add(c)
            i = j
        }
        return out.toIntArray()
    }

    // ---------------------------------------------------------------- LAYOUT
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        codeTextSize = (w / 34f).coerceIn(9f * dp, 15f * dp)
        lineH = codeTextSize * 1.42f
        actW = if (w >= 320f * dp) 22f * dp else 0f
        tabH = if (actW > 0f) 27f * dp else 22f * dp
        statusH = if (h >= 520f * dp) 16f * dp else 0f
        gutterW = measure("888") + 8f * dp
        codeTop = tabH
        codeBottom = (h - statusH).toFloat()
        scroll = 0f
        typed = 0f
    }

    private fun measure(s: String): Float {
        paint.textSize = codeTextSize
        return paint.measureText(s)
    }

    fun resetAnimation() {
        scroll = 0f
        typed = 0f
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        aggregated = isVisible
        if (isVisible) {
            lastFrameNs = 0L
            blinkStart = System.nanoTime()
            postInvalidateOnAnimation()
        }
    }

    // ---------------------------------------------------------------- DRAW
    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        fill.color = BG
        canvas.drawRect(0f, 0f, w, h, fill)

        val f = files.getOrNull(fileIdx)
        if (f == null) {          // assets belum selesai dimuat
            scheduleNext()
            return
        }

        val now = System.nanoTime()
        val dt = if (lastFrameNs == 0L) 0.016f
        else ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
        lastFrameNs = now
        typed += CHARS_PER_SEC * dt

        if (typed >= f.totalChars + 60) {         // selesai 1 file -> jeda, lanjut file berikutnya
            fileIdx = (fileIdx + 1) % files.size
            typed = 0f
            scroll = 0f
            scheduleNext()
            return
        }

        drawActivityBar(canvas, h)
        drawTabBar(canvas, w, f)
        drawStatus(canvas, w, h, f)

        paint.textSize = codeTextSize
        val visibleLines = ((codeBottom - codeTop) / lineH).toInt() + 2
        val cur = cursorOf(f, typed.toInt().coerceAtMost(f.totalChars))
        val cursorY = cur.line * lineH

        // auto-scroll: kursor mengambang sekitar 58% tinggi area kode
        val target = (cursorY - (codeBottom - codeTop) * 0.58f).coerceAtLeast(0f)
        scroll += (target - scroll) * min(1f, dt * 6f)
        val maxScroll = (f.lines.size * lineH - (codeBottom - codeTop)).coerceAtLeast(0f)
        val sc = scroll.coerceIn(0f, maxScroll)

        val first = (sc / lineH).toInt().coerceIn(0, max(0, f.lines.size - 1))
        val last = min(f.lines.size - 1, first + visibleLines)

        // area kode di-clip
        canvas.save()
        canvas.clipRect(actW, codeTop, w, codeBottom)

        val hlY = codeTop + cursorY - sc
        if (hlY >= codeTop - lineH && hlY <= codeBottom) {
            fill.color = BG_LINE_HL
            canvas.drawRect(actW, hlY, w, hlY + lineH, fill)
        }

        // nomor baris
        paint.color = C_LINENO
        for (li in first..last) {
            val y = codeTop + li * lineH - sc + lineH * 0.78f
            if (y < codeTop - lineH || y > codeBottom + lineH) continue
            val s = (li + 1).toString()
            canvas.drawText(s, actW + gutterW - 4f * dp - paint.measureText(s), y, paint)
        }

        // kode dengan potongan berwarna + batas karakter ngetik
        var consumed = 0
        for (li in first..last) {
            val line = f.lines[li]
            val y = codeTop + li * lineH - sc + lineH * 0.78f
            val lineVisible = y >= codeTop - lineH && y <= codeBottom + lineH
            var budget = typed.toInt() - consumed
            if (lineVisible && budget > 0) {
                var x = actW + gutterW
                var si = 0
                var idx = 0
                while (idx < line.text.length && budget > 0) {
                    var len = line.text.length - idx
                    var color = C_DEFAULT
                    if (si * 3 + 2 < line.seg.size) {
                        val s = line.seg[si * 3]
                        val l = line.seg[si * 3 + 1]
                        if (idx >= s + l) { si++; continue }
                        len = if (idx < s) s - idx else min(len, s + l - idx)
                        if (idx >= s) color = line.seg[si * 3 + 2]
                    }
                    len = min(len, budget)
                    paint.color = color
                    canvas.drawText(line.text, idx, idx + len, x, y, paint)
                    x += paint.measureText(line.text, idx, idx + len)
                    idx += len
                    budget -= len
                }
            }
            consumed += line.text.length + 1
        }

        // kursor blok berkedip
        val blink = ((now - blinkStart) / 530_000_000L) % 2L == 0L
        if (blink && typed.toInt() <= f.totalChars) {
            val curLine = f.lines.getOrNull(cur.line)
            val cw = paint.measureText(curLine?.text ?: "", 0, min(cur.col, curLine?.text?.length ?: 0))
            val cy = codeTop + cursorY - sc
            if (cy >= codeTop && cy <= codeBottom - lineH * 0.2f) {
                fill.color = C_CURSOR
                tmpRect.set(actW + gutterW + cw, cy + lineH * 0.12f,
                    actW + gutterW + cw + codeTextSize * 0.56f, cy + lineH * 0.92f)
                canvas.drawRect(tmpRect, fill)
            }
        }
        canvas.restore()

        drawMinimap(canvas, w, h, f, sc)

        stroke.color = BORDER
        stroke.strokeWidth = dp
        if (actW > 0f) canvas.drawLine(actW, 0f, actW, h, stroke)

        scheduleNext()
    }

    private fun drawActivityBar(canvas: Canvas, h: Float) {
        if (actW <= 0f) return
        fill.color = BG_ACTIVITY
        canvas.drawRect(0f, 0f, actW, h, fill)
        fill.color = C_ACTIVITY_ICON
        val icon = 9f * dp
        val gap = 12f * dp
        for (i in 0 until 5) {
            val cy = tabH + gap + i * (icon + gap)
            canvas.drawRect(5f * dp, cy, 5f * dp + icon, cy + icon, fill)
        }
    }

    private fun drawTabBar(canvas: Canvas, w: Float, f: SourceFile) {
        fill.color = BG_TAB_BAR
        canvas.drawRect(actW, 0f, w, tabH, fill)
        val tabW = min(w - actW - 24f * dp, 200f * dp)
        fill.color = BG_TAB_ACTIVE
        canvas.drawRect(actW, 0f, actW + tabW, tabH, fill)
        fill.color = BG
        canvas.drawRect(actW, 0f, actW + tabW, 1.6f * dp, fill)   // strip warna tab aktif
        fill.color = C_TAB_DOT
        canvas.drawCircle(actW + 9f * dp, tabH / 2f, 2.2f * dp, fill)
        paint.color = C_DEFAULT
        paint.textSize = codeTextSize * 0.86f
        canvas.drawText(f.name, actW + 15f * dp, tabH / 2f + codeTextSize * 0.30f, paint)
        stroke.color = BORDER
        stroke.strokeWidth = dp
        canvas.drawLine(actW, tabH, w, tabH, stroke)
    }

    private fun drawStatus(canvas: Canvas, w: Float, h: Float, f: SourceFile) {
        if (statusH <= 0f) return
        fill.color = BG_STATUS
        canvas.drawRect(0f, h - statusH, w, h, fill)
        paint.color = Color.WHITE
        paint.textSize = codeTextSize * 0.78f
        val cur = cursorOf(f, typed.toInt().coerceAtMost(f.totalChars))
        val left = "gesturecam  main"
        canvas.drawText(left, 8f * dp, h - statusH / 2f + codeTextSize * 0.28f, paint)
        val right = "Ln ${cur.line + 1}, Col ${cur.col + 1}   Kotlin   UTF-8"
        canvas.drawText(right, w - paint.measureText(right) - 8f * dp, h - statusH / 2f + codeTextSize * 0.28f, paint)
    }

    private fun drawMinimap(canvas: Canvas, w: Float, h: Float, f: SourceFile, sc: Float) {
        val mmW = 54f * dp
        if (w - mmW <= actW + gutterW + 60f * dp) return
        val mmL = w - mmW
        val areaH = codeBottom - codeTop
        val scale = areaH / max(1f, f.lines.size * lineH)
        fill.color = C_MM_REST
        for (li in f.lines.indices) {
            val len = f.lines[li].text.length
            if (len == 0) continue
            val y = codeTop + li * lineH * scale
            if (y < codeTop || y > codeBottom) continue
            fill.color = if (li * lineH >= sc && li * lineH <= sc + areaH) C_MM_SEEN else C_MM_REST
            val barW = mmW * len.coerceAtMost(120) / 120f * 0.85f
            canvas.drawRect(mmL + 4f * dp, y, mmL + 4f * dp + barW, y + max(1f, lineH * scale * 0.6f), fill)
        }
    }

    private class Cur(val line: Int, val col: Int)

    private fun cursorOf(f: SourceFile, chars: Int): Cur {
        var c = chars
        for (li in f.lines.indices) {
            val l = f.lines[li].text.length + 1
            if (c < l) return Cur(li, c.coerceAtLeast(0))
            c -= l
        }
        val lastIdx = (f.lines.size - 1).coerceAtLeast(0)
        return Cur(lastIdx, f.lines.getOrNull(lastIdx)?.text?.length ?: 0)
    }

    private fun scheduleNext() {
        if (aggregated && visibility == VISIBLE && isAttachedToWindow) {
            postInvalidateDelayed(16L)
        }
    }
}
