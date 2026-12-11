package com.cliboard.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [EphemeralCaptureEntity::class],
    version = 1,
    exportSchema = true
)
abstract class EphemeralDatabase : RoomDatabase() {
    abstract fun ephemeralCaptureDao(): EphemeralCaptureDao

    companion object {
        const val DATABASE_NAME: String = "cliboard_ephemeral.db"

        fun create(context: Context): EphemeralDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                EphemeralDatabase::class.java,
                DATABASE_NAME
            ).build()

        fun createInMemory(context: Context): EphemeralDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                EphemeralDatabase::class.java
            ).allowMainThreadQueries().build()
    }
}
