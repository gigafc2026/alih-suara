package com.example.notifvoice.notification

import com.example.notifvoice.speech.NotificationLedgerStore
import com.example.notifvoice.speech.NotificationSpeechGate
import com.example.notifvoice.speech.SpokenNotificationLedger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDispatchPolicyTest {

    private var now = 0L
    private var stored: Map<String, String> = emptyMap()

    /** Stands in for SharedPreferences and survives "service restarts". */
    private val store = object : NotificationLedgerStore {
        override fun read(): Map<String, String> = stored

        override fun write(entries: Map<String, String>) {
            stored = entries
        }
    }

    private fun policy(): NotificationDispatchPolicy = NotificationDispatchPolicy(
        gate = NotificationSpeechGate(
            windowMillis = 4_000L,
            maxEntries = 50,
            clockMillis = { now },
        ),
        ledger = SpokenNotificationLedger(store = store, maxEntries = 200),
    )

    private fun candidate(
        packageName: String = "com.whatsapp",
        key: String = "0|com.whatsapp|1|null|1000",
        title: String? = "Budi",
        body: String? = "halo",
        isOwnApp: Boolean = false,
        isGroupSummary: Boolean = false,
        isOngoing: Boolean = false,
    ) = NotificationCandidate(
        packageName = packageName,
        key = key,
        title = title,
        body = body,
        isOwnApp = isOwnApp,
        isGroupSummary = isGroupSummary,
        isOngoing = isOngoing,
    )

    private val enabled = setOf("com.whatsapp")

    @Test
    fun `speaks a notification from an enabled app`() {
        assertTrue(policy().decide(candidate(), enabled) is DispatchDecision.Speak)
    }

    /**
     * The bug that made the app look dead: a notification from an app that was not enabled
     * yet was still written to the persistent "already spoken" ledger, so after the user
     * switched the app on, the same notification stayed silent forever.
     */
    @Test
    fun `an app enabled later still speaks its notification`() {
        val policy = policy()

        assertEquals(
            DispatchDecision.Skip(SkipReason.APP_NOT_ENABLED),
            policy.decide(candidate(), emptySet()),
        )
        assertTrue(policy.decide(candidate(), enabled) is DispatchDecision.Speak)
    }

    @Test
    fun `does not mark notifications of disabled apps as read`() {
        policy().decide(candidate(), emptySet())

        // A fresh policy (service restart) must not have inherited any ledger entry.
        assertTrue(policy().decide(candidate(), enabled) is DispatchDecision.Speak)
    }

    @Test
    fun `suppresses an identical repost inside the dedupe window`() {
        val policy = policy()

        assertTrue(policy.decide(candidate(), enabled) is DispatchDecision.Speak)
        assertEquals(
            DispatchDecision.Skip(SkipReason.DUPLICATE_BURST),
            policy.decide(candidate(), enabled),
        )
    }

    @Test
    fun `does not re-read the same content after the dedupe window`() {
        val policy = policy()

        assertTrue(policy.decide(candidate(), enabled) is DispatchDecision.Speak)

        now = 10_000
        assertEquals(
            DispatchDecision.Skip(SkipReason.ALREADY_SPOKEN),
            policy.decide(candidate(), enabled),
        )
    }

    @Test
    fun `does not re-read the same content after a service restart`() {
        assertTrue(policy().decide(candidate(), enabled) is DispatchDecision.Speak)

        now = 10_000
        assertEquals(
            DispatchDecision.Skip(SkipReason.ALREADY_SPOKEN),
            policy().decide(candidate(), enabled),
        )
    }

    @Test
    fun `reads a notification again when its text changes`() {
        val policy = policy()

        assertTrue(policy.decide(candidate(body = "halo"), enabled) is DispatchDecision.Speak)
        assertTrue(
            policy.decide(candidate(body = "halo, ada?"), enabled) is DispatchDecision.Speak,
        )
        assertEquals(
            DispatchDecision.Skip(SkipReason.DUPLICATE_BURST),
            policy.decide(candidate(body = "halo, ada?"), enabled),
        )
    }

    @Test
    fun `reads identical content again after the owner dismisses it`() {
        val policy = policy()

        assertTrue(policy.decide(candidate(), enabled) is DispatchDecision.Speak)
        policy.forget(candidate().key)

        now = 10_000
        assertTrue(policy.decide(candidate(), enabled) is DispatchDecision.Speak)
    }

    @Test
    fun `an announcement that never reached the engine can be retried`() {
        val policy = policy()

        assertTrue(policy.decide(candidate(), enabled) is DispatchDecision.Speak)
        // The speech engine was not ready, so the service undoes the mark.
        policy.forget(candidate().key)

        now = 10_000
        assertTrue(policy.decide(candidate(), enabled) is DispatchDecision.Speak)
    }

    @Test
    fun `markAsSeen suppresses the backlog without speaking`() {
        val policy = policy()
        val backlog = candidate(key = "0|com.whatsapp|9|null|1000", title = "Grup", body = "pesan lama")

        policy.markAsSeen(backlog.key, backlog.title, backlog.body.orEmpty())

        assertEquals(
            DispatchDecision.Skip(SkipReason.ALREADY_SPOKEN),
            policy.decide(backlog, enabled),
        )
    }

    @Test
    fun `drops noise that must never be spoken`() {
        val policy = policy()

        assertEquals(
            DispatchDecision.Skip(SkipReason.OWN_APP),
            policy.decide(candidate(isOwnApp = true), enabled),
        )
        assertEquals(
            DispatchDecision.Skip(SkipReason.GROUP_SUMMARY),
            policy.decide(candidate(isGroupSummary = true), enabled),
        )
        assertEquals(
            DispatchDecision.Skip(SkipReason.ONGOING),
            policy.decide(candidate(isOngoing = true), enabled),
        )
        assertEquals(
            DispatchDecision.Skip(SkipReason.EMPTY_CONTENT),
            policy.decide(candidate(body = "   "), enabled),
        )
    }
}
