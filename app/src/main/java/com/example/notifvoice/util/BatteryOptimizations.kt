package com.example.notifvoice.util

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings

/**
 * Detects the most common reason a notification listener silently stops working on phones
 * from Xiaomi, Oppo, Vivo and Samsung: the OEM battery manager kills the background process.
 */
object BatteryOptimizations {

    /**
     * True when the app is exempt from battery optimisation (or when the device does not
     * expose the setting). Unknown devices are treated as exempt so the UI does not raise a
     * warning it cannot back up.
     */
    fun isIgnoringOptimizations(context: Context): Boolean = runCatching {
        val powerManager = context.getSystemService(PowerManager::class.java)
            ?: return@runCatching true
        powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(true)

    /** Opens the system list where the user can exempt Alih Suara from optimisation. */
    fun openSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return

        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
