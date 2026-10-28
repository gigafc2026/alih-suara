package com.example.notifvoice.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Remembers the last uncaught exception so the next launch can show it on screen.
 *
 * Installed first thing in `Application.onCreate`, before any dependency is touched, so a
 * crash in the main activity or in the DI container is still recorded. The report is written
 * to internal storage (no permission, survives the process death) and is deleted as soon as
 * the user dismisses it.
 */
object CrashReporter {

    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_CHARS = 8_000

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is CrashHandler) return
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(appContext, previous))
    }

    fun lastReport(context: Context): String? = runCatching {
        File(context.filesDir, FILE_NAME)
            .takeIf { it.isFile }
            ?.readText()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }

    /** Records [throwable] so it is shown on the next launch. Never throws. */
    fun save(context: Context, throwable: Throwable) {
        runCatching { writeReport(context, Thread.currentThread(), throwable) }
    }

    private fun writeReport(context: Context, thread: Thread, throwable: Throwable) {
        val header = buildString {
            appendLine("Alih Suara — laporan kesalahan")
            appendLine("Waktu : ${timestamp()}")
            appendLine("Aplikasi: ${appVersion(context)}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Perangkat: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Proses: ${context.packageName}")
            appendLine("Thread: ${thread.name}")
            appendLine()
        }

        val trace = StringWriter().also { writer ->
            PrintWriter(writer).use { throwable.printStackTrace(it) }
        }.toString()

        context.filesDir.mkdirs()
        File(context.filesDir, FILE_NAME).writeText((header + trace).take(MAX_CHARS))
    }

    private fun appVersion(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "${info.versionName} ($code)"
    }.getOrElse { "?" }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    private class CrashHandler(
        private val context: Context,
        private val previous: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {

        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            // Storing the report must never mask the original crash.
            save(context, throwable)
            if (previous != null && previous !is CrashHandler) {
                previous.uncaughtException(thread, throwable)
            }
        }
    }
}
