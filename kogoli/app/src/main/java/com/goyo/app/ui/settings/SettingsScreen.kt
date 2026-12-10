package com.goyo.app.ui.settings

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.goyo.app.R
import android.content.Intent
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
        Text(stringResource(R.string.settings_title), style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.3f), color = GoyoColor.Text)
        Section(stringResource(R.string.settings_section_measure))
        Item(stringResource(R.string.settings_times), com.goyo.app.util.Formats.range(settings.times.bed, settings.times.wake)) { dialog = Dialog.BED }
        Item(stringResource(R.string.settings_mode), Labels.modeShort(context, settings.mode)) { dialog = Dialog.MODE }
        Item(stringResource(R.string.settings_repeat), Labels.repeat(context, settings.repeatDays)) { dialog = Dialog.REPEAT }
        Item(stringResource(R.string.settings_sensitivity), Labels.sensitivity(context, settings.sensitivity)) { dialog = Dialog.SENSITIVITY }
        Section(stringResource(R.string.settings_section_recording))
        Item(stringResource(R.string.settings_retention), if (settings.retentionDays == 0) stringResource(R.string.settings_retention_none) else pluralStringResource(R.plurals.days_count, settings.retentionDays, settings.retentionDays)) { dialog = Dialog.RETENTION }
        Section(stringResource(R.string.settings_section_improve))
        Item(stringResource(R.string.settings_export), if (labeled > 0) pluralStringResource(R.plurals.settings_export_marked, labeled, labeled) else stringResource(R.string.settings_export_none)) {
            if (labeled == 0) {
                Toast.makeText(context, R.string.settings_export_need_labels, Toast.LENGTH_LONG).show()
            } else {
                dialog = Dialog.EXPORT
            }
        }
        Section(stringResource(R.string.settings_section_app))
        Item(stringResource(R.string.settings_remove_ads), if (settings.adsRemoved) stringResource(R.string.settings_purchased) else billing.price.ifEmpty { stringResource(R.string.price_fallback) }) { if (!settings.adsRemoved) paywall = true }
        Item(stringResource(R.string.settings_restore), null) { vm.restore() }
        Item(stringResource(R.string.settings_how), null) { dialog = Dialog.HOW }
        Item(stringResource(R.string.settings_privacy), null) { dialog = Dialog.PRIVACY }
        // 개발용 빌드는 어느 커밋으로 만들었는지도 보여 줍니다
        // 지우는 메뉴는 회색으로 맨 아래(버전 위)에
        Item(stringResource(R.string.settings_delete_all), null, danger = true) { dialog = Dialog.DELETE }
        Item(stringResource(R.string.settings_version), if (BuildConfig.DEBUG) "${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_HASH})" else BuildConfig.VERSION_NAME, onClick = null)
        if (BuildConfig.DEBUG) Item(stringResource(R.string.settings_debug), null, onClick = onOpenDebug)
        Spacer(Modifier.height(32.dp))
    }

    when (dialog) {
        Dialog.BED -> TimeDialog(stringResource(R.string.settings_bed_time), settings.times.bed, { vm.setBed(it); dialog = Dialog.WAKE }, { dialog = null })
        Dialog.WAKE -> TimeDialog(stringResource(R.string.settings_wake_time), settings.times.wake, { vm.setWake(it); dialog = null }, { dialog = null })
        Dialog.MODE -> ChoiceDialog(
            stringResource(R.string.settings_mode),
            listOf(stringResource(R.string.mode_scheduled) to MeasureMode.SCHEDULED, stringResource(R.string.mode_on_snore) to MeasureMode.ON_SNORE),
            settings.mode,
            { vm.setMode(it); dialog = null },
            { dialog = null },
        )
        Dialog.RETENTION -> ChoiceDialog(
            stringResource(R.string.settings_retention),
            listOf(pluralStringResource(R.plurals.days_count, 3, 3) to 3, pluralStringResource(R.plurals.days_count, 7, 7) to 7, stringResource(R.string.settings_retention_none) to 0),
            settings.retentionDays,
            { vm.setRetention(it); dialog = null },
            { dialog = null },
        )
        Dialog.SENSITIVITY -> ChoiceDialog(
            stringResource(R.string.settings_sensitivity),
            listOf(
                stringResource(R.string.settings_sens_high) to Sensitivity.HIGH,
                stringResource(R.string.sensitivity_normal) to Sensitivity.NORMAL,
                stringResource(R.string.settings_sens_low) to Sensitivity.LOW,
            ),
            settings.sensitivity,
            { vm.setSensitivity(it); dialog = null },
            { dialog = null },
        )
        Dialog.REPEAT -> RepeatDialog(settings.repeatDays, { vm.setRepeat(it); dialog = null }, { dialog = null })
        Dialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = { TextButton({ vm.deleteAllRecordings(); dialog = null }) { Text(stringResource(R.string.settings_delete_confirm), color = GoyoColor.Text2) } },
            dismissButton = { TextButton({ dialog = null }) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Accent) } },
            title = { Text(stringResource(R.string.settings_delete_title), style = type.section, color = GoyoColor.Text) },
            text = { Text(stringResource(R.string.settings_delete_text), style = type.body, color = GoyoColor.Text2) },
            containerColor = GoyoColor.Surface,
        )
        Dialog.HOW -> InfoDialog(
            stringResource(R.string.settings_how),
            stringResource(R.string.settings_how_text),
        ) { dialog = null }
        Dialog.PRIVACY -> InfoDialog(
            stringResource(R.string.settings_privacy),
            stringResource(R.string.settings_privacy_text),
        ) { dialog = null }
        Dialog.EXPORT -> AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = {
                TextButton({
                    dialog = null
                    vm.exportLabels { result ->
                        if (result == null) {
                            Toast.makeText(context, R.string.settings_export_empty, Toast.LENGTH_LONG).show()
                        } else {
                            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.logs", result.file)
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("application/zip")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.settings_export_subject, result.snore, result.notSnore))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, context.getString(R.string.settings_export)))
                        }
                    }
                }) { Text(stringResource(R.string.settings_export_agree), color = GoyoColor.Accent) }
            },
            dismissButton = { TextButton({ dialog = null }) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Text2) } },
            title = { Text(stringResource(R.string.settings_export), style = type.section, color = GoyoColor.Text) },
            text = {
                Text(
                    stringResource(R.string.settings_export_text, labeled),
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
        com.goyo.app.ui.components.PaywallSheet(
            price = billing.price.ifEmpty { stringResource(R.string.price_fallback) },
            onBuy = { context.findActivity()?.let(vm::purchase) },
            onRestore = vm::restore,
            onDismiss = { paywall = false },
        )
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
private fun Item(title: String, value: String?, danger: Boolean = false, onClick: (() -> Unit)?) {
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
            Text(title, style = type.body.copy(fontSize = type.body.fontSize * 1.1f), color = if (danger) GoyoColor.Text2 else GoyoColor.Text, modifier = Modifier.weight(1f))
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
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.common_close), color = GoyoColor.Text2) } },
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
        confirmButton = { TextButton({ onSave(days) }) { Text(stringResource(R.string.common_save), color = GoyoColor.Accent) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Text2) } },
        title = { Text(stringResource(R.string.settings_repeat_title), style = type.section, color = GoyoColor.Text) },
        text = {
            Column {
                Text(stringResource(R.string.settings_repeat_hint), style = type.bodySmall, color = GoyoColor.Text2)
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
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.common_ok), color = GoyoColor.Accent) } },
        title = { Text(title, style = type.section, color = GoyoColor.Text) },
        text = { Text(body, style = type.body, color = GoyoColor.Text2, modifier = Modifier.verticalScroll(rememberScrollState())) },
        containerColor = GoyoColor.Surface,
    )
}

