package com.example.notifvoice.notification

import com.example.notifvoice.speech.NotificationSpeechGate
import com.example.notifvoice.speech.SpokenNotificationLedger
import com.example.notifvoice.speech.notificationContentSignature

/**
 * Why a posted notification was not read aloud. Recorded in the diagnostics log so a user
 * who hears nothing can see exactly which rule rejected the notification.
 */
enum class SkipReason {
    OWN_APP,
    GROUP_SUMMARY,
    ONGOING,
    EMPTY_CONTENT,
    APP_NOT_ENABLED,
    DUPLICATE_BURST,
    ALREADY_SPOKEN,
}

/** Everything the pipeline needs to know about one posted notification. */
data class NotificationCandidate(
    val packageName: String,
    val key: String,
    val title: String?,
    val body: String?,
    val isOwnApp: Boolean = false,
    val isGroupSummary: Boolean = false,
    val isOngoing: Boolean = false,
)

sealed interface DispatchDecision {
    data class Speak(val title: String?, val body: String) : DispatchDecision

    data class Skip(val reason: SkipReason) : DispatchDecision
}

/**
 * Decides what happens to one notification.
 *
 * Order matters:
 *  1. Permanent noise (own app, group summary, ongoing, no text) is dropped.
 *  2. **The enabled app list is checked first.** A notification from a package the owner has
 *     not enabled must never touch [ledger] or [gate]: otherwise an app enabled later would
 *     stay silent, because its notification was already marked as "read" while nothing was
 *     ever spoken. This ordering bug is what made Alih Suara look dead after a package was
 *     switched on.
 *  3. Only then are the burst [gate] and the persistent [ledger] consulted.
 *
 * The whole decision is atomic, so two rapid re-posts of the same notification cannot both
 * reach the speaker.
 */
class NotificationDispatchPolicy(
    private val gate: NotificationSpeechGate,
    private val ledger: SpokenNotificationLedger,
) {

    private val lock = Any()

    fun decide(
        candidate: NotificationCandidate,
        enabledPackages: Set<String>,
    ): DispatchDecision = synchronized(lock) {
        val body = candidate.body?.trim().orEmpty()
        val title = candidate.title?.trim()?.takeIf { it.isNotEmpty() }

        when {
            candidate.isOwnApp -> DispatchDecision.Skip(SkipReason.OWN_APP)
            candidate.isGroupSummary -> DispatchDecision.Skip(SkipReason.GROUP_SUMMARY)
            candidate.isOngoing -> DispatchDecision.Skip(SkipReason.ONGOING)
            body.isEmpty() -> DispatchDecision.Skip(SkipReason.EMPTY_CONTENT)
            candidate.packageName !in enabledPackages ->
                DispatchDecision.Skip(SkipReason.APP_NOT_ENABLED)

            else -> {
                val signature = notificationContentSignature(title, body)
                when {
                    !gate.shouldSpeak("${candidate.key}|$signature") ->
                        DispatchDecision.Skip(SkipReason.DUPLICATE_BURST)

                    !ledger.shouldSpeak(candidate.key, signature) ->
                        DispatchDecision.Skip(SkipReason.ALREADY_SPOKEN)

                    else -> DispatchDecision.Speak(title = title, body = body)
                }
            }
        }
    }

    /**
     * Marks every notification currently in the shade as already read, without speaking it.
     * Used for the backlog the listener receives when it connects.
     */
    fun markAsSeen(key: String, title: String?, body: String) {
        synchronized(lock) { ledger.markAsSeen(key, notificationContentSignature(title, body)) }
    }

    /**
     * Undoes the "already spoken" mark when the announcement could not be handed to the
     * speech engine at all, so the next post of the same notification is read instead of
     * being suppressed forever.
     */
    fun forget(key: String) {
        synchronized(lock) { ledger.forget(key) }
    }
}
