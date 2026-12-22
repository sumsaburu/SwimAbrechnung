package com.swim.abrechnung.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local Room Database for the SwimAbrechnung app.
 */
@Database(entities = [UserProfile::class, Entry::class], version = 6, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun entryDao(): EntryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "swim_abrechnung_database"
                )
                // Alle veroeffentlichten Versionen nutzen Schema 6. Kuenftige Schemaaenderungen
                // brauchen eine echte Migration – Nutzerdaten werden nie mehr verworfen.
                .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
