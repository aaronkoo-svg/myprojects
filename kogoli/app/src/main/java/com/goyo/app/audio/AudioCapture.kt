package com.goyo.app.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
import com.goyo.app.service.NightConfig
import java.util.concurrent.Executors

/**
 * AudioRecord로 16kHz 모노 PCM을 계속 읽습니다. 오류가 나면 닫고 다시 엽니다.
 * 읽은 소리는 [Listener]에 넘길 뿐 여기서 저장하지 않습니다.
 */
class AudioCapture(
    private val context: Context,
    private val listener: Listener,
) {
    interface Listener {
        /** 오디오 스레드에서 호출. [silenced]면 시스템이 이 앱 녹음을 무음 처리 중 */
        fun onAudio(buffer: ShortArray, count: Int, silenced: Boolean)

        fun onEvent(message: String)
    }

    @Volatile private var running = false
    @Volatile private var silenced = false
    private var thread: Thread? = null
    private val callbackExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "goyo-audio-cb") }

    @Volatile var sourceName: String = ""
        private set

    fun start() {
        if (running) return
        running = true
        thread = Thread(::loop, "goyo-audio").apply { start() }
    }

    fun stop() {
        running = false
        thread?.let {
            it.interrupt()
            it.join(2_000)
        }
        thread = null
        callbackExecutor.shutdown()
    }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val buf = ShortArray(NightConfig.READ_CHUNK_SAMPLES)
        var failures = 0
        while (running) {
            val rec = createRecord()
            if (rec == null) {
                listener.onEvent("녹음기를 열지 못했어요")
                failures++
                if (!sleepBackoff(failures)) break
                continue
            }
            var silenceCallback: Any? = null
            try {
                rec.startRecording()
                if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    listener.onEvent("녹음 시작 실패: recordingState=${rec.recordingState}")
                } else {
                    if (Build.VERSION.SDK_INT >= 29) silenceCallback = watchSilence(rec)
                    listener.onEvent("녹음 시작: 소스=$sourceName")
                    failures = 0
                    while (running) {
                        val n = rec.read(buf, 0, buf.size)
                        if (n > 0) {
                            listener.onAudio(buf, n, silenced)
                        } else {
                            listener.onEvent("녹음 읽기 오류: $n")
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                listener.onEvent("녹음 예외: $e")
            } finally {
                if (Build.VERSION.SDK_INT >= 29 && silenceCallback != null) {
                    runCatching { rec.unregisterAudioRecordingCallback(silenceCallback as AudioManager.AudioRecordingCallback) }
                }
                runCatching { rec.stop() }
                rec.release()
                silenced = false
            }
            if (running) {
                failures++
                if (!sleepBackoff(failures)) break
            }
        }
    }

    private fun sleepBackoff(failures: Int): Boolean = try {
        Thread.sleep(minOf(500L * failures, NightConfig.AUDIO_RETRY_MAX_MS))
        true
    } catch (_: InterruptedException) {
        false
    }

    @SuppressLint("MissingPermission") // 서비스 시작 전에 권한을 확인합니다
    private fun createRecord(): AudioRecord? {
        val rate = NightConfig.SAMPLE_RATE
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val min = AudioRecord.getMinBufferSize(rate, channel, encoding)
        if (min <= 0) return null
        val size = maxOf(min * 4, rate * 2) // 1초 이상
        val sources = buildList {
            if (supportsUnprocessed()) add(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED")
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION")
        }
        for ((source, name) in sources) {
            val rec = try {
                AudioRecord(source, rate, channel, encoding, size)
            } catch (e: Exception) {
                listener.onEvent("AudioRecord($name) 생성 예외: $e")
                continue
            }
            if (rec.state == AudioRecord.STATE_INITIALIZED) {
                sourceName = name
                return rec
            }
            rec.release()
        }
        return null
    }

    private fun supportsUnprocessed(): Boolean {
        val am = context.getSystemService(AudioManager::class.java)
        return am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
    }

    /** 다른 앱(통화 등)이 마이크를 가져가면 이 앱 녹음은 무음이 됩니다. 그 상태를 따라갑니다. */
    @RequiresApi(29)
    private fun watchSilence(rec: AudioRecord): AudioManager.AudioRecordingCallback {
        fun apply(config: AudioRecordingConfiguration?) {
            val now = config?.isClientSilenced ?: false
            if (now != silenced) {
                silenced = now
                listener.onEvent(if (now) "다른 앱이 마이크를 사용 중: 녹음이 무음 처리됨" else "마이크 무음 처리 풀림")
            }
        }
        val cb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                apply(configs.firstOrNull())
            }
        }
        rec.registerAudioRecordingCallback(callbackExecutor, cb)
        apply(rec.activeRecordingConfiguration)
        return cb
    }
}
