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
    version = 4,
    exportSchema = false,
)
abstract class GoyoDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    companion object {
        /** 2 → 3: 코골이마다 클립 저장 결과. 이미 쌓인 기록은 지우지 않고 유지합니다. */
        /** 3 → 4: 사용자 라벨(학습용). 예전 "코골이 아님" 신고는 NOT_SNORE 라벨로 옮깁니다. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snore_event ADD COLUMN userLabel TEXT")
                db.execSQL("UPDATE snore_event SET userLabel = 'NOT_SNORE' WHERE notSnore = 1")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snore_event ADD COLUMN clipStatus TEXT NOT NULL DEFAULT 'MISSED'")
                db.execSQL("UPDATE snore_event SET clipStatus = 'SAVED' WHERE id IN (SELECT eventId FROM clip)")
            }
        }
    }
}
