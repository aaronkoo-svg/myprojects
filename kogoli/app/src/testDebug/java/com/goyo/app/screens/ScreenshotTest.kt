package com.goyo.app.screens

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.github.takahirom.roborazzi.captureRoboImage
import com.goyo.app.HiltTestActivity
import com.goyo.app.data.ClipEntity
import com.goyo.app.data.EndReason
import com.goyo.app.data.InterruptionCause
import com.goyo.app.data.InterruptionEntity
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.NightRepository
import com.goyo.app.data.NightTagEntity
import com.goyo.app.data.SessionDao
import com.goyo.app.data.SessionEntity
import com.goyo.app.data.SettingsRepository
import com.goyo.app.data.SnoreEventEntity
import com.goyo.app.service.LevelBar
import com.goyo.app.service.MeasurePhase
import com.goyo.app.service.MeasureStatus
import com.goyo.app.service.MeasureStatusHolder
import com.goyo.app.ui.history.HistoryScreen
import com.goyo.app.ui.home.HomeScreen
import com.goyo.app.ui.measure.MeasureScreen
import com.goyo.app.ui.onboarding.OnboardingScreen
import com.goyo.app.ui.onboarding.SetupScreen
import com.goyo.app.ui.onboarding.SplashScreen
import com.goyo.app.ui.report.ReportScreen
import com.goyo.app.ui.settings.SettingsScreen
import com.goyo.app.ui.theme.GoyoTheme
import com.goyo.detector.Intensity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlin.random.Random

/**
 * 시안과 나란히 비교할 화면 스냅샷. 결과: app/build/screenshots 폴더의 PNG (390dp 너비, 2배 = 780px, 시안과 같은 크기)
 * 실행: ./gradlew :app:testDebugUnitTest --tests '*ScreenshotTest*'
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, sdk = [35], qualifiers = "ko-w390dp-h844dp-xhdpi")
class ScreenshotTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var dao: SessionDao
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var repository: NightRepository
    @Inject lateinit var status: MeasureStatusHolder

    private val zone = ZoneId.systemDefault()
    private val out = "build/screenshots"
    private var lastNightId = 0L
    private var interruptedId = 0L

    @Before
    fun setUp() {
        hilt.inject()
    }

    private fun seed(nights: Int = 30) = runBlocking {
        settings.setOnboardingDone()
        val today = LocalDate.now(zone)
        val rnd = Random(4)
        for (back in nights downTo 1) {
            val date = today.minusDays(back.toLong())
            val start = date.atTime(LocalTime.of(23, 41)).atZone(zone).toInstant().toEpochMilli()
            val end = start + 437 * 60_000L
            val id = dao.insert(
                SessionEntity(
                    startedAt = start, bedAt = start, wakeAt = end, mode = MeasureMode.SCHEDULED,
                    measureStartedAt = start, endedAt = end, endReason = EndReason.WAKE_TIME, lastHeartbeatAt = end,
                ),
            )
            // 마지막 밤은 PRD 예시(약 10·중 20·강 8분 → 72점), 나머지는 무작위
            val (low, mid, high) = if (back == 1) Triple(10, 20, 8) else Triple(rnd.nextInt(4, 20), rnd.nextInt(5, 25), rnd.nextInt(0, 10))
            var minute = 40
            fun add(count: Int, intensity: Intensity, peak: Float) {
                repeat(count) {
                    minute += if (it % 6 == 0) rnd.nextInt(8, 30) else 1
                    val t = start + (minute % 430) * 60_000L + 5_000
                    runBlocking { dao.insertEvent(SnoreEventEntity(sessionId = id, startAt = t, endAt = t + 1_500, intensity = intensity, peakDb = peak + rnd.nextFloat(), backgroundDb = -60f)) }
                }
            }
            add(low, Intensity.LOW, -52f)
            add(mid, Intensity.MID, -42f)
            add(high, Intensity.HIGH, -30f)
            if (back % 4 == 0 || back == 1) dao.addTag(NightTagEntity(id, "술 마심"))
            if (back == 1) {
                lastNightId = id
                dao.addTag(NightTagEntity(id, "코막힘"))
                listOf(-20f, -24f, -27f).forEachIndexed { i, db ->
                    val t = start + (200 + i * 70) * 60_000L
                    val ev = dao.insertEvent(SnoreEventEntity(sessionId = id, startAt = t, endAt = t + 1_500, intensity = if (i == 0) Intensity.HIGH else Intensity.MID, peakDb = db, backgroundDb = -60f, clipStatus = com.goyo.app.data.ClipStatus.SAVED))
                    val f = File(repository.clipsDir, "clip-$id-$i.m4a").apply { writeText("x") }
                    dao.insertClip(ClipEntity(sessionId = id, eventId = ev, startAt = t - 3_000, durationMs = 10_000, fileName = f.name, intensity = if (i == 0) Intensity.HIGH else Intensity.MID, peakDb = db, createdAt = end))
                }
            }
            if (back == 3) {
                interruptedId = id
                val a = date.plusDays(1).atTime(2, 10).atZone(zone).toInstant().toEpochMilli()
                dao.insertInterruption(InterruptionEntity(sessionId = id, startAt = a, endAt = a + 30 * 60_000L, cause = InterruptionCause.PROCESS_DEATH))
            }
        }
    }

    private fun shoot(name: String, waitForText: String? = null, content: @Composable () -> Unit) {
        if (waitForText == null) compose.mainClock.autoAdvance = false
        compose.setContent { GoyoTheme { content() } }
        if (waitForText != null) {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(waitForText, substring = true).fetchSemanticsNodes().isNotEmpty() }
        } else {
            compose.mainClock.advanceTimeBy(1_500)
        }
        compose.onRoot().captureRoboImage("$out/$name.png")
    }

    @Test fun splash() = shoot("00-splash") { SplashScreen() }

    @Test fun intro() = shoot("01a-intro", waitForText = "하룻밤을") { OnboardingScreen(onDone = {}) }

    @Test fun setup() = shoot("01c-time-setup", waitForText = "언제 측정할까요") { SetupScreen(onDone = {}) }

    @Test fun homeFirstDay() {
        runBlocking { settings.setOnboardingDone() }
        shoot("02a-home-first-day", waitForText = "처음이라면") { HomeScreen({}, {}, {}) }
    }

    @Test fun home() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        seed()
        shoot("02-home", waitForText = "이번 주") { HomeScreen({}, {}, {}) }
    }

    @Test fun homeNoReminderTonight() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        seed()
        runBlocking {
            val bed = settings.settings.first().times.bed
            val all = java.time.DayOfWeek.entries.toSet()
            val tonight = com.goyo.app.service.BedtimeScheduler.nextBedtime(java.time.ZonedDateTime.now(), bed, all)!!.dayOfWeek
            settings.setRepeatDays(all - tonight)
        }
        shoot("02b-home-no-reminder", waitForText = "이번 주") { HomeScreen({}, {}, {}) }
    }

    /** 숨 쉬는 효과(바깥 점 밝기): 10초(들숨 4·날숨 6) 한 번을 0.4초 간격 프레임으로 */
    @Test fun breathFrames() {
        compose.mainClock.autoAdvance = false
        val frameState = androidx.compose.runtime.mutableIntStateOf(0)
        val whichState = androidx.compose.runtime.mutableStateOf(com.goyo.app.ui.measure.BreathStyle.RING)
        compose.setContent {
            GoyoTheme {
                val t = frameState.intValue * 0.4f
                val b = if (t < 3.2f) (1 - kotlin.math.cos(Math.PI * t / 3.2)).toFloat() / 2 else (1 + kotlin.math.cos(Math.PI * (t - 3.2) / 4.8)).toFloat() / 2
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(320.dp).background(com.goyo.app.ui.theme.GoyoColor.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    com.goyo.app.ui.measure.ClockRing("23:48", second = (12 + t.toInt()) % 60, caption = "기상 07:00", measuring = true, breathStyle = whichState.value, breath = { b })
                }
            }
        }
        for (style in listOf(com.goyo.app.ui.measure.BreathStyle.RING)) {
            whichState.value = style
            for (f in 0 until 20) {
                frameState.intValue = f
                compose.mainClock.advanceTimeBy(100)
                compose.onRoot().captureRoboImage("$out/breath/${style.name.lowercase()}-%02d.png".format(f))
            }
        }
    }

    @Test fun measuring() {
        val now = System.currentTimeMillis()
        status.set(
            MeasureStatus(
                phase = MeasurePhase.SNORING, sessionId = 1, bedAt = now - 72 * 60_000, wakeAt = now + 6 * 3_600_000,
                measureStartedAt = now - 72 * 60_000, snoreCount = 4, snoreMinutes = 3, backgroundDb = -62f,
                levels = List(32) { i -> LevelBar(if (i in 8..12 || i in 22..26) 0.5f + (i % 3) * 0.2f else 0.08f, i in 8..12 || i in 22..26) },
            ),
        )
        shoot("03-measuring") { MeasureScreen(onFinished = {}) }
    }

    @Test fun standby() {
        val now = System.currentTimeMillis()
        status.set(MeasureStatus(phase = MeasurePhase.STANDBY, bedAt = now + 32 * 60_000, wakeAt = now + 8 * 3_600_000, backgroundDb = -63f))
        shoot("03a-standby") { MeasureScreen(onFinished = {}) }
    }

    @Test
    @Config(qualifiers = "ko-w390dp-h1420dp-xhdpi")
    fun report() {
        seed()
        shoot("05-report", waitForText = "조용함 점수") { ReportFor(lastNightId) }
    }

    @Test
    fun reportInterrupted() {
        seed()
        shoot("05a-report-interrupted", waitForText = "끊겼어요") { ReportFor(interruptedId) }
    }

    @Test fun historyFew() {
        seed(nights = 4)
        shoot("06b-history-few", waitForText = "평균") { HistoryScreen(onOpenReport = {}) }
    }

    @Test fun history() {
        seed()
        shoot("06-history", waitForText = "평균") { HistoryScreen(onOpenReport = {}) }
    }

    @Test fun settings() {
        runBlocking { settings.setOnboardingDone() }
        shoot("07-settings", waitForText = "코골이 감도") { SettingsScreen(onOpenDebug = {}) }
    }

    // ---- 영어(미국처럼 12시간제) ----
    private fun english(block: () -> Unit) {
        com.goyo.app.util.Formats.use24h = false
        try { block() } finally { com.goyo.app.util.Formats.use24h = true }
    }

    @Test @Config(qualifiers = "en-w390dp-h844dp-xhdpi")
    fun enSplash() = english { shoot("en-00-splash") { SplashScreen() } }

    @Test @Config(qualifiers = "en-w390dp-h844dp-xhdpi")
    fun enIntro() = english { shoot("en-01a-intro", waitForText = "one page") { OnboardingScreen(onDone = {}) } }

    @Test @Config(qualifiers = "en-w390dp-h844dp-xhdpi")
    fun enSetup() = english { shoot("en-01c-time-setup", waitForText = "When should") { SetupScreen(onDone = {}) } }

    @Test @Config(qualifiers = "en-w390dp-h844dp-xhdpi")
    fun enHome() = english {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        seed()
        shoot("en-02-home", waitForText = "This week") { HomeScreen({}, {}, {}) }
    }

    @Test @Config(qualifiers = "en-w390dp-h844dp-xhdpi")
    fun enMeasuring() = english {
        val now = System.currentTimeMillis()
        status.set(
            MeasureStatus(
                phase = MeasurePhase.SNORING, sessionId = 1, bedAt = now - 72 * 60_000, wakeAt = now + 6 * 3_600_000,
                measureStartedAt = now - 72 * 60_000, snoreCount = 4, snoreMinutes = 3, backgroundDb = -62f,
                levels = List(32) { i -> LevelBar(if (i in 8..12 || i in 22..26) 0.5f + (i % 3) * 0.2f else 0.08f, i in 8..12 || i in 22..26) },
            ),
        )
        shoot("en-03-measuring") { MeasureScreen(onFinished = {}) }
    }

    @Test @Config(qualifiers = "en-w390dp-h1420dp-xhdpi")
    fun enReport() = english {
        seed()
        shoot("en-05-report", waitForText = "Quiet score") { ReportFor(lastNightId) }
    }

    @Test @Config(qualifiers = "en-w390dp-h844dp-xhdpi")
    fun enReportInterrupted() = english {
        seed()
        shoot("en-05a-report-interrupted", waitForText = "Measuring stopped") { ReportFor(interruptedId) }
    }

    @Test @Config(qualifiers = "en-w390dp-h844dp-xhdpi")
    fun enHistory() = english {
        seed()
        shoot("en-06-history", waitForText = "average") { HistoryScreen(onOpenReport = {}) }
    }

    @Test @Config(qualifiers = "en-w390dp-h1400dp-xhdpi")
    fun enSettings() = english {
        runBlocking { settings.setOnboardingDone() }
        shoot("en-07-settings", waitForText = "Snore sensitivity") { SettingsScreen(onOpenDebug = {}) }
    }

    @Test
    @Config(qualifiers = "ko-w390dp-h1400dp-xhdpi")
    fun debugDetection() {
        val now = System.currentTimeMillis()
        val rnd = Random(3)
        val windows = List(40) { i ->
            val t = now - (40 - i) * 480L
            val snore = i % 9 in 2..4
            val breath = i in 30..32
            com.goyo.app.service.WindowInfo(
                atMs = t, db = if (snore || breath) -38f + rnd.nextFloat() * 6 else -62f, classified = snore || breath || i % 5 == 0,
                snoring = if (snore) 0.85f else if (breath) 0.45f else 0.05f, breathing = if (snore) 0.9f else if (breath) 0.82f else 0.1f,
                other = 0.08f, speech = 0.02f, isSnore = snore, filtered = breath, isSpeech = false,
            )
        }
        status.set(
            MeasureStatus(
                phase = MeasurePhase.SNORING, sessionId = 1, bedAt = now - 600_000, wakeAt = now + 1_200_000, measureStartedAt = now - 600_000,
                snoreCount = 7, snoreMinutes = 5, backgroundDb = -62f, audioSource = "UNPROCESSED",
                debug = com.goyo.app.service.DetectionDebug(
                    windows = windows, total = 1250, classified = 410, filtered = 23, candidates = 11, confirmed = 7, inSection = true,
                    recent = listOf(
                        com.goyo.app.service.DetectedSnore(now - 3_000, Intensity.HIGH, true, -30f, -62f),
                        com.goyo.app.service.DetectedSnore(now - 7_500, Intensity.MID, true, -44f, -62f),
                        com.goyo.app.service.DetectedSnore(now - 40_000, Intensity.LOW, false, -53f, -62f),
                    ),
                ),
            ),
        )
        shoot("99-debug-detection") { com.goyo.app.debug.NightDebugScreen() }
    }

    @Test
    @Config(qualifiers = "ko-w390dp-h1100dp-xhdpi")
    fun sounds() {
        seed()
        runBlocking {
            val clips = dao.detailOnce(lastNightId)!!.clips
            dao.setLabel(clips[0].eventId, com.goyo.app.data.SnoreLabel.SNORE)
            dao.setLabel(clips[1].eventId, com.goyo.app.data.SnoreLabel.NOT_SNORE)
        }
        shoot("05b-sounds", waitForText = "표시함") { SoundsFor(lastNightId) }
    }

    @Composable
    private fun SoundsFor(id: Long) {
        val nav = rememberNavController()
        NavHost(nav, startDestination = "report/{id}/sounds") {
            composable("report/{id}/sounds", arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = id })) {
                com.goyo.app.ui.report.SoundsScreen(onBack = {})
            }
        }
    }

    @Test
    @Config(qualifiers = "ko-w390dp-h200dp-xhdpi")
    fun miniPlayer() = shoot("mini-player") {
        androidx.compose.foundation.layout.Column {
            val clip = com.goyo.app.data.ClipEntity(1, 1, 1, 0, 10_000, "x.m4a", Intensity.MID, -40f, 0)
            com.goyo.app.ui.MiniPlayer(
                com.goyo.app.ui.player.PlayerState(clip, true, 4_000, 10_000, "23:17 · 중간 소리", index = 2, count = 9), {}, {}, {}, {},
            )
            com.goyo.app.ui.MiniPlayer(
                com.goyo.app.ui.player.PlayerState(clip, false, 10_000, 10_000, "07:02 · 큰 소리", index = 8, count = 9), {}, {}, {}, {},
            )
        }
    }

    @Test
    @Config(qualifiers = "ko-w390dp-h120dp-xhdpi")
    fun tabs() = shoot("tabs") { com.goyo.app.ui.components.BottomTabs(com.goyo.app.ui.components.Tab.TONIGHT) {} }

    @Test fun homeOutsideMeasuringTime() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        runBlocking {
            val now = LocalTime.now().withSecond(0).withNano(0)
            settings.setBed(now.plusHours(3))
            settings.setWake(now.plusHours(5))
        }
        seed()
        shoot("02-home-early", waitForText = "이번 주") { HomeScreen({}, {}, {}) }
    }

    private fun daily(name: String, time: LocalTime, phase: MeasurePhase?) {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        seed()
        if (phase != null) {
            val now = System.currentTimeMillis()
            status.set(MeasureStatus(phase = phase, bedAt = now + 3_600_000, wakeAt = now + 8 * 3_600_000))
        }
        shoot(name, waitForText = "이번 주") { HomeScreen({}, {}, {}, nowOverride = time) }
    }

    @Test fun dailyNotYet() = daily("daily-1-not-yet", LocalTime.of(21, 0), null)
    @Test fun dailyArmed() = daily("daily-2-armed", LocalTime.of(22, 30), MeasurePhase.STANDBY)
    @Test fun dailyRecording() = daily("daily-3-recording", LocalTime.of(1, 0), MeasurePhase.MEASURING)
    @Test fun dailyMorning() = daily("daily-4-morning", LocalTime.of(8, 0), null)

    @Test
    @Config(qualifiers = "ko-w390dp-h300dp-xhdpi")
    fun secondsText() = shoot("seconds-text") {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.goyo.app.ui.theme.GoyoColor.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
            com.goyo.app.ui.measure.ClockRing("03:58", 42, "기상 07:00", true, com.goyo.app.ui.measure.SecondsStyle.TEXT)
        }
    }

    @Test
    @Config(qualifiers = "ko-w390dp-h300dp-xhdpi")
    fun secondsHand() = shoot("seconds-hand") {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.goyo.app.ui.theme.GoyoColor.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
            com.goyo.app.ui.measure.ClockRing("03:58", 42, "기상 07:00", true, com.goyo.app.ui.measure.SecondsStyle.HAND)
        }
    }

    @Test
    @Config(qualifiers = "ko-w390dp-h300dp-xhdpi")
    fun secondsFill() = shoot("seconds-fill") {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.goyo.app.ui.theme.GoyoColor.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
            com.goyo.app.ui.measure.ClockRing("03:58", 42, "기상 07:00", true, com.goyo.app.ui.measure.SecondsStyle.FILL)
        }
    }

    /** 점수별 커버 그림: 80 이상 달, 50~79 구름, 49 이하 구름+번개 */
    @Test
    @Config(qualifiers = "ko-w390dp-h380dp-xhdpi")
    fun coverStages() = shoot("cover-stages") {
        val type = com.goyo.app.ui.theme.LocalGoyoType.current
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.fillMaxSize().background(com.goyo.app.ui.theme.GoyoColor.Black).padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
        ) {
            for (row in listOf(listOf(100, 80, 79, 50), listOf(49, 35, 34, 20), listOf(19, 10, 0))) {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
                    for (sc in row) {
                        androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            com.goyo.app.ui.components.SmallCover(sc, size = 76.dp)
                            androidx.compose.material3.Text("${sc}점", style = type.bodySmall, color = com.goyo.app.ui.theme.GoyoColor.Text)
                        }
                    }
                }
            }
        }
    }

    /** 런처 아이콘(적응형, 둥근 모양 가정)과 Android 12+ 시작 화면 */
    @Test
    @Config(qualifiers = "ko-w390dp-h420dp-xhdpi")
    fun launcherAndSystemSplash() = shoot("launcher-splash") {
        androidx.compose.foundation.layout.Row(
            androidx.compose.ui.Modifier.fillMaxSize().background(com.goyo.app.ui.theme.GoyoColor.Black),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.size(108.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(32.dp)).background(com.goyo.app.ui.theme.GoyoColor.Accent),
            ) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.goyo.app.R.drawable.ic_launcher_foreground), null, androidx.compose.ui.Modifier.fillMaxSize())
            }
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.width(190.dp).height(400.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(com.goyo.app.ui.theme.GoyoColor.Accent),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.goyo.app.R.drawable.splash_icon), null, androidx.compose.ui.Modifier.size(140.dp))
            }
        }
    }

    @Test fun batteryStep() = shoot("01b2-battery") { com.goyo.app.ui.onboarding.BatteryStep(onNext = {}) }

    @Test fun soundCheck() {
        val levels = List(32) { i -> LevelBar(if (i in 20..26) 0.55f + (i % 3) * 0.15f else 0.1f, i in 20..26) }
        shoot("08-sound-check") {
            com.goyo.app.ui.soundcheck.SoundCheckContent(
                state = com.goyo.app.audio.LiveState(
                    running = true, ready = true, verdict = com.goyo.app.audio.Verdict.SNORE, snoreScore = 0.86f,
                    levels = levels, heard = 4, wouldRecord = true, backgroundDb = -63f,
                ),
                measuringNow = false, hasMic = true, onAllowMic = {}, onBack = {},
            )
        }
    }

    // ---- 여러 해상도: 세로로 짧은 폰(360×640), 작은 폰(320×568), 글자 크게(1.3배) ----
    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSStandby() {
        val now = System.currentTimeMillis()
        status.set(MeasureStatus(phase = MeasurePhase.STANDBY, bedAt = now + 32 * 60_000, wakeAt = now + 8 * 3_600_000, backgroundDb = -63f))
        shoot("size-s-standby") { MeasureScreen(onFinished = {}) }
    }

    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSMeasuring() {
        val now = System.currentTimeMillis()
        status.set(MeasureStatus(phase = MeasurePhase.SNORING, sessionId = 1, bedAt = now - 72 * 60_000, wakeAt = now + 6 * 3_600_000, measureStartedAt = now - 72 * 60_000, snoreCount = 4, snoreMinutes = 3, backgroundDb = -62f, levels = List(32) { i -> LevelBar(if (i in 8..12) 0.6f else 0.08f, i in 8..12) }))
        shoot("size-s-measuring") { MeasureScreen(onFinished = {}) }
    }

    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSSoundCheck() {
        shoot("size-s-soundcheck") {
            com.goyo.app.ui.soundcheck.SoundCheckContent(
                state = com.goyo.app.audio.LiveState(running = true, ready = true, verdict = com.goyo.app.audio.Verdict.SNORE, snoreScore = 0.86f, levels = List(32) { i -> LevelBar(if (i in 20..26) 0.7f else 0.1f, i in 20..26) }, heard = 4, wouldRecord = true, backgroundDb = -63f),
                measuringNow = false, hasMic = true, onAllowMic = {}, onBack = {},
            )
        }
    }

    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSIntro() {
        shoot("size-s-intro", waitForText = "하룻밤을") { OnboardingScreen(onDone = {}) }
    }

    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSSetup() {
        shoot("size-s-setup", waitForText = "언제 측정할까요") { SetupScreen(onDone = {}) }
    }

    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSBattery() {
        shoot("size-s-battery") { com.goyo.app.ui.onboarding.BatteryStep(onNext = {}) }
    }

    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSHome() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        seed()
        shoot("size-s-home", waitForText = "이번 주") { HomeScreen({}, {}, {}) }
    }

    @Test @Config(qualifiers = "ko-w320dp-h568dp-xhdpi")
    fun sizeSSplash() {
        shoot("size-s-splash") { SplashScreen() }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMStandby() {
        val now = System.currentTimeMillis()
        status.set(MeasureStatus(phase = MeasurePhase.STANDBY, bedAt = now + 32 * 60_000, wakeAt = now + 8 * 3_600_000, backgroundDb = -63f))
        shoot("size-m-standby") { MeasureScreen(onFinished = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMMeasuring() {
        val now = System.currentTimeMillis()
        status.set(MeasureStatus(phase = MeasurePhase.SNORING, sessionId = 1, bedAt = now - 72 * 60_000, wakeAt = now + 6 * 3_600_000, measureStartedAt = now - 72 * 60_000, snoreCount = 4, snoreMinutes = 3, backgroundDb = -62f, levels = List(32) { i -> LevelBar(if (i in 8..12) 0.6f else 0.08f, i in 8..12) }))
        shoot("size-m-measuring") { MeasureScreen(onFinished = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMSoundCheck() {
        shoot("size-m-soundcheck") {
            com.goyo.app.ui.soundcheck.SoundCheckContent(
                state = com.goyo.app.audio.LiveState(running = true, ready = true, verdict = com.goyo.app.audio.Verdict.SNORE, snoreScore = 0.86f, levels = List(32) { i -> LevelBar(if (i in 20..26) 0.7f else 0.1f, i in 20..26) }, heard = 4, wouldRecord = true, backgroundDb = -63f),
                measuringNow = false, hasMic = true, onAllowMic = {}, onBack = {},
            )
        }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMIntro() {
        shoot("size-m-intro", waitForText = "하룻밤을") { OnboardingScreen(onDone = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMSetup() {
        shoot("size-m-setup", waitForText = "언제 측정할까요") { SetupScreen(onDone = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMBattery() {
        shoot("size-m-battery") { com.goyo.app.ui.onboarding.BatteryStep(onNext = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMHome() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        seed()
        shoot("size-m-home", waitForText = "이번 주") { HomeScreen({}, {}, {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h640dp-xhdpi")
    fun sizeMSplash() {
        shoot("size-m-splash") { SplashScreen() }
    }

    @Test @Config(qualifiers = "ko-w360dp-h740dp-xhdpi")
    fun sizeFontStandby() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        val now = System.currentTimeMillis()
        status.set(MeasureStatus(phase = MeasurePhase.STANDBY, bedAt = now + 32 * 60_000, wakeAt = now + 8 * 3_600_000, backgroundDb = -63f))
        shoot("size-f-standby") { MeasureScreen(onFinished = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h740dp-xhdpi")
    fun sizeFontMeasuring() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        val now = System.currentTimeMillis()
        status.set(MeasureStatus(phase = MeasurePhase.SNORING, sessionId = 1, bedAt = now - 72 * 60_000, wakeAt = now + 6 * 3_600_000, measureStartedAt = now - 72 * 60_000, snoreCount = 4, snoreMinutes = 3, backgroundDb = -62f, levels = List(32) { i -> LevelBar(if (i in 8..12) 0.6f else 0.08f, i in 8..12) }))
        shoot("size-f-measuring") { MeasureScreen(onFinished = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h740dp-xhdpi")
    fun sizeFontSoundCheck() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        shoot("size-f-soundcheck") {
            com.goyo.app.ui.soundcheck.SoundCheckContent(
                state = com.goyo.app.audio.LiveState(running = true, ready = true, verdict = com.goyo.app.audio.Verdict.SNORE, snoreScore = 0.86f, levels = List(32) { i -> LevelBar(if (i in 20..26) 0.7f else 0.1f, i in 20..26) }, heard = 4, wouldRecord = true, backgroundDb = -63f),
                measuringNow = false, hasMic = true, onAllowMic = {}, onBack = {},
            )
        }
    }

    @Test @Config(qualifiers = "ko-w360dp-h740dp-xhdpi")
    fun sizeFontBattery() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        shoot("size-f-battery") { com.goyo.app.ui.onboarding.BatteryStep(onNext = {}) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h740dp-xhdpi")
    fun sizeFontSetup() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        shoot("size-f-setup", waitForText = "언제 측정할까요") { SetupScreen(onDone = {}) }
    }

    @Composable
    private fun ReportFor(id: Long) {
        val nav = rememberNavController()
        NavHost(nav, startDestination = "report/{id}") {
            composable("report/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = id })) {
                ReportScreen(onBack = {})
            }
        }
    }
}
