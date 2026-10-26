package com.example.notifvoice.data.repository

import android.content.Intent
import android.content.pm.PackageManager
import com.example.notifvoice.data.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

/**
 * Lists the apps that appear in the launcher.
 *
 * It uses [PackageManager.queryIntentActivities] with a `MAIN/LAUNCHER` intent, which
 * matches the `<queries>` declaration in the manifest: no restricted
 * `QUERY_ALL_PACKAGES` permission is needed, and users only see apps they recognise.
 */
class InstalledAppsRepository(
    private val packageManager: PackageManager,
    private val ownPackageName: String,
) {

    suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        runCatching {
            val collator = Collator.getInstance()
            val launcherIntent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)

            packageManager
                .queryIntentActivities(launcherIntent, 0)
                .asSequence()
                .filter { it.activityInfo?.packageName != null }
                .map { resolveInfo ->
                    val packageName = resolveInfo.activityInfo.packageName
                    val rawLabel = runCatching { resolveInfo.loadLabel(packageManager)?.toString() }
                        .getOrNull()
                        ?.trim()
                    InstalledApp(
                        packageName = packageName,
                        label = rawLabel?.takeIf { it.isNotEmpty() } ?: packageName,
                    )
                }
                .filter { it.packageName != ownPackageName }
                .distinctBy { it.packageName }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
                .toList()
        }.getOrElse { emptyList() }
    }
}
