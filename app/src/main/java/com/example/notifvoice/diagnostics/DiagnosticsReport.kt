package com.example.notifvoice.diagnostics

import android.content.Context
import android.os.Build
import com.example.notifvoice.notification.SkipReason

/**
 * Builds the plain-text report the user can copy from the diagnostics sheet.
 *
 * It contains device/app information, the current pipeline state and the recent log, but
 * never the content of a notification: only package names, app labels and reasons.
 */
object DiagnosticsReport {

    fun build(context: Context, snapshot: DiagnosticsSnapshot): String = buildString {
        appendLine("Alih Suara — laporan diagnostik")
        appendLine("Waktu     : ${timestamp()}")
        appendLine("Aplikasi  : ${appVersion(context)}")
        appendLine("Android   : ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Perangkat : ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine()
        appendLine("Layanan terhubung   : ${yesNo(snapshot.listenerConnected)}")
        appendLine("Mesin suara siap    : ${yesNo(snapshot.ttsReady)}")
        snapshot.ttsError?.let { appendLine("Kesalahan mesin suara: $it") }
        appendLine("Notifikasi masuk    : ${snapshot.receivedCount}")
        appendLine("Notifikasi dibacakan: ${snapshot.spokenCount}")
        appendLine("Notifikasi dilewati : ${snapshot.skippedCount}")
        snapshot.lastSkipReason?.let { appendLine("Alasan terakhir     : ${describe(it)}") }
        appendLine()
        appendLine("Log terakhir (${snapshot.events.size} kejadian):")

        if (snapshot.events.isEmpty()) {
            appendLine("(belum ada aktivitas)")
        } else {
            snapshot.events.takeLast(REPORT_EVENT_LIMIT).forEach { event ->
                appendLine(event.toReportLine())
            }
        }
    }

    private fun describe(reason: SkipReason): String = when (reason) {
        SkipReason.OWN_APP -> "notifikasi Alih Suara sendiri"
        SkipReason.GROUP_SUMMARY -> "ringkasan grup"
        SkipReason.ONGOING -> "notifikasi berjalan (ongoing)"
        SkipReason.EMPTY_CONTENT -> "tidak ada teks yang bisa dibaca"
        SkipReason.APP_NOT_ENABLED -> "aplikasi belum diaktifkan"
        SkipReason.DUPLICATE_BURST -> "konten sama datang beruntun"
        SkipReason.ALREADY_SPOKEN -> "sudah pernah dibacakan"
    }

    private fun yesNo(value: Boolean): String = if (value) "ya" else "tidak"

    private fun timestamp(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date())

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

    private const val REPORT_EVENT_LIMIT = 40
}
