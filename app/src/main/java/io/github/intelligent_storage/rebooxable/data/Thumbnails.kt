package io.github.intelligent_storage.rebooxable.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import io.github.intelligent_storage.rebooxable.format.BooxNotePages
import io.github.intelligent_storage.rebooxable.format.EpubCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Draws each notebook's last-written page and book covers, and caches them in memory and
 * on disk. A thumbnail is redrawn only when its notebook or book changes.
 */
object Thumbnails {
    /** Thumbnails are drawn at this width and scaled down for smaller tiles. */
    private const val WIDTH = 480

    private val memory = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    // Two at a time keeps memory use low on a big library.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(2)

    private fun cacheKey(entry: Entry) = "${entry.key}@${entry.stamp}"

    fun cached(entry: Entry): Bitmap? = memory.get(cacheKey(entry))

    /** Returns the thumbnail, or null for a book with no cover (the UI draws a plain one). */
    suspend fun load(context: Context, entry: Entry): Bitmap? = withContext(io) {
        val key = cacheKey(entry)
        memory.get(key)?.let { return@withContext it }
        val dir = File(context.cacheDir, "thumbs").apply { mkdirs() }
        val disk = File(dir, sha1(key) + ".png")
        val missing = File(dir, sha1(key) + ".none")
        if (missing.exists()) return@withContext null
        val bitmap = if (disk.isFile) {
            BitmapFactory.decodeFile(disk.path)
        } else {
            val drawn = try {
                when (entry) {
                    is Notebook -> drawNotebook(entry)
                    is Book -> drawBook(entry)
                }
            } catch (e: Throwable) {
                null
            }
            if (drawn != null) {
                FileOutputStream(disk).use { drawn.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } else {
                missing.createNewFile()
            }
            drawn
        }
        if (bitmap != null) memory.put(key, bitmap)
        bitmap
    }

    // ------------------------------------------------------------------ notebooks

    private fun drawNotebook(nb: Notebook): Bitmap {
        // The page last written on, like reMarkable's thumbnails (books keep their cover).
        val shown = nb.coverPage ?: nb.pages.firstOrNull()
        val page = if (shown != null) {
            BooxNotePages.preparePage(nb.files, shown) { path -> File(path).readBytes() }
        } else null
        val pw = page?.width ?: BooxNotePages.DEFAULT_WIDTH
        val ph = page?.height ?: BooxNotePages.DEFAULT_HEIGHT
        val scale = WIDTH / pw
        val height = (ph * scale).toInt().coerceIn(1, WIDTH * 3)
        val bmp = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        if (page == null || page.isEmpty) return bmp

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (stroke in page.strokes) {
            val style = page.styles[stroke.id]
            var color = style?.color ?: Color.BLACK
            if (color ushr 24 == 0) color = color or 0xff000000.toInt()
            paint.color = color
            dot.color = color
            val pen = style?.pen ?: 0
            val thickness = style?.thickness ?: 1f
            val pts = stroke.points
            if (pts.size == 1) {
                val w = maxOf(1.2f, BooxNotePages.strokeWidth(pen, thickness, pts[0].pressure.toFloat()) * scale)
                canvas.drawCircle(pts[0].x * scale, pts[0].y * scale, w / 2, dot)
                continue
            }
            if (!BooxNotePages.isPressurePen(pen)) {
                paint.strokeWidth = maxOf(1.2f, thickness * scale)
                val path = Path()
                path.moveTo(pts[0].x * scale, pts[0].y * scale)
                for (i in 1 until pts.size) path.lineTo(pts[i].x * scale, pts[i].y * scale)
                canvas.drawPath(path, paint)
            } else {
                for (i in 0 until pts.size - 1) {
                    val a = pts[i]
                    val b = pts[i + 1]
                    paint.strokeWidth = maxOf(1.2f, BooxNotePages.strokeWidth(pen, thickness, (a.pressure + b.pressure) / 2f) * scale)
                    canvas.drawLine(a.x * scale, a.y * scale, b.x * scale, b.y * scale, paint)
                }
            }
        }
        return bmp
    }

    // ------------------------------------------------------------------ books

    private fun drawBook(book: Book): Bitmap? {
        val file = File(book.path)
        return when (book.extension) {
            "epub" -> EpubCover.read(file).cover?.let { decodeScaled(it) }
            "pdf" -> renderPdfFirstPage(file)
            else -> null
        }
    }

    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= WIDTH) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun renderPdfFirstPage(file: File): Bitmap? {
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(fd) // closes fd when it closes
        try {
            if (renderer.pageCount == 0) return null
            val page = renderer.openPage(0)
            try {
                val height = (WIDTH.toFloat() * page.height / page.width).toInt().coerceIn(1, WIDTH * 3)
                val bmp = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp
            } finally {
                page.close()
            }
        } finally {
            renderer.close()
        }
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Number of pages in a PDF, for list view, or null if it can't be read. */
    fun pdfPageCount(file: File): Int? {
        return try {
            val renderer = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
            try { renderer.pageCount } finally { renderer.close() }
        } catch (e: Exception) {
            null
        }
    }
}
