package com.example.notifvoice.service

import android.app.Notification
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.notifvoice.NotifVoiceApp
import com.example.notifvoice.data.repository.AppFilterRepository
import com.example.notifvoice.data.settings.SharedPreferencesNotificationLedgerStore
import com.example.notifvoice.speech.NotificationSpeechGate
import com.example.notifvoice.speech.SpeechAnnouncer
import com.example.notifvoice.speech.SpokenNotificationLedger
import com.example.notifvoice.speech.notificationContentSignature
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reads every incoming notification posted by the system.
 *
 * Flow of one notification:
 *  1. Drop noise (own app, group summaries, ongoing/progress notifications, empty bodies).
 *  2. Skip notifications that were already read: the system re-delivers every notification
 *     still in the shade after a service restart, and re-posting the same text must not be
 *     spoken a second time. [spokenLedger] remembers this across restarts; a short-lived
 *     [speechGate] additionally absorbs bursts of identical content.
 *  3. Look the package up in the Room-backed enabled set.
 *  4. Hand title + body to [SpeechAnnouncer].
 *
 * Notifications that already sit in the shade when the listener connects are marked as read
 * without being spoken; only what arrives afterwards is announced.
 */
class NotifVoiceListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var appFilterRepository: AppFilterRepository
    private lateinit var speechAnnouncer: SpeechAnnouncer

    /**
     * Cached copy of the enabled package names. `null` means "not loaded yet"; the first
     * notification then suspends until the database answers instead of dropping the event.
     */
    @Volatile
    private var enabledPackages: Set<String>? = null

    private val appLabelCache = ConcurrentHashMap<String, String>()

    private val speechGate = NotificationSpeechGate(
        windowMillis = DEDUPE_WINDOW_MS,
        maxEntries = MAX_TRACKED_NOTIFICATIONS,
        clockMillis = { SystemClock.elapsedRealtime() },
    )

    /**
     * Survives service restarts, so notifications still in the shade are not read again.
     * The capacity is deliberately larger than [MAX_TRACKED_NOTIFICATIONS]: owners who never
     * clear their shade must not have old entries evicted while the notification is still up.
     */
    private val spokenLedger: SpokenNotificationLedger by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        // Built lazily on purpose: the system instantiates a Service with `newInstance()` and
        // only attaches its base Context afterwards, so calling `applicationContext` from a
        // property initializer would crash with a NullPointerException before `onCreate` runs.
        SpokenNotificationLedger(
            store = SharedPreferencesNotificationLedgerStore(applicationContext),
            maxEntries = MAX_LEDGER_ENTRIES,
        )
    }

    override fun onCreate() {
        super.onCreate()
        val container = (application as NotifVoiceApp).container
        appFilterRepository = container.appFilterRepository
        speechAnnouncer = container.speechAnnouncer

        serviceScope.launch {
            appFilterRepository.enabledPackages.collect { packages ->
                enabledPackages = packages
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Notification listener connected")
        baselineActiveNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "Notification listener disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val notification = statusBarNotification.notification ?: return

        if (statusBarNotification.packageName == packageName) return // our own notifications
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (statusBarNotification.isOngoing) return // progress bars, media players, calls

        val extras = notification.extras ?: return
        val title = extractTitle(extras)
        val body = extractBody(extras) ?: return // nothing readable in this notification

        val key = statusBarNotification.key
        val signature = notificationContentSignature(title, body)
        if (!speechGate.shouldSpeak("$key|$signature")) return
        // Already read (possibly before a restart): the owner has seen this text already.
        if (!spokenLedger.shouldSpeak(key, signature)) return

        serviceScope.launch {
            val enabled = enabledPackages
                ?: appFilterRepository.enabledPackages.first().also { enabledPackages = it }
            if (statusBarNotification.packageName !in enabled) return@launch

            speechAnnouncer.announce(
                title = title,
                message = body,
                appLabel = appLabelFor(statusBarNotification.packageName),
            )
        }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int,
    ) {
        super.onNotificationRemoved(sbn, rankingMap, reason)

        val key = sbn?.key ?: return
        if (reason == REASON_CANCEL || reason == REASON_CANCEL_ALL || reason == REASON_CLICK) {
            // The owner dismissed or opened it, so a later notification with the same text
            // (a recurring reminder, for example) counts as new and is read again.
            spokenLedger.forget(key)
        }
    }

    /**
     * Marks everything currently in the shade as already read, without speaking.
     *
     * The listener receives every posted notification right after connecting, including the
     * ones the owner has been looking at for hours and simply has not dismissed. Reading that
     * backlog out loud is exactly the "reads the same notification again" behaviour we avoid.
     */
    private fun baselineActiveNotifications() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        var marked = 0

        for (statusBarNotification in active) {
            val extras = statusBarNotification.notification?.extras ?: continue
            val body = extractBody(extras) ?: continue
            spokenLedger.markAsSeen(
                key = statusBarNotification.key,
                signature = notificationContentSignature(extractTitle(extras), body),
            )
            marked++
        }

        Log.i(TAG, "Baseline: $marked of ${active.size} active notification(s) marked as read")
    }

    private fun extractTitle(extras: Bundle): String? =
        extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
                ?.toString()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

    private fun extractBody(extras: Bundle): String? {
        val singleTextCandidates = listOf(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT),
        )
        for (candidate in singleTextCandidates) {
            val text = candidate?.toString()?.trim()
            if (!text.isNullOrEmpty()) return text
        }

        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { line ->
                line?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            }
            ?.takeIf { it.isNotEmpty() }

        return lines?.joinToString(separator = ". ")
    }

    private fun appLabelFor(packageName: String): String {
        appLabelCache[packageName]?.let { return it }

        val label = runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

        appLabelCache[packageName] = label
        return label
    }

    private companion object {
        const val TAG = "AlihSuaraService"
        const val DEDUPE_WINDOW_MS = 4_000L
        const val MAX_TRACKED_NOTIFICATIONS = 50
        const val MAX_LEDGER_ENTRIES = 200
    }
}
