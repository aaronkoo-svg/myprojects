package com.goyo.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.GoyoTheme
import com.goyo.app.ui.theme.LocalGoyoType
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GoyoTheme { PlaceholderScreen() }
        }
    }
}

/** 프로젝트 골격 확인용 임시 화면(스플래시 시안 00 축약). 온보딩 단계에서 교체 */
@Composable
private fun PlaceholderScreen() {
    val type = LocalGoyoType.current
    Column(
        modifier = Modifier.fillMaxSize().background(GoyoColor.Accent),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = type.screenTitle, color = GoyoColor.Black)
        Text(stringResource(R.string.splash_tagline), style = type.body, color = GoyoColor.Black)
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
private fun PlaceholderPreview() {
    GoyoTheme { PlaceholderScreen() }
}
