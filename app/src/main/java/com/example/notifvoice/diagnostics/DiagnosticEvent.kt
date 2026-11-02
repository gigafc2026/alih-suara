package com.example.notifvoice.diagnostics

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** How serious a recorded diagnostic event is. */
enum class DiagnosticLevel { INFO, WARNING, ERROR }

/** Stable identifiers so the UI can explain an event without parsing its message. */
enum class DiagnosticCode {
    LISTENER_STARTED,
    LISTENER_CONNECTED,
    LISTENER_DISCONNECTED,
    LISTENER_REBIND,
    NOTIFICATION_RECEIVED,
    NOTIFICATION_SPOKEN,
    NOTIFICATION_SKIPPED,
    NOTIFICATION_UNREADABLE,
    TTS_READY,
    TTS_INIT_FAILED,
    TTS_RETRY,
    TTS_NOT_READY,
    TTS_SPEAK_REJECTED,
    TTS_UTTERANCE_ERROR,
    CHECK_PASSED,
    CHECK_FAILED,
    INTERNAL_ERROR,
}

/** One line in the diagnostics log. */
data class DiagnosticEvent(
    val timestampMillis: Long,
    val level: DiagnosticLevel,
    val code: DiagnosticCode,
    val message: String,
) {

    fun timeLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timestampMillis))

    fun dateTimeLabel(): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date(timestampMillis))

    fun toReportLine(): String =
        "${dateTimeLabel()}  ${level.name.padEnd(7)} ${code.name}  $message"
}

/**
 * Text format for the persisted log: one record per line,
 * `<timestamp>\u0001<level>\u0001<code>\u0001<message>`.
 *
 * Messages are sanitised (no newline, no unit separator) so the format stays unambiguous.
 */
object DiagnosticEventCodec {

    private const val FIELD_SEPARATOR = '\u0001'
    private const val RECORD_SEPARATOR = '\n'

    fun encode(events: List<DiagnosticEvent>): String =
        events.joinToString(separator = RECORD_SEPARATOR.toString()) { event ->
            listOf(
                event.timestampMillis.toString(),
                event.level.name,
                event.code.name,
                sanitize(event.message),
            ).joinToString(separator = FIELD_SEPARATOR.toString())
        }

    fun decode(raw: String?): List<DiagnosticEvent> {
        if (raw.isNullOrEmpty()) return emptyList()

        val events = ArrayList<DiagnosticEvent>()
        for (record in raw.split(RECORD_SEPARATOR)) {
            if (record.isEmpty()) continue
            val fields = record.split(FIELD_SEPARATOR, limit = 4)
            if (fields.size < 4) continue

            val timestamp = fields[0].toLongOrNull() ?: continue
            val level = runCatching { DiagnosticLevel.valueOf(fields[1]) }.getOrNull() ?: continue
            val code = runCatching { DiagnosticCode.valueOf(fields[2]) }.getOrNull() ?: continue
            events += DiagnosticEvent(
                timestampMillis = timestamp,
                level = level,
                code = code,
                message = fields[3],
            )
        }
        return events
    }

    private fun sanitize(message: String): String =
        message.replace(FIELD_SEPARATOR, ' ').replace(RECORD_SEPARATOR, ' ').trim()
}
