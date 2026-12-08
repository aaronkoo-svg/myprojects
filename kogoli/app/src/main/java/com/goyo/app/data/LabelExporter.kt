package com.goyo.app.data

import android.content.Context
import android.os.Build
import com.goyo.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 학습 데이터 내보내기. 사용자가 라벨을 단 코골이 클립(10초 m4a)과 라벨을 zip 하나로 묶습니다.
 * - 서버로 보내지 않습니다. 사용자가 공유 창에서 고른 곳으로만 갑니다.
 * - 밤은 무작위 설치 값으로 익명화한 이름으로만 묶습니다(날짜·시각은 넣지 않음).
 * - 말소리가 섞인 소리는 애초에 저장하지 않으므로 들어가지 않습니다.
 * 형식은 tools/train/train.py가 읽습니다.
 */
@Singleton
class LabelExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: SessionDao,
    private val repository: NightRepository,
    private val settings: SettingsRepository,
) {
    fun labeledCount(): Flow<Int> = dao.labeledClipCount()

    data class Result(val file: File, val clips: Int, val snore: Int, val notSnore: Int)

    suspend fun export(): Result? = withContext(Dispatchers.IO) {
        val salt = settings.installId()
        val sensitivity = settings.current().sensitivity
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "goyo-labels-${LocalDate.now()}.zip")
        var clips = 0
        var snore = 0
        var notSnore = 0
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            val csv = StringBuilder("file,label,night,startOffsetMs,eventDurationMs,intensity,peakDb,backgroundDb,sensitivity,device,appVersion\n")
            for (d in dao.sessionsWithLabels()) {
                val night = anon(salt, d.session.id)
                for (e in d.events) {
                    val label = e.userLabel ?: continue
                    val clip = d.clips.firstOrNull { it.eventId == e.id } ?: continue
                    val f = repository.clipFile(clip)
                    if (!f.exists()) continue
                    val name = "clips/$night-${e.id}.m4a"
                    zip.putNextEntry(ZipEntry(name))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    csv.append(
                        listOf(
                            name, label.name, night, e.startAt - clip.startAt, e.endAt - e.startAt, e.intensity.name,
                            "%.1f".format(e.peakDb), "%.1f".format(e.backgroundDb), sensitivity.name,
                            "\"${Build.MANUFACTURER} ${Build.MODEL}\"", BuildConfig.VERSION_NAME,
                        ).joinToString(","),
                    ).append("\n")
                    clips++
                    if (label == SnoreLabel.SNORE) snore++ else notSnore++
                }
            }
            zip.putNextEntry(ZipEntry("labels.csv"))
            zip.write(csv.toString().toByteArray())
            zip.closeEntry()
        }
        if (clips == 0) null else Result(out, clips, snore, notSnore)
    }

    private fun anon(salt: String, sessionId: Long): String =
        MessageDigest.getInstance("SHA-256").digest("$salt:$sessionId".toByteArray())
            .take(5).joinToString("") { "%02x".format(it) }
}
