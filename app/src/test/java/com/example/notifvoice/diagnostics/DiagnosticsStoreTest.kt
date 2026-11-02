package com.example.notifvoice.diagnostics

import com.example.notifvoice.notification.SkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsStoreTest {

    private class FakePersistence(
        var events: List<DiagnosticEvent> = emptyList(),
    ) : DiagnosticsPersistence {
        override fun load(): List<DiagnosticEvent> = events

        override fun save(events: List<DiagnosticEvent>) {
            this.events = events
        }
    }

    private var now = 1_000L

    private fun store(persistence: FakePersistence = FakePersistence()) =
        DiagnosticsStore(persistence) { now++ }

    @Test
    fun `records events, counters and skip reason`() {
        val persistence = FakePersistence()
        val store = store(persistence)

        store.notificationReceived("com.whatsapp")
        store.notificationSpoken(appLabel = "WhatsApp", packageName = "com.whatsapp")
        store.notificationSkipped(reason = SkipReason.APP_NOT_ENABLED, packageName = "com.telegram")

        val snapshot = store.state.value
        assertEquals(1, snapshot.receivedCount)
        assertEquals(1, snapshot.spokenCount)
        assertEquals(1, snapshot.skippedCount)
        assertEquals(SkipReason.APP_NOT_ENABLED, snapshot.lastSkipReason)
        assertEquals(3, snapshot.events.size)
        assertEquals(3, persistence.events.size)
    }

    @Test
    fun `keeps only the newest events`() {
        val store = store()

        repeat(90) { index -> store.info(DiagnosticCode.CHECK_PASSED, "event $index") }

        val snapshot = store.state.value
        assertEquals(80, snapshot.events.size)
        assertEquals("event 89", snapshot.events.last().message)
    }

    @Test
    fun `restores the previous log after a restart`() {
        val persistence = FakePersistence()

        store(persistence).info(DiagnosticCode.LISTENER_CONNECTED, "terhubung")
        val restored = store(persistence)

        assertEquals(1, restored.state.value.events.size)
        assertEquals(DiagnosticCode.LISTENER_CONNECTED, restored.state.value.events.first().code)
    }

    @Test
    fun `listener connection state is tracked`() {
        val store = store()

        store.listenerConnected()
        assertTrue(store.state.value.listenerConnected)
        assertNotNull(store.state.value.lastConnectedAt)

        store.listenerDisconnected()
        assertFalse(store.state.value.listenerConnected)
        assertNotNull(store.state.value.lastDisconnectedAt)
    }

    @Test
    fun `speech engine failure stores and clears the error`() {
        val store = store()

        store.ttsFailed("Mesin suara gagal disiapkan (kode=-1)")
        assertFalse(store.state.value.ttsReady)
        assertEquals("Mesin suara gagal disiapkan (kode=-1)", store.state.value.ttsError)

        store.ttsReady("Mesin suara siap")
        assertTrue(store.state.value.ttsReady)
        assertNull(store.state.value.ttsError)
    }

    @Test
    fun `clearing the log keeps the current state`() {
        val store = store()

        store.listenerConnected()
        store.clearHistory()

        assertTrue(store.state.value.events.isEmpty())
        assertTrue(store.state.value.listenerConnected)
    }

    @Test
    fun `error level is counted`() {
        val store = store()

        store.info(DiagnosticCode.LISTENER_STARTED, "mulai")
        store.error(DiagnosticCode.TTS_INIT_FAILED, "gagal")

        assertEquals(1, store.state.value.errorCount)
        assertEquals(DiagnosticCode.TTS_INIT_FAILED, store.state.value.lastError?.code)
    }

    @Test
    fun `event codec round trips`() {
        val events = listOf(
            DiagnosticEvent(
                timestampMillis = 1_000L,
                level = DiagnosticLevel.ERROR,
                code = DiagnosticCode.TTS_INIT_FAILED,
                message = "baris satu\nbaris dua",
            ),
            DiagnosticEvent(
                timestampMillis = 2_000L,
                level = DiagnosticLevel.INFO,
                code = DiagnosticCode.NOTIFICATION_SPOKEN,
                message = "Dibacakan: WhatsApp",
            ),
        )

        val decoded = DiagnosticEventCodec.decode(DiagnosticEventCodec.encode(events))

        assertEquals(2, decoded.size)
        assertEquals(DiagnosticLevel.ERROR, decoded[0].level)
        assertEquals(DiagnosticCode.TTS_INIT_FAILED, decoded[0].code)
        assertEquals(1_000L, decoded[0].timestampMillis)
        assertTrue(decoded[0].message.contains("baris satu"))
        assertFalse(decoded[0].message.contains("\n"))
        assertEquals("Dibacakan: WhatsApp", decoded[1].message)
    }

    @Test
    fun `codec ignores malformed records`() {
        val decoded = DiagnosticEventCodec.decode("bukan-angka\u0001INFO\u0001CHECK_PASSED\u0001x\n")

        assertTrue(decoded.isEmpty())
    }
}
