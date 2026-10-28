package com.example.notifvoice.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenNotificationLedgerTest {

    /** Stands in for SharedPreferences and keeps its contents across ledger instances. */
    private class FakeStore : NotificationLedgerStore {
        var entries: Map<String, String> = emptyMap()
        var writes = 0

        override fun read(): Map<String, String> = entries

        override fun write(entries: Map<String, String>) {
            this.entries = entries
            writes++
        }
    }

    private val store = FakeStore()

    private fun ledger(maxEntries: Int = 200) =
        SpokenNotificationLedger(store = store, maxEntries = maxEntries)

    private fun signature(title: String?, body: String?) =
        notificationContentSignature(title, body)

    @Test
    fun `speaks a notification once`() {
        val ledger = ledger()
        val sig = signature("Budi", "halo")

        assertTrue(ledger.shouldSpeak("0|com.whatsapp|1|null|1000", sig))
        assertFalse(ledger.shouldSpeak("0|com.whatsapp|1|null|1000", sig))
    }

    @Test
    fun `does not re-read after a service restart`() {
        val key = "0|com.whatsapp|1|null|1000"
        val sig = signature("Budi", "halo")

        assertTrue(ledger().shouldSpeak(key, sig))

        // The system rebinds the listener and re-delivers everything still in the shade.
        val restarted = ledger()
        assertFalse(restarted.shouldSpeak(key, sig))
        assertFalse(restarted.shouldSpeak(key, sig))
    }

    @Test
    fun `reads a notification again when its text changes`() {
        val ledger = ledger()
        val key = "0|com.whatsapp|1|null|1000"

        assertTrue(ledger.shouldSpeak(key, signature("Budi", "halo")))
        assertTrue(ledger.shouldSpeak(key, signature("Budi", "halo, ada?")))
        assertFalse(ledger.shouldSpeak(key, signature("Budi", "halo, ada?")))
    }

    @Test
    fun `reads identical content again after the owner dismisses it`() {
        val ledger = ledger()
        val key = "0|com.alarm|7|null|1000"
        val sig = signature("Pengingat", "minum air")

        assertTrue(ledger.shouldSpeak(key, sig))
        ledger.forget(key)
        assertTrue(ledger.shouldSpeak(key, sig))
    }

    @Test
    fun `markAsSeen suppresses the notification without speaking it`() {
        val ledger = ledger()
        val key = "0|com.telegram|3|null|1000"
        val sig = signature("Grup", "pesan lama")

        ledger.markAsSeen(key, sig)
        assertFalse(ledger.shouldSpeak(key, sig))
        assertFalse(ledger().shouldSpeak(key, sig))
    }

    @Test
    fun `keeps a different notification independent`() {
        val ledger = ledger()
        val sig = signature("Budi", "halo")

        assertTrue(ledger.shouldSpeak("0|com.whatsapp|1|null|1000", sig))
        assertTrue(ledger.shouldSpeak("0|com.telegram|1|null|1000", sig))
    }

    @Test
    fun `evicts the oldest entry when the cap is reached`() {
        val ledger = ledger(maxEntries = 2)

        assertTrue(ledger.shouldSpeak("a", signature("t", "a")))
        assertTrue(ledger.shouldSpeak("b", signature("t", "b")))
        assertTrue(ledger.shouldSpeak("c", signature("t", "c"))) // evicts "a"

        assertFalse(ledger.shouldSpeak("c", signature("t", "c")))
        assertTrue(ledger.shouldSpeak("a", signature("t", "a")))
        assertTrue(store.entries.size <= 3)
    }

    @Test
    fun `content signature changes with the text and is stable across runs`() {
        assertEquals(
            notificationContentSignature("Budi", "halo"),
            notificationContentSignature(" Budi ", "halo\n"),
        )
        assertTrue(
            notificationContentSignature("Budi", "halo") !=
                notificationContentSignature("Budi", "halo!"),
        )
        assertEquals(
            notificationContentSignature("Budi", "halo"),
            signature("Budi", "halo"),
        )
    }
}
