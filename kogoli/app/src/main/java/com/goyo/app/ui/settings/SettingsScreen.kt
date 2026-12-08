package com.goyo.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.BuildConfig
import com.goyo.app.data.MeasureMode
import com.goyo.app.ui.Labels
import com.goyo.app.ui.components.ArtShape
import com.goyo.app.ui.components.Divider
import com.goyo.app.ui.components.PrimaryButton
import com.goyo.app.ui.components.ScreenPadding
import com.goyo.app.ui.components.TagChip
import com.goyo.app.ui.components.drawHalftone
import com.goyo.app.ui.measure.findActivity
import com.goyo.app.ui.onboarding.TimeDialog
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import com.goyo.detector.Sensitivity
import java.time.DayOfWeek

private enum class Dialog { BED, WAKE, MODE, REPEAT, SENSITIVITY, RETENTION, DELETE, HOW, PRIVACY, EXPORT }

/** 07 설정 + 광고 제거 바텀 시트 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onOpenDebug: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val type = LocalGoyoType.current
    val context = LocalContext.current
    val s by vm.state.collectAsStateWithLifecycle()
    val billing by vm.billingState.collectAsStateWithLifecycle()
    val labeled by vm.labeledCount.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var paywall by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshBilling() }
    LaunchedEffect(billing.message) {
        billing.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }
    val settings = s ?: return

    Column(
        Modifier.fillMaxSize().background(GoyoColor.Black).verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(horizontal = ScreenPadding),
    ) {
        Spacer(Modifier.height(28.dp))
        Text("설정", style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.3f), color = GoyoColor.Text)
        Section("측정")
        Item("취침 · 기상 시간", "${settings.times.bed}~${settings.times.wake}") { dialog = Dialog.BED }
        Item("측정 방식", Labels.modeShort(settings.mode)) { dialog = Dialog.MODE }
        Item("취침 알림 요일", Labels.repeat(settings.repeatDays)) { dialog = Dialog.REPEAT }
        Item("코골이 감도", Labels.sensitivity(settings.sensitivity)) { dialog = Dialog.SENSITIVITY }
        Section("녹음")
        Item("소리 보관 기간", if (settings.retentionDays == 0) "보관 안 함" else "${settings.retentionDays}일") { dialog = Dialog.RETENTION }
        Item("녹음 모두 지우기", null) { dialog = Dialog.DELETE }
        Section("감지 개선")
        Item("학습 데이터 보내기", if (labeled > 0) "표시한 소리 ${labeled}개" else "표시한 소리 없음") {
            if (labeled == 0) {
                Toast.makeText(context, "리포트의 '저장된 소리 모두 듣기'에서 코골이 맞음/아님을 표시해 주세요", Toast.LENGTH_LONG).show()
            } else {
                dialog = Dialog.EXPORT
            }
        }
        Section("앱")
        Item("광고 없이 쓰기", if (settings.adsRemoved) "구매함" else billing.price) { if (!settings.adsRemoved) paywall = true }
        Item("구매 복원", null) { vm.restore() }
        Item("측정 방식 안내", null) { dialog = Dialog.HOW }
        Item("개인정보 처리방침", null) { dialog = Dialog.PRIVACY }
        Item("문의", null) {
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_SUBJECT, "고요 문의 (버전 ${BuildConfig.VERSION_NAME})"),
                    "문의",
                ),
            )
        }
        // 개발용 빌드는 어느 커밋으로 만들었는지도 보여 줍니다
        Item("버전", if (BuildConfig.DEBUG) "${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_HASH})" else BuildConfig.VERSION_NAME, onClick = null)
        if (BuildConfig.DEBUG) Item("밤샘 시험 화면(개발용)", null, onClick = onOpenDebug)
        Spacer(Modifier.height(32.dp))
    }

    when (dialog) {
        Dialog.BED -> TimeDialog("취침 시간", settings.times.bed, { vm.setBed(it); dialog = Dialog.WAKE }, { dialog = null })
        Dialog.WAKE -> TimeDialog("기상 시간", settings.times.wake, { vm.setWake(it); dialog = null }, { dialog = null })
        Dialog.MODE -> ChoiceDialog(
            "측정 방식",
            listOf("정한 시간부터" to MeasureMode.SCHEDULED, "코골이가 들리면" to MeasureMode.ON_SNORE),
            settings.mode,
            { vm.setMode(it); dialog = null },
            { dialog = null },
        )
        Dialog.RETENTION -> ChoiceDialog(
            "소리 보관 기간",
            listOf("3일" to 3, "7일" to 7, "보관 안 함" to 0),
            settings.retentionDays,
            { vm.setRetention(it); dialog = null },
            { dialog = null },
        )
        Dialog.SENSITIVITY -> ChoiceDialog(
            "코골이 감도",
            listOf(
                "민감하게 · 작은 코골이도 잡아요" to Sensitivity.HIGH,
                "보통" to Sensitivity.NORMAL,
                "엄격하게 · 숨소리를 덜 잡아요" to Sensitivity.LOW,
            ),
            settings.sensitivity,
            { vm.setSensitivity(it); dialog = null },
            { dialog = null },
        )
        Dialog.REPEAT -> RepeatDialog(settings.repeatDays, { vm.setRepeat(it); dialog = null }, { dialog = null })
        Dialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = { TextButton({ vm.deleteAllRecordings(); dialog = null }) { Text("모두 지우기", color = GoyoColor.Accent) } },
            dismissButton = { TextButton({ dialog = null }) { Text("취소", color = GoyoColor.Text2) } },
            title = { Text("녹음을 모두 지울까요?", style = type.section, color = GoyoColor.Text) },
            text = { Text("저장된 코골이 소리를 모두 지워요. 점수와 기록은 남아요.", style = type.body, color = GoyoColor.Text2) },
            containerColor = GoyoColor.Surface,
        )
        Dialog.HOW -> InfoDialog(
            "측정 방식 안내",
            "폰 안에서 0.5초마다 소리를 듣고, 작은 소리는 먼저 거른 뒤 코골이 소리인지 가려요. " +
                "30초 안에 코골이가 세 번 이상 들리면 코골이로 기록해요.\n\n" +
                "말소리가 섞인 구간은 저장하지 않고, 소리는 서버나 광고로 보내지 않아요. " +
                "옆 사람의 코골이는 구분하기 어려워요.\n\n" +
                "점수는 코골이 시간과 세기로 계산하며 100에 가까울수록 조용한 밤이에요.",
        ) { dialog = null }
        Dialog.PRIVACY -> InfoDialog(
            "개인정보 처리방침",
            "고요는 계정과 서버가 없어요. 마이크 소리는 이 폰 안에서만 분석하고, 코골이 구간 소리만 앱 전용 폴더에 저장해요. " +
                "저장한 소리는 정한 보관 기간이 지나면 지워져요.\n\n" +
                "광고 SDK(Google AdMob)와 결제(Google Play)는 각 서비스의 정책에 따라 기기 정보를 수집할 수 있어요. 녹음과 점수는 전달하지 않아요.\n\n" +
                "점수·기록·설정은 휴대폰의 Google 백업에 함께 저장돼 폰을 바꿔도 이어져요. 소리는 백업하지 않아요.\n\n" +
                "'학습 데이터 보내기'를 직접 누른 경우에만, 코골이 맞음/아님을 표시한 소리와 라벨이 동의 후 고른 곳으로 보내져요. 앱이 알아서 보내지 않아요.\n\n" +
                "전체 방침 주소는 출시 전에 이곳에 연결합니다.",
        ) { dialog = null }
        Dialog.EXPORT -> AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = {
                TextButton({
                    dialog = null
                    vm.exportLabels { result ->
                        if (result == null) {
                            Toast.makeText(context, "보낼 소리가 없어요(보관 기간이 지나 지워졌을 수 있어요)", Toast.LENGTH_LONG).show()
                        } else {
                            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.logs", result.file)
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("application/zip")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .putExtra(Intent.EXTRA_SUBJECT, "고요 학습 데이터(코골이 ${result.snore}개 · 아님 ${result.notSnore}개)")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, "학습 데이터 보내기"))
                        }
                    }
                }) { Text("동의하고 보내기", color = GoyoColor.Accent) }
            },
            dismissButton = { TextButton({ dialog = null }) { Text("취소", color = GoyoColor.Text2) } },
            title = { Text("학습 데이터 보내기", style = type.section, color = GoyoColor.Text) },
            text = {
                Text(
                    "코골이 감지를 더 정확하게 만드는 데 써요. 들어가는 것:\n\n" +
                        "· 코골이 맞음/아님을 표시한 소리 ${labeled}개(한 개에 10초)\n" +
                        "· 표시한 라벨, 소리 크기, 감도 설정, 폰 모델\n\n" +
                        "날짜·시각·이름은 넣지 않고, 말소리가 섞인 소리는 애초에 저장하지 않아요. " +
                        "앱이 서버로 보내지 않고, 다음 화면에서 직접 고른 곳(메일 등)으로만 보내져요.",
                    style = type.body,
                    color = GoyoColor.Text2,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            containerColor = GoyoColor.Surface,
        )
        null -> Unit
    }

    if (paywall) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { paywall = false },
            sheetState = sheet,
            containerColor = GoyoColor.Accent,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { Box(Modifier.padding(top = 12.dp).width(36.dp).height(4.dp).clip(CircleShape).background(GoyoColor.Black.copy(alpha = 0.3f))) },
        ) {
            Paywall(
                price = billing.price,
                onBuy = { context.findActivity()?.let(vm::purchase) },
                onRestore = vm::restore,
            )
        }
        LaunchedEffect(settings.adsRemoved) { if (settings.adsRemoved) paywall = false }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(28.dp))
    Text(title, style = LocalGoyoType.current.label.copy(fontSize = LocalGoyoType.current.label.fontSize * 1.1f), color = GoyoColor.Accent)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Item(title: String, value: String?, onClick: (() -> Unit)?) {
    val type = LocalGoyoType.current
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = type.body.copy(fontSize = type.body.fontSize * 1.1f), color = GoyoColor.Text, modifier = Modifier.weight(1f))
            if (value != null) Text(value, style = type.body, color = GoyoColor.Text2)
        }
        Divider()
    }
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<Pair<String, T>>, selected: T, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    val type = LocalGoyoType.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("닫기", color = GoyoColor.Text2) } },
        title = { Text(title, style = type.section, color = GoyoColor.Text) },
        text = {
            Column {
                options.forEach { (label, value) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.RadioButton) { onPick(value) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.padding(end = 14.dp).border(2.dp, if (value == selected) GoyoColor.Accent else GoyoColor.Text2, CircleShape).padding(5.dp)) {
                            Box(Modifier.width(10.dp).height(10.dp).clip(CircleShape).background(if (value == selected) GoyoColor.Accent else GoyoColor.Surface))
                        }
                        Text(label, style = type.body, color = GoyoColor.Text)
                    }
                }
            }
        },
        containerColor = GoyoColor.Surface,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatDialog(initial: Set<DayOfWeek>, onSave: (Set<DayOfWeek>) -> Unit, onDismiss: () -> Unit) {
    val type = LocalGoyoType.current
    var days by remember { mutableStateOf(initial) }
    val order = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onSave(days) }) { Text("저장", color = GoyoColor.Accent) } },
        dismissButton = { TextButton(onDismiss) { Text("취소", color = GoyoColor.Text2) } },
        title = { Text("취침 알림 반복", style = type.section, color = GoyoColor.Text) },
        text = {
            Column {
                Text("고른 요일 밤에 취침 알림을 보내요", style = type.bodySmall, color = GoyoColor.Text2)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    order.forEach { d ->
                        val on = d in days
                        TagChip(Labels.dayShort(d), on, onClick = { days = if (on) days - d else days + d })
                    }
                }
            }
        },
        containerColor = GoyoColor.Surface,
    )
}

@Composable
private fun InfoDialog(title: String, body: String, onDismiss: () -> Unit) {
    val type = LocalGoyoType.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("확인", color = GoyoColor.Accent) } },
        title = { Text(title, style = type.section, color = GoyoColor.Text) },
        text = { Text(body, style = type.body, color = GoyoColor.Text2, modifier = Modifier.verticalScroll(rememberScrollState())) },
        containerColor = GoyoColor.Surface,
    )
}

/** 광고 제거 결제 시트(라벤더) */
@Composable
private fun Paywall(price: String, onBuy: () -> Unit, onRestore: () -> Unit) {
    val type = LocalGoyoType.current
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        Canvas(Modifier.matchParentSize()) {
            val d = 168.dp.toPx()
            drawHalftone(ArtShape.DISC, Rect(Offset(size.width - d * 0.72f, 10.dp.toPx()), Size(d, d)))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Text("광고 없이\n쓰기", style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.1f), color = GoyoColor.Black)
            Spacer(Modifier.height(20.dp))
            Text("한 번 결제로 계속 광고 없이 쓸 수 있어요.\n측정 기능은 똑같아요.", style = type.body.copy(fontWeight = FontWeight.Medium), color = GoyoColor.Black)
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(price, style = type.displayTitle.copy(fontSize = type.displayTitle.fontSize * 0.8f), color = GoyoColor.Black)
                Spacer(Modifier.width(12.dp))
                Text(
                    "한 번 결제",
                    style = type.label.copy(fontSize = type.label.fontSize * 1.1f),
                    color = GoyoColor.Black,
                    modifier = Modifier.border(1.5.dp, GoyoColor.Black, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton("구매하기", onBuy, container = GoyoColor.Black, content = GoyoColor.Text)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onRestore),
                contentAlignment = Alignment.Center,
            ) {
                Text("구매 복원", style = type.section.copy(textDecoration = TextDecoration.Underline), color = GoyoColor.Black)
            }
        }
    }
}
