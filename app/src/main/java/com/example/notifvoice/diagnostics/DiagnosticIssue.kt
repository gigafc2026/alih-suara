package com.example.notifvoice.diagnostics

import com.example.notifvoice.notification.SkipReason

/** Severity used by the UI to colour an issue. */
enum class DiagnosticSeverity { WARNING, ERROR }

/** What the user can do about an issue. Resolved to a settings screen by the UI layer. */
enum class DiagnosticAction {
    NONE,
    OPEN_NOTIFICATION_ACCESS,
    OPEN_TTS_SETTINGS,
    OPEN_APP_SETTINGS,
    OPEN_BATTERY_SETTINGS,
}

enum class DiagnosticIssueId {
    NO_NOTIFICATION_ACCESS,
    LISTENER_NOT_CONNECTED,
    NO_ENABLED_APPS,
    TTS_INIT_FAILED,
    TTS_NOT_READY,
    NO_VOICE_AVAILABLE,
    NO_INDONESIAN_VOICE,
    NOTHING_SPOKEN_YET,
    BATTERY_RESTRICTED,
}

/**
 * One detected problem. Text is resolved from string resources by the UI, so this class stays
 * free of Android classes and can be unit-tested.
 */
data class DiagnosticIssue(
    val id: DiagnosticIssueId,
    val severity: DiagnosticSeverity,
    val action: DiagnosticAction = DiagnosticAction.NONE,
    /** Values interpolated into the detail text (e.g. the TTS error message). */
    val arguments: List<String> = emptyList(),
)

/** Snapshot of everything the checks need. */
data class DiagnosticsInput(
    val hasNotificationAccess: Boolean = false,
    val listenerConnected: Boolean = false,
    val enabledAppCount: Int = 0,
    val ttsReady: Boolean = false,
    val ttsError: String? = null,
    val hasVoices: Boolean = false,
    val hasIndonesianVoice: Boolean = false,
    val receivedCount: Int = 0,
    val spokenCount: Int = 0,
    val lastSkipReason: SkipReason? = null,
    val batteryOptimizationIgnored: Boolean = true,
)

/**
 * Turns the current state into a short list of actionable problems, ordered from the most
 * blocking to the least. An empty list means the whole chain looks healthy.
 */
object DiagnosticsChecker {

    fun check(input: DiagnosticsInput): List<DiagnosticIssue> = buildList {
        if (!input.hasNotificationAccess) {
            add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.NO_NOTIFICATION_ACCESS,
                    severity = DiagnosticSeverity.ERROR,
                    action = DiagnosticAction.OPEN_NOTIFICATION_ACCESS,
                ),
            )
        } else if (!input.listenerConnected) {
            add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.LISTENER_NOT_CONNECTED,
                    severity = DiagnosticSeverity.ERROR,
                    action = DiagnosticAction.OPEN_NOTIFICATION_ACCESS,
                ),
            )
        }

        when {
            input.ttsError != null -> add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.TTS_INIT_FAILED,
                    severity = DiagnosticSeverity.ERROR,
                    action = DiagnosticAction.OPEN_TTS_SETTINGS,
                    arguments = listOf(input.ttsError),
                ),
            )

            !input.ttsReady -> add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.TTS_NOT_READY,
                    severity = DiagnosticSeverity.WARNING,
                    action = DiagnosticAction.OPEN_TTS_SETTINGS,
                ),
            )

            !input.hasVoices -> add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.NO_VOICE_AVAILABLE,
                    severity = DiagnosticSeverity.WARNING,
                    action = DiagnosticAction.OPEN_TTS_SETTINGS,
                ),
            )

            !input.hasIndonesianVoice -> add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.NO_INDONESIAN_VOICE,
                    severity = DiagnosticSeverity.WARNING,
                    action = DiagnosticAction.OPEN_TTS_SETTINGS,
                ),
            )
        }

        if (input.enabledAppCount == 0) {
            add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.NO_ENABLED_APPS,
                    severity = DiagnosticSeverity.WARNING,
                ),
            )
        }

        if (input.receivedCount > 0 && input.spokenCount == 0 && input.lastSkipReason != null) {
            add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.NOTHING_SPOKEN_YET,
                    severity = DiagnosticSeverity.WARNING,
                ),
            )
        }

        if (!input.batteryOptimizationIgnored) {
            add(
                DiagnosticIssue(
                    id = DiagnosticIssueId.BATTERY_RESTRICTED,
                    severity = DiagnosticSeverity.WARNING,
                    action = DiagnosticAction.OPEN_BATTERY_SETTINGS,
                ),
            )
        }
    }
}
