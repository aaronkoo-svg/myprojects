package com.goyo.app.audio

import android.content.Context
import com.goyo.detector.DetectorConfig
import com.goyo.detector.Scores
import com.goyo.detector.SoundClassifier
import com.google.mediapipe.tasks.audio.audioclassifier.AudioClassifier
import com.google.mediapipe.tasks.audio.core.RunningMode
import com.google.mediapipe.tasks.components.containers.AudioData
import com.google.mediapipe.tasks.core.BaseOptions

/**
 * MediaPipe Audio Classifier + YAMNet(assets/yamnet.tflite). 기기 안에서만 돌고 소리를 내보내지 않습니다.
 * 521개 클래스 중 Snoring, Breathing, Speech와 다른 소리(기침·웃음·TV 등) 점수만 씁니다.
 */
class YamnetClassifier private constructor(
    private val classifier: AudioClassifier,
    private val windowSamples: Int,
    sampleRate: Int,
    private val others: Set<String>,
    /** 학습 모델이 있으면 그 입력 클래스 점수도 넘깁니다 */
    private val modelFeatures: Set<String>,
) : SoundClassifier, AutoCloseable {

    private val audio = AudioData.create(
        AudioData.AudioDataFormat.builder().setNumOfChannels(1).setSampleRate(sampleRate.toFloat()).build(),
        windowSamples,
    )

    override fun classify(window: FloatArray): Scores {
        audio.load(window, 0, minOf(window.size, windowSamples))
        val result = classifier.classify(audio)
        var snore = 0f
        var speech = 0f
        var breathing = 0f
        var other = 0f
        val classes = if (modelFeatures.isEmpty()) null else HashMap<String, Float>()
        // 창 하나지만 결과가 여러 개면 가장 높은 값
        for (r in result.classificationResults()) {
            for (c in r.classifications()) {
                for (cat in c.categories()) {
                    val name = cat.categoryName()
                    val score = cat.score()
                    when (name) {
                        DetectorConfig.SNORING -> snore = maxOf(snore, score)
                        DetectorConfig.BREATHING -> breathing = maxOf(breathing, score)
                    }
                    if (name == DetectorConfig.SPEECH) speech = maxOf(speech, score)
                    if (name in others) other = maxOf(other, score)
                    if (classes != null && name in modelFeatures) classes[name] = maxOf(classes[name] ?: 0f, score)
                }
            }
        }
        return Scores(snoring = snore, speech = speech, breathing = breathing, other = other, classes = classes ?: emptyMap())
    }

    override fun close() = classifier.close()

    companion object {
        const val MODEL = "yamnet.tflite"

        fun create(context: Context, config: DetectorConfig): YamnetClassifier {
            val modelFeatures = config.model?.features.orEmpty()
            val names = (listOf(DetectorConfig.SNORING, DetectorConfig.BREATHING, DetectorConfig.SPEECH) + config.otherSoundClasses + modelFeatures).distinct()
            val options = AudioClassifier.AudioClassifierOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).build())
                .setRunningMode(RunningMode.AUDIO_CLIPS)
                .setCategoryAllowlist(names)
                .setMaxResults(names.size)
                .build()
            return YamnetClassifier(
                AudioClassifier.createFromOptions(context, options),
                config.windowSamples,
                config.sampleRate,
                config.otherSoundClasses.toSet(),
                modelFeatures.toSet(),
            )
        }
    }
}
