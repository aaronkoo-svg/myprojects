package com.goyo.app.audio

import android.content.Context
import com.goyo.detector.Scores
import com.goyo.detector.SoundClassifier
import com.google.mediapipe.tasks.audio.audioclassifier.AudioClassifier
import com.google.mediapipe.tasks.audio.core.RunningMode
import com.google.mediapipe.tasks.components.containers.AudioData
import com.google.mediapipe.tasks.core.BaseOptions

/**
 * MediaPipe Audio Classifier + YAMNet(assets/yamnet.tflite). 기기 안에서만 돌고 소리를 내보내지 않습니다.
 * 521개 클래스 중 Snoring과 Speech 점수만 씁니다.
 */
class YamnetClassifier private constructor(
    private val classifier: AudioClassifier,
    private val windowSamples: Int,
    sampleRate: Int,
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
        // 창 하나지만 결과가 여러 개면 가장 높은 값
        for (r in result.classificationResults()) {
            for (c in r.classifications()) {
                for (cat in c.categories()) {
                    when (cat.categoryName()) {
                        SNORING -> snore = maxOf(snore, cat.score())
                        SPEECH -> speech = maxOf(speech, cat.score())
                    }
                }
            }
        }
        return Scores(snoring = snore, speech = speech)
    }

    override fun close() = classifier.close()

    companion object {
        const val MODEL = "yamnet.tflite"
        const val SNORING = "Snoring"
        const val SPEECH = "Speech"

        fun create(context: Context, windowSamples: Int, sampleRate: Int): YamnetClassifier {
            val options = AudioClassifier.AudioClassifierOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).build())
                .setRunningMode(RunningMode.AUDIO_CLIPS)
                .setCategoryAllowlist(listOf(SNORING, SPEECH))
                .setMaxResults(2)
                .build()
            return YamnetClassifier(AudioClassifier.createFromOptions(context, options), windowSamples, sampleRate)
        }
    }
}
