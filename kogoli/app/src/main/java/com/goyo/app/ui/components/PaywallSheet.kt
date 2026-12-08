package com.goyo.app.ui.components

import androidx.compose.ui.res.stringResource
import com.goyo.app.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType

/** 광고 제거 결제 바텀 시트(07 시안). 설정과 리포트(3밤째 한 번)에서 씁니다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallSheet(price: String, onBuy: () -> Unit, onRestore: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = GoyoColor.Accent,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp).width(36.dp).height(4.dp).clip(CircleShape).background(GoyoColor.Black.copy(alpha = 0.3f))) },
    ) {
        PaywallContent(price, onBuy, onRestore)
    }
}

/** 광고 제거 결제 시트(라벤더) */
@Composable
private fun PaywallContent(price: String, onBuy: () -> Unit, onRestore: () -> Unit) {
    val type = LocalGoyoType.current
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        Canvas(Modifier.matchParentSize()) {
            val d = 168.dp.toPx()
            drawHalftone(ArtShape.DISC, Rect(Offset(size.width - d * 0.72f, 10.dp.toPx()), Size(d, d)))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.paywall_title), style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.1f), color = GoyoColor.Black)
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.paywall_text), style = type.body.copy(fontWeight = FontWeight.Medium), color = GoyoColor.Black)
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(price, style = type.displayTitle.copy(fontSize = type.displayTitle.fontSize * 0.8f), color = GoyoColor.Black)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.paywall_once),
                    style = type.label.copy(fontSize = type.label.fontSize * 1.1f),
                    color = GoyoColor.Black,
                    modifier = Modifier.border(1.5.dp, GoyoColor.Black, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(stringResource(R.string.paywall_buy), onBuy, container = GoyoColor.Black, content = GoyoColor.Text)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onRestore),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.settings_restore), style = type.section.copy(textDecoration = TextDecoration.Underline), color = GoyoColor.Black)
            }
        }
    }
}
