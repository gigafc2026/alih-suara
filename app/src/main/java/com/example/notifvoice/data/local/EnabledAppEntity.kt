package com.example.notifvoice.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One row per application whose notifications the user wants to hear.
 *
 * Only *enabled* applications are stored, so an empty table means "nothing to read".
 * The label is cached so the service can speak an app name even before the UI loads.
 */
@Entity(tableName = "enabled_apps")
data class EnabledAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val enabledAt: Long = System.currentTimeMillis(),
)
