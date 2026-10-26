package com.example.notifvoice.data.repository

import com.example.notifvoice.data.local.EnabledAppDao
import com.example.notifvoice.data.local.EnabledAppEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Single source of truth for "which packages should be spoken".
 * The notification listener service subscribes to [enabledPackages]; the UI toggles rows.
 */
class AppFilterRepository(
    private val dao: EnabledAppDao,
) {

    val enabledApps: Flow<List<EnabledAppEntity>> = dao.observeEnabledApps()

    val enabledPackages: Flow<Set<String>> =
        dao.observeEnabledApps().map { apps -> apps.mapTo(LinkedHashSet()) { it.packageName } }

    suspend fun setEnabled(packageName: String, appLabel: String, enabled: Boolean) {
        if (enabled) {
            dao.enable(
                EnabledAppEntity(
                    packageName = packageName,
                    appLabel = appLabel,
                ),
            )
        } else {
            dao.disable(packageName)
        }
    }

    /**
     * Removes filters that point at uninstalled apps so the stored list cannot grow forever.
     */
    suspend fun pruneUninstalled(installedPackages: Collection<String>) {
        if (installedPackages.isEmpty()) return
        dao.deleteMissing(installedPackages.distinct())
    }
}
