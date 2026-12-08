package com.goyo.app.audio

import android.content.Context
import com.goyo.app.data.SettingsRepository
import com.goyo.app.service.LevelBar
import com.goyo.app.service.NightConfig
import com.goyo.detector.DetectionPipeline
import com.goyo.detector.DetectorConfig
import com.goyo.detector.DetectorOutput
import com.goyo.detector.Scores
import com.goyo.detector.SoundClassifier
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import javax.inject.Inject

/** 소리 확인 화면의 한 순간 판정 */
enum class Verdict { WAITING, QUIET, NOT_SNORE, SNORE, OTHER_SOUND, SPEECH }

data class LiveState(
    val running: Boolean = false,
    val ready: Boolean = false,
    val failed: Boolean = false,
    val verdict: Verdict = Verdict.WAITING,
    /** 마지막으로 분류한 창의 코골이 점수(0..1) */
    val snoreScore: Float = 0f,
    val levels: List<LevelBar> = emptyList(),
    /** 코골이 소리가 들린 횟수(연속 창을 1회로) */
    val heard: Int = 0,
    /** 30초 안에 3회 이상 → 밤이었다면 기록되는 상태 */
    val wouldRecord: Boolean = false,
    val backgroundDb: Float? = null,
) {
    val noisy: Boolean get() = (backgroundDb ?: -100f) > NightConfig.NOISY_BACKGROUND_DB
}

/**
 * 화면이 떠 있는 동안만 마이크를 듣고 코골이 판정을 보여 주는 가벼운 리스너.
 * 밤 측정 서비스와 같은 감지기를 쓰지만 아무것도 저장하지 않습니다.
 * 앱 화면이 앞에 있을 때만 씁니다(포그라운드 서비스 없음).
 */
class LiveListener @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : AudioCapture.Listener {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    private var executor = Executors.newSingleThreadExecutor()
    private var scope: CoroutineScope? = null
    private var capture: AudioCapture? = null
    private var job: Job? = null
    private var chunks = Channel<ShortArray>(Channel.UNLIMITED)

    fun start() {
        if (_state.value.running) return
        executor = Executors.newSingleThreadExecutor { r -> Thread(r, "goyo-live") }
        val s = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
        scope = s
        chunks = Channel(Channel.UNLIMITED)
        _state.value = LiveState(running = true)
        job = s.launch {
            val config = DetectorConfig.of(settings.current().sensitivity, SnoreModels.load(context))
            val classifier: YamnetClassifier? = try {
                YamnetClassifier.create(context, config)
            } catch (e: Throwable) {
                null
            }
            if (classifier == null) {
                _state.value = _state.value.copy(failed = true)
                return@launch
            }
            val pipeline = DetectionPipeline(classifier, config)
            pipeline.reset(System.currentTimeMillis())
            capture = AudioCapture(context, this@LiveListener).also { it.start() }
            _state.value = _state.value.copy(ready = true)
            val levels = ArrayDeque<LevelBar>()
            try {
                for (chunk in chunks) {
                    for (step in pipeline.push(chunk)) {
                        val w = step.window
                        levels.addLast(LevelBar(((w.db + 70f) / 50f).coerceIn(0f, 1f), w.isSnore))
                        while (levels.size > NightConfig.LEVEL_BARS) levels.removeFirst()
                        val verdict = when {
                            w.isSnore -> Verdict.SNORE
                            w.filtered -> Verdict.OTHER_SOUND
                            w.isSpeech -> Verdict.SPEECH
                            !w.classified -> Verdict.QUIET
                            else -> Verdict.NOT_SNORE
                        }
                        val heard = step.outputs.count { it is DetectorOutput.CandidateFinished }
                        _state.value = _state.value.copy(
                            verdict = verdict,
                            snoreScore = if (w.classified) w.snoring else _state.value.snoreScore * 0.8f,
                            levels = levels.toList(),
                            heard = _state.value.heard + heard,
                            wouldRecord = pipeline.detector.inSection,
                            backgroundDb = w.backgroundDb.takeUnless { it.isNaN() } ?: _state.value.backgroundDb,
                        )
                    }
                }
            } finally {
                classifier.close()
            }
        }
    }

    fun stop() {
        capture?.stop()
        capture = null
        chunks.close()
        job = null
        scope = null
        executor.shutdown()
        _state.value = LiveState()
    }

    override fun onAudio(buffer: ShortArray, count: Int, silenced: Boolean) {
        if (!silenced) chunks.trySend(buffer.copyOf(count))
    }

    override fun onEvent(message: String) = Unit
}
