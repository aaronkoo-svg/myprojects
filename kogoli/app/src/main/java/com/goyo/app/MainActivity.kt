package com.goyo.app

import com.goyo.app.service.isRunning
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.goyo.app.ads.AdsManager
import com.goyo.app.ads.BillingManager
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.SettingsRepository
import com.goyo.app.service.MeasureStatusHolder
import com.goyo.app.service.NightController
import com.goyo.app.ui.GoyoRoot
import com.goyo.app.ui.LaunchAction
import com.goyo.app.ui.RootHost
import com.goyo.app.ui.player.ClipPlayer
import com.goyo.app.ui.theme.GoyoTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity(), RootHost {

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var controller: NightController
    @Inject lateinit var ads: AdsManager
    @Inject lateinit var billing: BillingManager
    @Inject lateinit var player: ClipPlayer
    @Inject lateinit var statusHolder: MeasureStatusHolder

    private var action by mutableStateOf<LaunchAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) action = parse(intent)
        lifecycleScope.launch {
            settings.incrementLaunchCount()
            if (!settings.current().adsRemoved) ads.init()
        }
        billing.connect()
        setContent {
            val playerState by player.state.collectAsStateWithLifecycle()
            GoyoTheme {
                GoyoRoot(
                    host = this,
                    action = action,
                    onActionHandled = { action = null },
                    player = playerState,
                    onPlayerToggle = { player.togglePause() },
                    onPlayerPrevious = { player.previous() },
                    onPlayerNext = { player.next() },
                    onPlayerClose = { player.stop() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        action = parse(intent)
    }

    override fun onResume() {
        super.onResume()
        com.goyo.app.util.Formats.use24h = android.text.format.DateFormat.is24HourFormat(this)
        // 앱 화면 밝기는 폰 설정 그대로(밤에 앱 전체를 어둡게 하면 고장처럼 보임). 측정 화면만 10초 뒤 어둡게 합니다.
        val lp = window.attributes
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    private fun parse(intent: Intent?): LaunchAction? = when (intent?.action) {
        // 취침 알림: 바로 켜지 않고 홈으로([측정 시작]을 누르면 광고 뒤 측정)
        ACTION_START_TONIGHT -> LaunchAction.OpenHome
        ACTION_RESTART -> LaunchAction.Restart(
            intent.getLongExtra(EXTRA_SESSION_ID, 0),
            intent.getLongExtra(EXTRA_BED_AT, 0),
            intent.getLongExtra(EXTRA_WAKE_AT, 0),
            intent.getStringExtra(EXTRA_MODE) ?: MeasureMode.SCHEDULED.name,
        )
        ACTION_OPEN_REPORT -> intent.getLongExtra(EXTRA_SESSION_ID, 0).takeIf { it != 0L }?.let { LaunchAction.OpenReport(it) }
        ACTION_OPEN_MEASURE -> LaunchAction.OpenMeasure
        ACTION_OPEN_HOME -> LaunchAction.OpenHome
        ACTION_CONFIRM_STOP -> LaunchAction.ConfirmStop
        else -> null
    }

    // ---- RootHost ----

    override suspend fun onboardingDone(): Boolean = settings.current().onboardingDone


    override suspend fun canShowExitAd(): Boolean =
        com.goyo.app.ads.AdPolicy.canShowNative(settings.current().adsRemoved, java.time.LocalTime.now().hour)

    override fun loadExitAd(onLoaded: (com.google.android.gms.ads.nativead.NativeAd) -> Unit) = ads.loadNative(onLoaded)

    override fun stopMeasuring() = controller.stop()

    override fun measuringNow(): Boolean = statusHolder.status.value.phase.isRunning

    override fun resume(action: LaunchAction.Restart): Boolean = controller.resume(
        action.sessionId,
        action.bedAt,
        action.wakeAt,
        runCatching { MeasureMode.valueOf(action.mode) }.getOrDefault(MeasureMode.SCHEDULED),
    )

    companion object {
        const val ACTION_START_TONIGHT = "com.goyo.app.action.START_TONIGHT"
        const val ACTION_RESTART = "com.goyo.app.action.RESTART"
        const val ACTION_CONFIRM_STOP = "com.goyo.app.action.CONFIRM_STOP"
        const val ACTION_OPEN_REPORT = "com.goyo.app.action.OPEN_REPORT"
        const val ACTION_OPEN_MEASURE = "com.goyo.app.action.OPEN_MEASURE"
        const val ACTION_OPEN_HOME = "com.goyo.app.action.OPEN_HOME"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_BED_AT = "bed_at"
        const val EXTRA_WAKE_AT = "wake_at"
        const val EXTRA_MODE = "mode"
    }
}
