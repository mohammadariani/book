package com.kian.workbook

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class PdfHolder(file: File) {
    private val pfd: ParcelFileDescriptor =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)
    private val mutex = Mutex()

    val pageCount: Int = renderer.pageCount
    private val ratios = FloatArray(pageCount) { 1.4142f }
    private var ratiosVersion by mutableIntStateOf(0)

    private val cache = object : LruCache<String, Bitmap>(96 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** height / width of a page (0-based index) */
    fun ratio(p: Int): Float {
        if (ratiosVersion < 0) return 1.4142f // reads the state so UI updates when ratios load
        return ratios[p]
    }

    suspend fun preloadRatios() {
        withContext(Dispatchers.Default) {
            mutex.withLock {
                for (i in 0 until pageCount) {
                    val pg = renderer.openPage(i)
                    try {
                        if (pg.width > 0) ratios[i] = pg.height.toFloat() / pg.width.toFloat()
                    } finally {
                        pg.close()
                    }
                }
            }
        }
        ratiosVersion += 1
    }

    fun cached(p: Int, w: Int): Bitmap? = cache.get("$p:$w")

    suspend fun render(p: Int, w: Int): Bitmap? = withContext(Dispatchers.Default) {
        val key = "$p:$w"
        val hit = cache.get(key)
        if (hit != null) {
            hit
        } else {
            mutex.withLock {
                val again = cache.get(key)
                if (again != null) {
                    again
                } else {
                    try {
                        val pg = renderer.openPage(p)
                        try {
                            val h = (w * pg.height.toFloat() / pg.width.toFloat()).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            cache.put(key, bmp)
                            bmp
                        } finally {
                            pg.close()
                        }
                    } catch (e: Throwable) {
                        null
                    }
                }
            }
        }
    }

    fun close() {
        try {
            renderer.close()
            pfd.close()
        } catch (e: Exception) {
            // ignore
        }
    }
}
