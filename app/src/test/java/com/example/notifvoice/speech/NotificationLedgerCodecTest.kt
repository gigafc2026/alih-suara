package com.example.notifvoice.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationLedgerCodecTest {

    @Test
    fun `round-trips entries and keeps their order`() {
        val entries = linkedMapOf(
            "0|com.whatsapp|1|null|1000" to "-1234:5678",
            "0|com.alarm|7|null|1000" to "42:-42",
            "0|com.telegram|3|tag|null|1000" to "0:0",
        )

        assertEquals(entries, NotificationLedgerCodec.decode(NotificationLedgerCodec.encode(entries)))
    }

    @Test
    fun `handles notification keys containing pipes and tags`() {
        val key = "0|com.example.app|9223372036854775807|chat:42!|10001"
        val decoded = NotificationLedgerCodec.decode(NotificationLedgerCodec.encode(mapOf(key to "-1:-2")))

        assertEquals("-1:-2", decoded[key])
    }

    @Test
    fun `treats missing or empty storage as an empty ledger`() {
        assertTrue(NotificationLedgerCodec.decode(null).isEmpty())
        assertTrue(NotificationLedgerCodec.decode("").isEmpty())
        assertEquals("", NotificationLedgerCodec.encode(emptyMap()))
    }

    @Test
    fun `skips corrupt records instead of failing`() {
        val raw = buildString {
            append("good|key\u0001sig:1\n")
            append("\n")
            append("missing-separator\n")
            append("no-signature\u0001\n")
            append("\u0001only-signature\n")
            append("second|key\u0001sig:2")
        }

        assertEquals(
            mapOf("good|key" to "sig:1", "second|key" to "sig:2"),
            NotificationLedgerCodec.decode(raw),
        )
    }

    @Test
    fun `drops blank keys and signatures when encoding`() {
        val encoded = NotificationLedgerCodec.encode(
            mapOf("" to "sig", "key" to "", " " to "sig", "valid|key" to "sig:1"),
        )

        assertEquals("valid|key\u0001sig:1", encoded)
    }

    @Test
    fun `encoded value stays a single string without newlines inside a record`() {
        val encoded = NotificationLedgerCodec.encode(mapOf("a|b" to "1:2"))

        assertEquals(1, encoded.lines().size)
    }
}
