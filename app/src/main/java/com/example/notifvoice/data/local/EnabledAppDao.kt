package com.example.notifvoice.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EnabledAppDao {

    @Query("SELECT * FROM enabled_apps ORDER BY appLabel COLLATE NOCASE ASC")
    fun observeEnabledApps(): Flow<List<EnabledAppEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM enabled_apps WHERE packageName = :packageName)")
    suspend fun isEnabled(packageName: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enable(app: EnabledAppEntity)

    @Query("DELETE FROM enabled_apps WHERE packageName = :packageName")
    suspend fun disable(packageName: String)

    /** Drops filters for apps that are no longer installed. */
    @Query("DELETE FROM enabled_apps WHERE packageName NOT IN (:installedPackages)")
    suspend fun deleteMissing(installedPackages: List<String>)
}
