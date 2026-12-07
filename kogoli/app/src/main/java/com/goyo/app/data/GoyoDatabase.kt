package com.goyo.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

// SnoreEvent, Clip, NightTag는 2·4단계에서 추가합니다.
@Database(
    entities = [SessionEntity::class, InterruptionEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class GoyoDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
}
