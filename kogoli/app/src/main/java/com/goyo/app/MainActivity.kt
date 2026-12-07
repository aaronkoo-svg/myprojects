package com.goyo.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.goyo.app.debug.NightDebugScreen
import com.goyo.app.ui.theme.GoyoTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // 1단계: 밤샘 녹음 시험 화면. 시안 화면은 3단계(대기·측정)와 5단계(온보딩)에서 만듭니다.
            GoyoTheme { NightDebugScreen() }
        }
    }
}
