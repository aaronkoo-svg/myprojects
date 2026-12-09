package com.goyo.app.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 측정 화면에서 끝났을 때 홈으로 돌아가는지(짧은 측정 → "기록하지 않았어요" 뒤) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NavigationTest {
    @get:Rule val compose = createComposeRule()

    private fun setUp(): NavHostController {
        lateinit var nav: NavHostController
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = Routes.TONIGHT) {
                composable(Routes.TONIGHT) { Text("home") }
                composable(Routes.HISTORY) { Text("history") }
                composable(Routes.MEASURE) { Text("measure") }
                composable("detail") { Text("detail") }
            }
        }
        compose.waitForIdle()
        return nav
    }

    private fun route(nav: NavHostController) = nav.currentBackStackEntry?.destination?.route

    @Test
    fun finishingMeasureGoesHome() {
        val nav = setUp()
        compose.runOnUiThread { nav.navigate(Routes.MEASURE) { launchSingleTop = true } }
        compose.waitForIdle()
        assertEquals(Routes.MEASURE, route(nav))
        compose.runOnUiThread { nav.goHome() }
        compose.waitForIdle()
        assertEquals(Routes.TONIGHT, route(nav))
    }

    @Test
    fun finishingMeasureAfterVisitingTabsGoesHome() {
        // 기록 탭에 다녀온 뒤(탭 상태가 저장된 뒤) 측정 → 끝
        val nav = setUp()
        compose.runOnUiThread { nav.navigateTab(Routes.HISTORY) }
        compose.waitForIdle()
        compose.runOnUiThread { nav.navigateTab(Routes.TONIGHT) }
        compose.waitForIdle()
        compose.runOnUiThread { nav.navigate(Routes.MEASURE) { launchSingleTop = true } }
        compose.waitForIdle()
        compose.runOnUiThread { nav.goHome() }
        compose.waitForIdle()
        assertEquals(Routes.TONIGHT, route(nav))
    }

    @Test
    fun tappingHistoryTabFromDetailGoesToHistoryList() {
        // 기록 → 상세 리포트 → 기록 탭: 기록 목록으로
        val nav = setUp()
        compose.runOnUiThread { nav.navigateTab(Routes.HISTORY) }
        compose.waitForIdle()
        compose.runOnUiThread { nav.navigate("detail") }
        compose.waitForIdle()
        compose.runOnUiThread { nav.navigateTab(Routes.HISTORY) }
        compose.waitForIdle()
        assertEquals(Routes.HISTORY, route(nav))
        // 다른 탭에 갔다 와도 상세가 다시 뜨지 않음
        compose.runOnUiThread { nav.navigate("detail") }
        compose.waitForIdle()
        compose.runOnUiThread { nav.goHome() }
        compose.waitForIdle()
        compose.runOnUiThread { nav.navigateTab(Routes.HISTORY) }
        compose.waitForIdle()
        assertEquals(Routes.HISTORY, route(nav))
    }
}
