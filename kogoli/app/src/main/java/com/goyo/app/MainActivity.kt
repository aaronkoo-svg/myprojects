package com.goyo.app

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
import java.time.LocalTime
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
        // 밤(21시~6시)에는 화면 밝기를 낮춥니다(PRD 10장). 측정 화면은 따로 더 어둡게 합니다.
        val h = LocalTime.now().hour
        val lp = window.attributes
        lp.screenBrightness = if (h >= 21 || h < 6) 0.25f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    private fun parse(intent: Intent?): LaunchAction? = when (intent?.action) {
        ACTION_START_TONIGHT -> LaunchAction.StartTonight
        ACTION_RESTART -> LaunchAction.Restart(
            intent.getLongExtra(EXTRA_SESSION_ID, 0),
            intent.getLongExtra(EXTRA_BED_AT, 0),
            intent.getLongExtra(EXTRA_WAKE_AT, 0),
            intent.getStringExtra(EXTRA_MODE) ?: MeasureMode.SCHEDULED.name,
        )
        ACTION_OPEN_REPORT -> intent.getLongExtra(EXTRA_SESSION_ID, 0).takeIf { it != 0L }?.let { LaunchAction.OpenReport(it) }
        ACTION_OPEN_MEASURE -> LaunchAction.OpenMeasure
        ACTION_OPEN_HOME -> LaunchAction.OpenHome
        else -> null
    }

    // ---- RootHost ----

    override suspend fun onboardingDone(): Boolean = settings.current().onboardingDone

    override suspend fun startTonight(): Boolean = controller.startTonight()

    override fun resume(action: LaunchAction.Restart): Boolean = controller.resume(
        action.sessionId,
        action.bedAt,
        action.wakeAt,
        runCatching { MeasureMode.valueOf(action.mode) }.getOrDefault(MeasureMode.SCHEDULED),
    )

    override fun maybeShowAd(measuringVisible: Boolean, onDone: () -> Unit) = ads.maybeShow(this, measuringVisible, onDone)

    companion object {
        const val ACTION_START_TONIGHT = "com.goyo.app.action.START_TONIGHT"
        const val ACTION_RESTART = "com.goyo.app.action.RESTART"
        const val ACTION_OPEN_REPORT = "com.goyo.app.action.OPEN_REPORT"
        const val ACTION_OPEN_MEASURE = "com.goyo.app.action.OPEN_MEASURE"
        const val ACTION_OPEN_HOME = "com.goyo.app.action.OPEN_HOME"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_BED_AT = "bed_at"
        const val EXTRA_WAKE_AT = "wake_at"
        const val EXTRA_MODE = "mode"
    }
}
