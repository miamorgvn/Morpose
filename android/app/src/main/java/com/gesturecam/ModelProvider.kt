package com.gesturecam

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer

/**
 * Model deteksi tangan (hand_landmarker.task, +-8 MB).
 * Urutan: 1) cari di assets, 2) cari di penyimpanan app, 3) unduh sekali dari server Google MediaPipe.
 */
object ModelProvider {
    private const val FILE_NAME = "hand_landmarker.task"
    private const val MODEL_URL =
        "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task"
    private const val MIN_SIZE = 1_000_000L

    fun load(context: Context, onStatus: (String) -> Unit): ByteBuffer {
        val bytes: ByteArray = readAsset(context) ?: readOrDownload(context, onStatus)
        val buf = ByteBuffer.allocateDirect(bytes.size)
        buf.put(bytes)
        buf.rewind()
        return buf
    }

    private fun readAsset(context: Context): ByteArray? =
        try {
            context.assets.open(FILE_NAME).use { it.readBytes() }
        } catch (e: IOException) {
            null
        }

    private fun readOrDownload(context: Context, onStatus: (String) -> Unit): ByteArray {
        val target = File(context.filesDir, FILE_NAME)
        if (target.exists() && target.length() > MIN_SIZE) return target.readBytes()

        var lastError: IOException? = null
        repeat(2) { attempt ->
            try {
                if (attempt > 0) {
                    onStatus("Unduhan gagal, mencoba lagi...")
                    Thread.sleep(1_000)
                }
                download(target, onStatus)
                lastError = null
                return target.readBytes()
            } catch (e: IOException) {
                lastError = e
                File(context.filesDir, "$FILE_NAME.part").delete()
            }
        }
        throw IOException("Gagal mengunduh model: ${lastError?.message}")
    }

    private fun download(target: File, onStatus: (String) -> Unit) {
        onStatus("Mengunduh model deteksi tangan (sekali saja, +-8 MB)...")
        val tmp = File(target.parentFile, "${target.name}.part")
        val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IOException("server menjawab HTTP $code")
            }
            val total = conn.contentLengthLong          // bisa -1 kalau server tidak memberi tahu
            var lastPct = -1
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            val pct = (read * 100 / total).toInt()
                            if (pct >= lastPct + 10) {
                                lastPct = pct
                                onStatus("Mengunduh model... $pct%")
                            }
                        }
                    }
                }
            }
            if (tmp.length() < MIN_SIZE) throw IOException("File model tidak lengkap")
            if (!tmp.renameTo(target)) throw IOException("Gagal menyimpan model")
        } finally {
            conn.disconnect()
        }
    }
}
