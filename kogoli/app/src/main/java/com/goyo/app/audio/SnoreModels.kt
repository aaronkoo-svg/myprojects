package com.goyo.app.audio

import android.content.Context
import com.goyo.detector.SnoreModel

/**
 * 학습한 코골이 분류기(assets/snore_model.txt). 파일이 없으면 null이고, 감지기는 기존 규칙을 씁니다.
 * 새 모델은 tools/train/train.py로 만들고, 떼어 둔 밤에서 지금 규칙보다 나을 때만 넣으세요.
 */
object SnoreModels {
    const val ASSET = "snore_model.txt"

    @Volatile private var cached: Result<SnoreModel?>? = null

    fun load(context: Context): SnoreModel? {
        cached?.let { return it.getOrNull() }
        val r = runCatching {
            if (context.assets.list("")?.contains(ASSET) == true) {
                SnoreModel.parse(context.assets.open(ASSET).bufferedReader().readText())
            } else {
                null
            }
        }
        cached = r
        return r.getOrNull()
    }
}
