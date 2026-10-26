package com.example.notifvoice.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [EnabledAppEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class NotifVoiceDatabase : RoomDatabase() {

    abstract fun enabledAppDao(): EnabledAppDao

    companion object {
        private const val DATABASE_NAME = "notifvoice.db"

        @Volatile
        private var instance: NotifVoiceDatabase? = null

        fun getInstance(context: Context): NotifVoiceDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NotifVoiceDatabase::class.java,
                    DATABASE_NAME,
                ).build().also { instance = it }
            }
    }
}
