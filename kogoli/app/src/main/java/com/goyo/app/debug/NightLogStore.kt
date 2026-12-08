package com.goyo.app.debug

import android.content.Context
import android.util.Log
import com.goyo.app.service.NightConfig
import com.goyo.app.util.Formats
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 실기기 밤샘 시험용 로그. 앱 전용 폴더(files/logs)에 밤마다 파일 하나를 남깁니다.
 * 소리는 남기지 않고 상태·음량 숫자·기기 상태만 적습니다.
 */
@Singleton
class NightLogStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File get() = File(context.filesDir, "logs").apply { mkdirs() }
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "goyo-log") }

    fun newFileName(startMs: Long): String = "night-${Formats.fileStamp(startMs)}.log"

    fun file(name: String): File = File(dir, name)

    /** 시각을 붙여 한 줄 씁니다. */
    fun append(name: String, message: String, atMs: Long = System.currentTimeMillis()) {
        appendRaw(name, "${Formats.stamp(atMs)} $message")
    }

    fun appendRaw(name: String, line: String) {
        Log.d(TAG, line)
        io.execute {
            runCatching { file(name).appendText(line + "\n") }
                .onFailure { Log.w(TAG, "log write failed", it) }
        }
    }

    /** 서비스가 정리될 때처럼 바로 써야 할 때 */
    fun appendNow(name: String, message: String) {
        val line = "${Formats.stamp(System.currentTimeMillis())} $message"
        Log.d(TAG, line)
        runCatching { file(name).appendText(line + "\n") }
    }

    fun tail(name: String, lines: Int = 60): String {
        val f = file(name)
        if (!f.exists()) return ""
        return f.readLines().takeLast(lines).joinToString("\n")
    }

    fun deleteOld(nowMs: Long = System.currentTimeMillis()) {
        val limit = nowMs - TimeUnit.DAYS.toMillis(NightConfig.LOG_KEEP_DAYS)
        dir.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.delete() }
    }

    companion object {
        const val TAG = "GoyoNight"
    }
}
