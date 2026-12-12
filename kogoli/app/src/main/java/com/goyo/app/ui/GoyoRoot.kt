package com.goyo.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.goyo.app.debug.NightDebugScreen
import com.goyo.app.ui.components.ArtShape
import com.goyo.app.ui.components.BottomTabs
import com.goyo.app.ui.components.GoyoIcon
import com.goyo.app.ui.components.IconButton
import com.goyo.app.ui.components.Tab
import com.goyo.app.ui.components.drawHalftone
import com.goyo.app.ui.history.HistoryScreen
import com.goyo.app.ui.home.HomeScreen
import com.goyo.app.ui.measure.MeasureScreen
import com.goyo.app.ui.onboarding.OnboardingScreen
import com.goyo.app.ui.onboarding.SetupScreen
import com.goyo.app.ui.onboarding.SplashScreen
import com.goyo.app.ui.player.PlayerState
import com.goyo.app.ui.report.ReportScreen
import com.goyo.app.ui.settings.SettingsScreen
import com.goyo.app.ui.soundcheck.SoundCheckScreen
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import kotlinx.coroutines.delay

/** 알림·시스템에서 들어온 요청 */
sealed interface LaunchAction {
    /** 알림의 [멈추기]: 바로 멈추지 않고 앱에서 한 번 묻기(잠결에 잘못 누르지 않게) */
    data object ConfirmStop : LaunchAction
    data class Restart(val sessionId: Long, val bedAt: Long, val wakeAt: Long, val mode: String) : LaunchAction
    data class OpenReport(val sessionId: Long) : LaunchAction
    data object OpenMeasure : LaunchAction
    data object OpenHome : LaunchAction
}

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val TONIGHT = "tonight"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val SETUP = "setup"
    const val MEASURE = "measure"
    const val REPORT = "report/{id}"
    const val DEBUG = "debug"
    const val SOUND_CHECK = "soundcheck"
    const val SOUNDS = "report/{id}/sounds"
    fun sounds(id: Long) = "report/$id/sounds"
    fun report(id: Long) = "report/$id"
}

/** 루트가 활동(Activity)에 부탁하는 일 */
interface RootHost {
    suspend fun onboardingDone(): Boolean
    fun resume(action: LaunchAction.Restart): Boolean
    /** 종료 확인 창 광고: 광고 제거를 안 샀고 낮일 때만(밤에는 [측정 시작] 말고 광고 없음) */
    suspend fun canShowExitAd(): Boolean
    fun loadExitAd(onLoaded: (com.google.android.gms.ads.nativead.NativeAd) -> Unit)
    /** 지금 측정이 켜져 있는지(종료 창 안내) */
    fun measuringNow(): Boolean
    fun stopMeasuring()
}

@Composable
fun GoyoRoot(
    host: RootHost,
    action: LaunchAction?,
    onActionHandled: () -> Unit,
    player: PlayerState,
    onPlayerToggle: () -> Unit,
    onPlayerPrevious: () -> Unit,
    onPlayerNext: () -> Unit,
    onPlayerClose: () -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var ready by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    if (confirmStop) {
        val type = com.goyo.app.ui.theme.LocalGoyoType.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmStop = false },
            confirmButton = {
                androidx.compose.material3.TextButton({ confirmStop = false; host.stopMeasuring() }) {
                    Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.notif_action_stop), color = com.goyo.app.ui.theme.GoyoColor.Text2)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton({ confirmStop = false }) {
                    Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.stop_short_keep), color = com.goyo.app.ui.theme.GoyoColor.Accent)
                }
            },
            title = { Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.stop_confirm_title), style = type.section, color = com.goyo.app.ui.theme.GoyoColor.Text) },
            text = { Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.stop_confirm_text), style = type.body, color = com.goyo.app.ui.theme.GoyoColor.Text2) },
            containerColor = com.goyo.app.ui.theme.GoyoColor.Surface,
        )
    }
    // 홈에서 뒤로: 바로 닫지 않고 "앱을 종료할까요?"(광고 카드 하나)
    androidx.activity.compose.BackHandler(enabled = ready && route == Routes.TONIGHT) { confirmExit = true }
    if (confirmExit) ExitDialog(host, onDismiss = { confirmExit = false })

    // 스플래시 → 온보딩 또는 홈
    LaunchedEffect(Unit) {
        delay(1_200)
        val done = host.onboardingDone()
        nav.navigate(if (done) Routes.TONIGHT else Routes.ONBOARDING) { popUpTo(Routes.SPLASH) { inclusive = true } }
        ready = true
    }

    // 알림에서 들어온 요청
    LaunchedEffect(action, ready) {
        val a = action ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        if (!host.onboardingDone()) {
            onActionHandled()
            return@LaunchedEffect
        }
        when (a) {
            is LaunchAction.Restart -> if (host.resume(a)) nav.navigateSingle(Routes.MEASURE)
            is LaunchAction.OpenReport -> nav.navigateSingle(Routes.report(a.sessionId))
            LaunchAction.OpenMeasure -> nav.navigateSingle(Routes.MEASURE)
            LaunchAction.ConfirmStop -> if (host.measuringNow()) {
                nav.navigateSingle(Routes.MEASURE)
                confirmStop = true
            }
            LaunchAction.OpenHome -> nav.goHome()
        }
        onActionHandled()
    }

    val tab = when {
        route == Routes.TONIGHT -> Tab.TONIGHT
        route == Routes.HISTORY -> Tab.HISTORY
        route == Routes.SETTINGS -> Tab.SETTINGS
        route == Routes.REPORT || route == Routes.SOUNDS -> Tab.TONIGHT
        else -> null
    }
    val showTabs = route in setOf(Routes.TONIGHT, Routes.HISTORY, Routes.SETTINGS, Routes.REPORT, Routes.SOUNDS)

    Scaffold(
        containerColor = GoyoColor.Black,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showTabs) {
                Column {
                    if (player.active) MiniPlayer(player, onPlayerToggle, onPlayerPrevious, onPlayerNext, onPlayerClose)
                    BottomTabs(if (route == Routes.REPORT || route == Routes.SOUNDS) null else tab) { t ->
                        // 오늘 밤 탭은 늘 오늘 밤 첫 화면으로(어젯밤 리포트를 보던 중이어도)
                        if (t == Tab.TONIGHT) nav.goHome() else nav.navigateTab(
                            when (t) {
                                Tab.TONIGHT -> Routes.TONIGHT
                                Tab.HISTORY -> Routes.HISTORY
                                Tab.SETTINGS -> Routes.SETTINGS
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.SPLASH,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(200)) },
        ) {
            composable(Routes.SPLASH, enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None }) { SplashScreen() }
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onDone = { nav.navigate(Routes.TONIGHT) { popUpTo(Routes.ONBOARDING) { inclusive = true } } })
            }
            composable(Routes.TONIGHT) {
                HomeScreen(
                    onOpenMeasure = { nav.navigateSingle(Routes.MEASURE) },
                    onOpenReport = { nav.navigateSingle(Routes.report(it)) },
                    onChangeSetup = { nav.navigateSingle(Routes.SETUP) },
                    onSoundCheck = { nav.navigateSingle(Routes.SOUND_CHECK) },
                )
            }
            composable(Routes.HISTORY) { HistoryScreen(onOpenReport = { nav.navigateSingle(Routes.report(it)) }) }
            composable(Routes.SETTINGS) { SettingsScreen(onOpenDebug = { nav.navigateSingle(Routes.DEBUG) }) }
            composable(Routes.SETUP) { SetupScreen(onDone = { nav.popBackStack() }) }
            composable(Routes.MEASURE) {
                MeasureScreen(onBack = { nav.goHome() }, onFinished = { id ->
                    if (id != null) {
                        nav.navigate(Routes.report(id)) { popUpTo(Routes.TONIGHT) }
                    } else {
                        nav.goHome()
                    }
                })
            }
            composable(Routes.REPORT, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                ReportScreen(
                    onBack = { if (!nav.popBackStack()) nav.goHome() },
                    onOpenSounds = { nav.navigateSingle(Routes.sounds(it)) },
                )
            }
            composable(Routes.DEBUG) { NightDebugScreen() }
            composable(Routes.SOUNDS, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                com.goyo.app.ui.report.SoundsScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.SOUND_CHECK) { SoundCheckScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

private fun NavHostController.navigateSingle(route: String) = navigate(route) { launchSingleTop = true }

/**
 * 측정이 끝나거나 화면을 닫고 홈으로 돌아갈 때. 홈이 스택에 있으면 그 위를 모두 걷어 냅니다.
 */
internal fun NavHostController.goHome() {
    if (!popBackStack(Routes.TONIGHT, inclusive = false)) {
        navigate(Routes.TONIGHT) { launchSingleTop = true }
    }
}

/** 탭을 누르면 늘 그 탭의 첫 화면으로(기록에서 상세 리포트를 보던 중이어도 기록 목록으로) */
internal fun NavHostController.navigateTab(route: String) {
    if (currentDestination?.route == route) return
    if (!popBackStack(route, inclusive = false)) {
        navigate(route) {
            popUpTo(Routes.TONIGHT)
            launchSingleTop = true
        }
    }
}

/** 재생 중 미니 플레이어(라벤더). 하단 탭 위. 이전·다음으로 그 밤의 소리를 시각 순으로 오갑니다 */
@Composable
fun MiniPlayer(state: PlayerState, onToggle: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    val type = LocalGoyoType.current
    Box(Modifier.fillMaxWidth().background(GoyoColor.Black).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GoyoColor.Accent)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(GoyoColor.Black)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val d = size.width * 0.6f
                        drawHalftone(ArtShape.DISC, Rect(Offset((size.width - d) / 2, (size.height - d) / 2), Size(d, d)))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.title, style = type.section, color = GoyoColor.Black, maxLines = 1)
                    Text(
                        if (state.count > 0) {
                            androidx.compose.ui.res.stringResource(com.goyo.app.R.string.player_position, state.index + 1, state.count) +
                                (state.clip?.let { " · " + com.goyo.app.ui.Labels.clipLengthText(androidx.compose.ui.platform.LocalContext.current, it.durationMs) } ?: "")
                        } else "",
                        style = type.caption, color = GoyoColor.Black, maxLines = 1)
                }
                val dim = GoyoColor.Black.copy(alpha = 0.3f)
                IconButton(
                    GoyoIcon.PREV, androidx.compose.ui.res.stringResource(com.goyo.app.R.string.player_prev), if (state.hasPrevious) GoyoColor.Black else dim,
                    { if (state.hasPrevious) onPrevious() }, iconSize = 18.dp,
                )
                IconButton(if (state.playing) GoyoIcon.PAUSE else GoyoIcon.PLAY, androidx.compose.ui.res.stringResource(if (state.playing) com.goyo.app.R.string.pause else com.goyo.app.R.string.player_play), GoyoColor.Black, onToggle, iconSize = 20.dp)
                IconButton(
                    GoyoIcon.NEXT, androidx.compose.ui.res.stringResource(com.goyo.app.R.string.player_next), if (state.hasNext) GoyoColor.Black else dim,
                    { if (state.hasNext) onNext() }, iconSize = 18.dp,
                )
                IconButton(GoyoIcon.CLOSE, androidx.compose.ui.res.stringResource(com.goyo.app.R.string.player_close), GoyoColor.Black, onClose, iconSize = 16.dp)
            }
            val frac = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(3.dp).background(GoyoColor.Black))
        }
    }
}

/** 홈에서 뒤로 눌렀을 때 종료 확인. 낮이고 광고 제거를 안 샀으면 광고 카드 하나 */
@Composable
private fun ExitDialog(host: RootHost, onDismiss: () -> Unit) {
    val type = com.goyo.app.ui.theme.LocalGoyoType.current
    val activity = androidx.activity.compose.LocalActivity.current
    var showAd by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { showAd = host.canShowExitAd() }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton({ onDismiss(); activity?.finish() }) {
                Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.exit_ok), color = com.goyo.app.ui.theme.GoyoColor.Accent)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onDismiss) {
                Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.common_cancel), color = com.goyo.app.ui.theme.GoyoColor.Text2)
            }
        },
        title = { Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.exit_title), style = type.section, color = com.goyo.app.ui.theme.GoyoColor.Text) },
        text = {
            androidx.compose.foundation.layout.Column {
                if (host.measuringNow()) {
                    Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.exit_measuring), style = type.body, color = com.goyo.app.ui.theme.GoyoColor.Text2)
                }
                if (showAd) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                    com.goyo.app.ui.report.NativeAdCard(host::loadExitAd)
                }
            }
        },
        containerColor = com.goyo.app.ui.theme.GoyoColor.Surface,
    )
}
