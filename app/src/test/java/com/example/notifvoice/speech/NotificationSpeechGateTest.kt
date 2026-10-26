package com.example.notifvoice.speech

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSpeechGateTest {

    private var now = 0L

    private fun gate(
        windowMillis: Long = 4_000L,
        maxEntries: Int = 50,
    ) = NotificationSpeechGate(
        windowMillis = windowMillis,
        maxEntries = maxEntries,
        clockMillis = { now },
    )

    @Test
    fun `speaks new content and suppresses an immediate duplicate`() {
        val gate = gate()

        assertTrue(gate.shouldSpeak("whatsapp|chat-1|hello"))
        assertFalse(gate.shouldSpeak("whatsapp|chat-1|hello"))
        assertTrue(gate.shouldSpeak("whatsapp|chat-1|different message"))
        assertTrue(gate.shouldSpeak("telegram|chat-2|hello"))
    }

    @Test
    fun `suppresses within the window and speaks again after it`() {
        val gate = gate(windowMillis = 4_000L)

        assertTrue(gate.shouldSpeak("fingerprint"))

        now = 3_999
        assertFalse(gate.shouldSpeak("fingerprint"))

        now = 4_000
        assertTrue(gate.shouldSpeak("fingerprint"))
    }

    @Test
    fun `evicts the least recently used fingerprint when capacity is reached`() {
        val gate = gate(maxEntries = 2)

        assertTrue(gate.shouldSpeak("a"))
        assertTrue(gate.shouldSpeak("b"))
        assertTrue(gate.shouldSpeak("c")) // evicts "a"

        // "b" is still tracked, "a" was evicted and can be spoken again.
        assertFalse(gate.shouldSpeak("b"))
        assertTrue(gate.shouldSpeak("a"))
    }

    @Test
    fun `clear forgets remembered fingerprints`() {
        val gate = gate()

        assertTrue(gate.shouldSpeak("fingerprint"))
        gate.clear()
        assertTrue(gate.shouldSpeak("fingerprint"))
    }
}
