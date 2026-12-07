package com.goyo.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SessionEntity::class,
        InterruptionEntity::class,
        SnoreEventEntity::class,
        ClipEntity::class,
        NightTagEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class GoyoDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
}
