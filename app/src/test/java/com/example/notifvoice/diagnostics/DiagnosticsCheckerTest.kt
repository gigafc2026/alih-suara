package com.example.notifvoice.diagnostics

import com.example.notifvoice.notification.SkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsCheckerTest {

    private fun healthy() = DiagnosticsInput(
        hasNotificationAccess = true,
        listenerConnected = true,
        enabledAppCount = 2,
        ttsReady = true,
        hasVoices = true,
        hasIndonesianVoice = true,
        batteryOptimizationIgnored = true,
    )

    @Test
    fun `a healthy setup has no issues`() {
        assertTrue(DiagnosticsChecker.check(healthy()).isEmpty())
    }

    @Test
    fun `missing notification access is the first error`() {
        val issues = DiagnosticsChecker.check(
            healthy().copy(hasNotificationAccess = false, listenerConnected = false),
        )

        assertEquals(DiagnosticIssueId.NO_NOTIFICATION_ACCESS, issues.first().id)
        assertEquals(DiagnosticSeverity.ERROR, issues.first().severity)
        assertEquals(DiagnosticAction.OPEN_NOTIFICATION_ACCESS, issues.first().action)
        assertTrue(issues.none { it.id == DiagnosticIssueId.LISTENER_NOT_CONNECTED })
    }

    @Test
    fun `granted access without a connected listener is reported`() {
        val issues = DiagnosticsChecker.check(healthy().copy(listenerConnected = false))

        assertEquals(DiagnosticIssueId.LISTENER_NOT_CONNECTED, issues.first().id)
        assertEquals(DiagnosticSeverity.ERROR, issues.first().severity)
    }

    @Test
    fun `speech engine failure keeps its message`() {
        val issues = DiagnosticsChecker.check(
            healthy().copy(ttsReady = false, ttsError = "Mesin suara gagal disiapkan (kode=-1)"),
        )

        val issue = issues.first { it.id == DiagnosticIssueId.TTS_INIT_FAILED }
        assertEquals(DiagnosticSeverity.ERROR, issue.severity)
        assertEquals("Mesin suara gagal disiapkan (kode=-1)", issue.arguments.first())
    }

    @Test
    fun `an engine that is still starting is only a warning`() {
        val issues = DiagnosticsChecker.check(healthy().copy(ttsReady = false, ttsError = null))

        val issue = issues.first { it.id == DiagnosticIssueId.TTS_NOT_READY }
        assertEquals(DiagnosticSeverity.WARNING, issue.severity)
    }

    @Test
    fun `missing voices and missing indonesian voice are reported`() {
        val noVoices = DiagnosticsChecker.check(healthy().copy(hasVoices = false))
        assertTrue(noVoices.any { it.id == DiagnosticIssueId.NO_VOICE_AVAILABLE })

        val noIndonesian = DiagnosticsChecker.check(healthy().copy(hasIndonesianVoice = false))
        assertTrue(noIndonesian.any { it.id == DiagnosticIssueId.NO_INDONESIAN_VOICE })
        assertTrue(noIndonesian.none { it.id == DiagnosticIssueId.NO_VOICE_AVAILABLE })
    }

    @Test
    fun `no enabled app is reported`() {
        val issues = DiagnosticsChecker.check(healthy().copy(enabledAppCount = 0))

        assertTrue(issues.any { it.id == DiagnosticIssueId.NO_ENABLED_APPS })
    }

    @Test
    fun `notifications that were never spoken are reported`() {
        val issues = DiagnosticsChecker.check(
            healthy().copy(
                receivedCount = 3,
                spokenCount = 0,
                lastSkipReason = SkipReason.APP_NOT_ENABLED,
            ),
        )

        assertTrue(issues.any { it.id == DiagnosticIssueId.NOTHING_SPOKEN_YET })
    }

    @Test
    fun `speaking at least once clears the nothing-spoken warning`() {
        val issues = DiagnosticsChecker.check(
            healthy().copy(
                receivedCount = 3,
                spokenCount = 1,
                lastSkipReason = SkipReason.APP_NOT_ENABLED,
            ),
        )

        assertTrue(issues.none { it.id == DiagnosticIssueId.NOTHING_SPOKEN_YET })
    }

    @Test
    fun `no notifications at all is not a problem`() {
        val issues = DiagnosticsChecker.check(healthy().copy(receivedCount = 0, spokenCount = 0))

        assertTrue(issues.none { it.id == DiagnosticIssueId.NOTHING_SPOKEN_YET })
    }

    @Test
    fun `battery restriction is reported with an action`() {
        val issues = DiagnosticsChecker.check(healthy().copy(batteryOptimizationIgnored = false))

        val issue = issues.first { it.id == DiagnosticIssueId.BATTERY_RESTRICTED }
        assertEquals(DiagnosticAction.OPEN_BATTERY_SETTINGS, issue.action)
    }
}
