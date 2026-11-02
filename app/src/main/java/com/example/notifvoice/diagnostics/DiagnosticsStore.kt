package com.example.notifvoice.diagnostics

import com.example.notifvoice.notification.SkipReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Everything the UI needs to explain "why did nothing happen?".
 *
 * The event list survives process death (through [DiagnosticsPersistence]); the counters and
 * the listener flag describe the current process, which is exactly what matters when the
 * service is not running.
 */
data class DiagnosticsSnapshot(
    val events: List<DiagnosticEvent> = emptyList(),
    val listenerConnected: Boolean = false,
    val lastConnectedAt: Long? = null,
    val lastDisconnectedAt: Long? = null,
    val lastNotificationAt: Long? = null,
    val lastSpokenAt: Long? = null,
    val receivedCount: Int = 0,
    val spokenCount: Int = 0,
    val skippedCount: Int = 0,
    val lastSkipReason: SkipReason? = null,
    val ttsReady: Boolean = false,
    val ttsError: String? = null,
) {
    val errorCount: Int get() = events.count { it.level == DiagnosticLevel.ERROR }

    val warningCount: Int get() = events.count { it.level == DiagnosticLevel.WARNING }

    val lastError: DiagnosticEvent? get() = events.lastOrNull { it.level == DiagnosticLevel.ERROR }
}

/** Storage behind [DiagnosticsStore]. Kept abstract so the store stays unit-testable. */
interface DiagnosticsPersistence {
    fun load(): List<DiagnosticEvent>

    fun save(events: List<DiagnosticEvent>)
}

/**
 * Process-wide error detector for the notification pipeline.
 *
 * Every interesting decision of the listener service and of the speech engine is recorded
 * here, so a user whose notifications stay silent can see whether the problem is the
 * notification access, the listener connection, the TTS engine, or simply an app that is not
 * enabled - instead of guessing.
 */
class DiagnosticsStore(
    private val persistence: DiagnosticsPersistence? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

    private val lock = Any()
    private val buffer = ArrayDeque<DiagnosticEvent>()

    private var snapshot: DiagnosticsSnapshot
    private val mutableState: MutableStateFlow<DiagnosticsSnapshot>

    /** Observable state for the UI. Updated on every recorded event. */
    val state: StateFlow<DiagnosticsSnapshot>

    init {
        val restored = runCatching { persistence?.load().orEmpty() }.getOrDefault(emptyList())
        restored.takeLast(MAX_EVENTS).forEach { event -> buffer.addLast(event) }
        snapshot = DiagnosticsSnapshot(events = buffer.toList())
        mutableState = MutableStateFlow(snapshot)
        state = mutableState.asStateFlow()
    }

    fun record(
        level: DiagnosticLevel,
        code: DiagnosticCode,
        message: String,
        skipReason: SkipReason? = null,
    ) {
        synchronized(lock) {
            val event = DiagnosticEvent(
                timestampMillis = clock(),
                level = level,
                code = code,
                message = message.take(MAX_MESSAGE_CHARS),
            )
            buffer.addLast(event)
            while (buffer.size > MAX_EVENTS) buffer.removeFirst()

            snapshot = snapshot
                .copy(events = buffer.toList())
                .count(event, skipReason)
            mutableState.value = snapshot

            // A failed write must never break the pipeline; the log is best effort.
            runCatching { persistence?.save(buffer.toList()) }
        }
    }

    fun info(code: DiagnosticCode, message: String) =
        record(DiagnosticLevel.INFO, code, message)

    fun warning(code: DiagnosticCode, message: String) =
        record(DiagnosticLevel.WARNING, code, message)

    fun error(code: DiagnosticCode, message: String) =
        record(DiagnosticLevel.ERROR, code, message)

    fun notificationReceived(packageName: String) {
        record(
            DiagnosticLevel.INFO,
            DiagnosticCode.NOTIFICATION_RECEIVED,
            "Notifikasi masuk dari $packageName",
        )
    }

    fun notificationSpoken(appLabel: String, packageName: String) {
        record(
            DiagnosticLevel.INFO,
            DiagnosticCode.NOTIFICATION_SPOKEN,
            "Dibacakan: $appLabel ($packageName)",
        )
    }

    fun notificationSkipped(reason: SkipReason, packageName: String) {
        record(
            DiagnosticLevel.INFO,
            DiagnosticCode.NOTIFICATION_SKIPPED,
            "$packageName — ${reason.name}",
            skipReason = reason,
        )
    }

    fun listenerConnected() {
        updateState { copy(listenerConnected = true, lastConnectedAt = clock()) }
        info(DiagnosticCode.LISTENER_CONNECTED, "Layanan pembaca notifikasi terhubung")
    }

    fun listenerDisconnected() {
        updateState { copy(listenerConnected = false, lastDisconnectedAt = clock()) }
        warning(
            DiagnosticCode.LISTENER_DISCONNECTED,
            "Layanan pembaca notifikasi terputus",
        )
    }

    fun ttsReady(detail: String) {
        updateState { copy(ttsReady = true, ttsError = null) }
        info(DiagnosticCode.TTS_READY, detail)
    }

    fun ttsFailed(detail: String) {
        updateState { copy(ttsReady = false, ttsError = detail) }
        error(DiagnosticCode.TTS_INIT_FAILED, detail)
    }

    /** Clears the log but keeps the current connection/TTS state. */
    fun clearHistory() {
        synchronized(lock) {
            buffer.clear()
            snapshot = snapshot.copy(events = emptyList())
            mutableState.value = snapshot
            runCatching { persistence?.save(emptyList()) }
        }
    }

    private fun updateState(transform: DiagnosticsSnapshot.() -> DiagnosticsSnapshot) {
        synchronized(lock) {
            snapshot = snapshot.transform()
            mutableState.value = snapshot
        }
    }

    private fun DiagnosticsSnapshot.count(
        event: DiagnosticEvent,
        skipReason: SkipReason?,
    ): DiagnosticsSnapshot = when (event.code) {
        DiagnosticCode.NOTIFICATION_RECEIVED -> copy(
            receivedCount = receivedCount + 1,
            lastNotificationAt = event.timestampMillis,
        )

        DiagnosticCode.NOTIFICATION_SPOKEN -> copy(
            spokenCount = spokenCount + 1,
            lastSpokenAt = event.timestampMillis,
        )

        DiagnosticCode.NOTIFICATION_SKIPPED -> copy(
            skippedCount = skippedCount + 1,
            lastSkipReason = skipReason ?: lastSkipReason,
        )

        else -> this
    }

    private companion object {
        const val MAX_EVENTS = 80
        const val MAX_MESSAGE_CHARS = 240
    }
}
