package com.goyo.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.goyo.app.debug.NightLogStore
import com.goyo.detector.Intensity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

/** 학습 데이터 내보내기: 라벨 단 클립만, 밤은 익명, 날짜·시각 없음 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class) // 앱 시작 정리 작업과 겹치지 않게
class LabelExporterTest {
    @Test
    fun exportsOnlyLabeledClipsAnonymously() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, GoyoDatabase::class.java).allowMainThreadQueries().build()
        val dao = db.sessionDao()
        val store = PreferenceDataStoreFactory.create { File(context.filesDir, "test-settings.preferences_pb") }
        val settings = SettingsRepository(store)
        val repo = NightRepository(context, dao, NightLogStore(context))
        val exporter = LabelExporter(context, dao, repo, settings)

        val sid = dao.insert(SessionEntity(startedAt = 1_700_000_000_000, bedAt = 0, wakeAt = 1, measureStartedAt = 0, endedAt = 1, lastHeartbeatAt = 1))
        fun event(t: Long, label: SnoreLabel?) = runBlocking {
            val id = dao.insertEvent(SnoreEventEntity(sessionId = sid, startAt = t, endAt = t + 1_400, intensity = Intensity.HIGH, peakDb = -30f, backgroundDb = -60f))
            val f = File(repo.clipsDir, "c$id.m4a").apply { writeText("audio") }
            dao.insertClip(ClipEntity(sessionId = sid, eventId = id, startAt = t - 3_000, durationMs = 10_000, fileName = f.name, intensity = Intensity.HIGH, peakDb = -30f, createdAt = 0))
            if (label != null) dao.setLabel(id, label)
            id
        }
        event(1_700_000_100_000, SnoreLabel.SNORE)
        val notSnoreId = event(1_700_000_200_000, SnoreLabel.NOT_SNORE)
        event(1_700_000_300_000, null) // 라벨 없음 → 안 들어감

        val r = exporter.export()!!
        assertEquals(2, r.clips)
        assertEquals(1, r.snore)
        assertEquals(1, r.notSnore)
        ZipFile(r.file).use { zip ->
            val csv = zip.getInputStream(zip.getEntry("labels.csv")).bufferedReader().readLines()
            assertEquals("file,label,night,startOffsetMs,eventDurationMs,intensity,peakDb,backgroundDb,sensitivity,device,appVersion", csv[0])
            assertEquals(3, csv.size)
            assertTrue(csv[1].contains(",3000,1400,HIGH,"))
            assertFalse("날짜·시각이 들어가면 안 됨", csv.any { it.contains("1700000") })
            assertEquals(2, zip.entries().toList().count { it.name.startsWith("clips/") })
        }
        // 코골이 아님 라벨은 점수에서도 빠짐
        assertTrue(dao.detailOnce(sid)!!.events.first { it.id == notSnoreId }.notSnore)
        db.close()
    }
}
