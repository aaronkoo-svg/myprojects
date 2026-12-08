package com.goyo.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SessionEntity::class,
        InterruptionEntity::class,
        SnoreEventEntity::class,
        ClipEntity::class,
        NightTagEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class GoyoDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    companion object {
        /** 2 → 3: 코골이마다 클립 저장 결과. 이미 쌓인 기록은 지우지 않고 유지합니다. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snore_event ADD COLUMN clipStatus TEXT NOT NULL DEFAULT 'MISSED'")
                db.execSQL("UPDATE snore_event SET clipStatus = 'SAVED' WHERE id IN (SELECT eventId FROM clip)")
            }
        }
    }
}
