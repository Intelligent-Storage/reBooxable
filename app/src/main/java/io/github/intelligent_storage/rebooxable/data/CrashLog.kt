package io.github.intelligent_storage.rebooxable.data

import android.content.Context
import android.os.Environment
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * If the app ever crashes, writes what happened to Download/reBooxable-crash.txt
 * (and keeps a copy for the diagnostics report), then lets Android handle the crash
 * as usual. A launcher that crashes just restarts, so without this a crash looks
 * like "nothing happened".
 */
object CrashLog {
    private const val NAME = "reBooxable-crash.txt"
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val text = "reBooxable crash, $stamp, thread ${thread.name}\n$trace\n"
                File(app.filesDir, NAME).writeText(text)
                runCatching {
                    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    File(downloads, NAME).writeText(text)
                }
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The last crash, if there was one. */
    fun last(context: Context): String? =
        File(context.applicationContext.filesDir, NAME).takeIf { it.exists() }?.readText()
}
