package com.goyo.app.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 이미 쓰던 기록(스키마 2)이 최신(4)으로 올라가도 남는지. 실제 SQLite 파일로 확인합니다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class) // 앱 시작 정리 작업과 겹치지 않게
class MigrationTest {
    @Test
    fun migrate2to3KeepsNights() = runBlocking {
        val context: android.content.Context = org.robolectric.RuntimeEnvironment.getApplication()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            // 스키마 2(Room이 만들던 그대로, clipStatus 없음)
            db.execSQL("CREATE TABLE IF NOT EXISTS `session` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `bedAt` INTEGER NOT NULL, `wakeAt` INTEGER NOT NULL, `mode` TEXT NOT NULL, `measureStartedAt` INTEGER, `endedAt` INTEGER, `endReason` TEXT, `lastHeartbeatAt` INTEGER NOT NULL, `audioSource` TEXT NOT NULL, `logFile` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `interruption` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER, `cause` TEXT NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE TABLE IF NOT EXISTS `snore_event` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER NOT NULL, `intensity` TEXT NOT NULL, `peakDb` REAL NOT NULL, `backgroundDb` REAL NOT NULL, `notSnore` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE TABLE IF NOT EXISTS `clip` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `eventId` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `fileName` TEXT NOT NULL, `intensity` TEXT NOT NULL, `peakDb` REAL NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE TABLE IF NOT EXISTS `night_tag` (`sessionId` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`sessionId`, `tag`), FOREIGN KEY(`sessionId`) REFERENCES `session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            for (sql in INDEXES) db.execSQL(sql)
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'old-v2-hash')")
            db.execSQL("INSERT INTO session VALUES (1, 1000, 1000, 30000000, 'SCHEDULED', 1000, 26000000, 'WAKE_TIME', 26000000, 'UNPROCESSED', '')")
            db.execSQL("INSERT INTO snore_event VALUES (10, 1, 600000, 601500, 'HIGH', -30.0, -60.0, 0)")
            db.execSQL("INSERT INTO snore_event VALUES (11, 1, 900000, 901500, 'MID', -40.0, -60.0, 0)")
            db.execSQL("INSERT INTO snore_event VALUES (12, 1, 950000, 951500, 'LOW', -50.0, -60.0, 1)") // 코골이 아님 신고
            db.execSQL("INSERT INTO clip VALUES (5, 1, 10, 597000, 10000, 'clip-1.m4a', 'HIGH', -30.0, 26000000)")
            db.execSQL("INSERT INTO night_tag VALUES (1, '코막힘')")
            db.version = 2
        }

        val room = Room.databaseBuilder(context, GoyoDatabase::class.java, name)
            .addMigrations(GoyoDatabase.MIGRATION_2_3, GoyoDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        val detail = room.sessionDao().detailOnce(1)!!
        assertEquals(3, detail.events.size)
        assertEquals(SnoreLabel.NOT_SNORE, detail.events.first { it.id == 12L }.userLabel) // 신고는 라벨로
        assertEquals(null, detail.events.first { it.id == 10L }.userLabel)
        assertEquals(ClipStatus.SAVED, detail.events.first { it.id == 10L }.clipStatus) // 클립이 있던 코골이
        assertEquals(ClipStatus.MISSED, detail.events.first { it.id == 11L }.clipStatus)
        assertEquals(1, detail.clips.size)
        assertEquals(listOf("코막힘"), detail.tags.map { it.tag })
        room.close()
    }

    private companion object {
        val INDEXES = listOf(
            "CREATE INDEX IF NOT EXISTS `index_interruption_sessionId` ON `interruption` (`sessionId`)",
            "CREATE INDEX IF NOT EXISTS `index_snore_event_sessionId` ON `snore_event` (`sessionId`)",
            "CREATE INDEX IF NOT EXISTS `index_clip_sessionId` ON `clip` (`sessionId`)",
            "CREATE INDEX IF NOT EXISTS `index_clip_eventId` ON `clip` (`eventId`)",
        )
    }
}
