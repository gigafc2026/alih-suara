package com.example.notifvoice.service

import android.app.Notification
import android.content.ComponentName
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.notifvoice.NotifVoiceApp
import com.example.notifvoice.data.repository.AppFilterRepository
import com.example.notifvoice.data.settings.SharedPreferencesNotificationLedgerStore
import com.example.notifvoice.diagnostics.DiagnosticCode
import com.example.notifvoice.diagnostics.DiagnosticsStore
import com.example.notifvoice.notification.DispatchDecision
import com.example.notifvoice.notification.NotificationCandidate
import com.example.notifvoice.notification.NotificationDispatchPolicy
import com.example.notifvoice.speech.NotificationSpeechGate
import com.example.notifvoice.speech.SpeechAnnouncer
import com.example.notifvoice.speech.SpokenNotificationLedger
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
 *  1. Build a [NotificationCandidate] on the binder thread (cheap, no I/O).
 *  2. Ask [NotificationDispatchPolicy] what to do. The policy drops noise, checks whether the
 *     package is enabled, and only then applies the duplicate guards - so a notification from
 *     an app the owner has not enabled never marks itself as "already read".
 *  3. Hand title + body to [SpeechAnnouncer]. If the engine cannot take it, the "already
 *     spoken" mark is undone so the notification can still be read later.
 *
 * Every decision is written to [DiagnosticsStore], so "nothing happened" becomes a readable
 * log instead of silence.
 *
 * Notifications that already sit in the shade when the listener connects are marked as read
 * without being spoken; only what arrives afterwards is announced.
 */
class NotifVoiceListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var appFilterRepository: AppFilterRepository
    private lateinit var speechAnnouncer: SpeechAnnouncer
    private lateinit var diagnostics: DiagnosticsStore
    private lateinit var dispatchPolicy: NotificationDispatchPolicy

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
        diagnostics = container.diagnostics
        dispatchPolicy = NotificationDispatchPolicy(speechGate, spokenLedger)

        diagnostics.info(DiagnosticCode.LISTENER_STARTED, "Layanan pembaca notifikasi mulai berjalan")

        serviceScope.launch {
            runCatching {
                appFilterRepository.enabledPackages.collect { packages ->
                    enabledPackages = packages
                }
            }.onFailure { error ->
                diagnostics.error(
                    DiagnosticCode.INTERNAL_ERROR,
                    "Daftar aplikasi aktif gagal dipantau: ${error.javaClass.simpleName}",
                )
            }
        }
    }

    override fun onDestroy() {
        if (::diagnostics.isInitialized) {
            diagnostics.listenerDisconnected()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Notification listener connected")
        diagnostics.listenerConnected()
        serviceScope.launch { baselineActiveNotifications() }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "Notification listener disconnected")
        diagnostics.listenerDisconnected()

        // Several OEM builds never rebind the listener on their own, which leaves the app
        // completely silent. Asking the system to retry is the documented remedy.
        runCatching {
            requestRebind(ComponentName(this, NotifVoiceListenerService::class.java))
            diagnostics.info(DiagnosticCode.LISTENER_REBIND, "Meminta sistem menyambungkan ulang layanan")
        }.onFailure { error ->
            diagnostics.warning(
                DiagnosticCode.LISTENER_REBIND,
                "Permintaan sambung ulang gagal: ${error.javaClass.simpleName}",
            )
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val candidate = buildCandidate(statusBarNotification) ?: return

        serviceScope.launch {
            diagnostics.notificationReceived(candidate.packageName)
            val enabled = enabledPackagesOrAwait()

            when (val decision = dispatchPolicy.decide(candidate, enabled)) {
                is DispatchDecision.Skip -> diagnostics.notificationSkipped(
                    reason = decision.reason,
                    packageName = candidate.packageName,
                )

                is DispatchDecision.Speak -> announce(candidate, decision)
            }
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
            if (::dispatchPolicy.isInitialized) dispatchPolicy.forget(key)
        }
    }

    private fun announce(candidate: NotificationCandidate, speech: DispatchDecision.Speak) {
        val appLabel = appLabelFor(candidate.packageName)
        val accepted = speechAnnouncer.announce(
            title = speech.title,
            message = speech.body,
            appLabel = appLabel,
        )

        if (accepted) {
            diagnostics.notificationSpoken(appLabel = appLabel, packageName = candidate.packageName)
        } else {
            // Keeping it marked as spoken would silence this notification forever.
            dispatchPolicy.forget(candidate.key)
            diagnostics.warning(
                DiagnosticCode.TTS_NOT_READY,
                "Notifikasi dari $appLabel tidak bisa dibacakan karena mesin suara belum siap",
            )
        }
    }

    /**
     * Marks the notifications already sitting in the shade as read, without speaking them.
     *
     * Only the backlog is baselined: anything posted within [BASELINE_GRACE_MS] of the
     * connection may not have been read yet, so it is left alone and announced normally.
     * Notifications from packages the owner never enabled are skipped as well, which keeps the
     * persistent ledger free of entries for apps that will never be spoken.
     */
    private suspend fun baselineActiveNotifications() {
        val connectedAt = System.currentTimeMillis()
        val enabled = enabledPackagesOrAwait()
        val active = runCatching { activeNotifications }.getOrNull() ?: return

        var marked = 0
        for (statusBarNotification in active) {
            if (statusBarNotification.packageName !in enabled) continue
            if (statusBarNotification.postTime >= connectedAt - BASELINE_GRACE_MS) continue

            val extras = statusBarNotification.notification
                ?.let { notification -> runCatching { notification.extras }.getOrNull() }
                ?: continue
            val body = runCatching { extractBody(extras) }.getOrNull() ?: continue
            val title = runCatching { extractTitle(extras) }.getOrNull()

            dispatchPolicy.markAsSeen(
                key = statusBarNotification.key,
                title = title,
                body = body,
            )
            marked++
        }

        diagnostics.info(
            DiagnosticCode.LISTENER_CONNECTED,
            "Baseline: $marked dari ${active.size} notifikasi ditandai sudah dibaca",
        )
    }

    private suspend fun enabledPackagesOrAwait(): Set<String> {
        enabledPackages?.let { return it }

        return runCatching { appFilterRepository.enabledPackages.first() }
            .onSuccess { packages -> enabledPackages = packages }
            .getOrElse { error ->
                diagnostics.error(
                    DiagnosticCode.INTERNAL_ERROR,
                    "Daftar aplikasi aktif tidak bisa dibaca: ${error.javaClass.simpleName}",
                )
                emptySet()
            }
    }

    /**
     * Reads the notification defensively: `notification.extras` unmarshals another app's
     * Parcelables and can throw `BadParcelableException`, which used to crash the whole app.
     */
    private fun buildCandidate(statusBarNotification: StatusBarNotification): NotificationCandidate? {
        val notification = statusBarNotification.notification ?: return null
        val extras: Bundle = runCatching { notification.extras }.getOrNull() ?: run {
            diagnostics.error(
                DiagnosticCode.NOTIFICATION_UNREADABLE,
                "Isi notifikasi ${statusBarNotification.packageName} tidak bisa dibaca",
            )
            return null
        }

        return runCatching {
            NotificationCandidate(
                packageName = statusBarNotification.packageName,
                key = statusBarNotification.key,
                title = extractTitle(extras),
                body = extractBody(extras),
                isOwnApp = statusBarNotification.packageName == packageName,
                isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                isOngoing = statusBarNotification.isOngoing,
            )
        }.getOrElse { error ->
            diagnostics.error(
                DiagnosticCode.NOTIFICATION_UNREADABLE,
                "Gagal membaca notifikasi ${statusBarNotification.packageName}: ${error.javaClass.simpleName}",
            )
            null
        }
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

        /** Notifications this close to the connection may still be unread. */
        const val BASELINE_GRACE_MS = 1_500L
    }
}
