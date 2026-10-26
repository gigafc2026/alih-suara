package com.example.notifvoice.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.notifvoice.service.NotifVoiceListenerService

/** Helpers for the two permissions this app cares about. */
object NotificationPermissions {

    /**
     * True when the user granted "Notification access" to this app in system settings.
     * This is what allows the [com.example.notifvoice.service.NotifVoiceListenerService]
     * to be bound by the system.
     */
    fun hasNotificationAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)

    fun openNotificationAccessSettings(context: Context) {
        // Android 11+ can deep-link straight to Alih Suara's own toggle; not every OEM
        // implements this screen, so fall back to the listener list below.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val detailIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(context, NotifVoiceListenerService::class.java),
                )
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (tryStart(context, detailIntent)) return
        }

        val notificationAccess = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val opened = tryStart(context, notificationAccess) ||
            tryStart(context, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (!opened) {
            tryStart(context, appDetailsIntent(context))
        }
    }

    /** Android 13+ runtime permission. Older versions always return true. */
    fun hasPostNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    fun openAppNotificationSettings(context: Context) {
        val notificationSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (!tryStart(context, notificationSettings)) {
            tryStart(context, appDetailsIntent(context))
        }
    }

    private fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun tryStart(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent) }.isSuccess
}
