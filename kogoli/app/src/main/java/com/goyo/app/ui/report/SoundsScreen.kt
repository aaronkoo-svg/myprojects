package com.goyo.app.ui.report

import androidx.compose.ui.res.stringResource
import com.goyo.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.data.SnoreLabel
import com.goyo.app.ui.Labels
import com.goyo.app.ui.components.Divider
import com.goyo.app.ui.components.GoyoIcon
import com.goyo.app.ui.components.IconButton
import com.goyo.app.ui.components.PlayButton
import com.goyo.app.ui.components.ScreenPadding
import com.goyo.app.ui.components.TagChip
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import com.goyo.app.util.Formats

/** 저장된 소리 모두 듣기: 코골이 맞음/아님 표시. 아님은 점수에서 빠지고, 표시는 학습 데이터로 보낼 수 있음 */
@Composable
fun SoundsScreen(onBack: () -> Unit, vm: SoundsViewModel = hiltViewModel()) {
    val type = LocalGoyoType.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val u = ui ?: return
    LazyColumn(
        Modifier.fillMaxSize().background(GoyoColor.Black).statusBarsPadding().padding(horizontal = ScreenPadding),
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            IconButton(GoyoIcon.BACK, stringResource(R.string.back), GoyoColor.Text, onBack)
            // 측정 테스트·리포트와 같은 높이(뒤로 아래 16dp)에서 제목 시작
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.sounds_title), style = type.screenTitle, color = GoyoColor.Text)
            Spacer(Modifier.height(4.dp))
            Text(u.dateLabel, style = type.body, color = GoyoColor.Text2)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.sounds_text),
                style = type.bodySmall,
                color = GoyoColor.Text2,
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.sounds_progress, u.items.size, u.labeled), style = type.section, color = GoyoColor.Accent)
            Spacer(Modifier.height(8.dp))
            Divider()
            if (u.items.isEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.noclip_none), style = type.body, color = GoyoColor.Text2)
            }
        }
        items(u.items, key = { it.clip.id }) { item ->
            val playing = player.clip?.id == item.clip.id && player.playing
            val label = item.event?.userLabel
            Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            Formats.clock(item.clip.startAt + 3_000),
                            style = type.numberMedium.copy(fontSize = type.numberMedium.fontSize * 0.8f),
                            color = if (label == SnoreLabel.NOT_SNORE) GoyoColor.Text2 else GoyoColor.Accent,
                        )
                        Text("${Labels.intensity(androidx.compose.ui.platform.LocalContext.current, item.clip.intensity)} · ${Labels.clipLengthText(androidx.compose.ui.platform.LocalContext.current, item.clip.durationMs)}", style = type.bodySmall, color = GoyoColor.Text2)
                    }
                    PlayButton(playing, { vm.play(item) }, if (playing) stringResource(R.string.pause) else stringResource(R.string.play_sound, Formats.clock(item.clip.startAt + 3_000)))
                }
                if (item.event != null) {
                    Spacer(Modifier.height(10.dp))
                    com.goyo.app.ui.components.SegmentedChoice(
                        listOf(stringResource(R.string.sounds_yes), stringResource(R.string.sounds_no)),
                        selected = when (label) { SnoreLabel.SNORE -> 0; SnoreLabel.NOT_SNORE -> 1; else -> null },
                        onSelect = { vm.label(item, if (it == 0) SnoreLabel.SNORE else SnoreLabel.NOT_SNORE) },
                    )
                }
            }
            Divider()
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}
