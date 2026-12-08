// 초안: 프로젝트를 만든 뒤 ui/theme 패키지로 옮기고 package 선언을 맞추세요.
// 폰트 파일은 assets/fonts/android/*.otf 를 app/src/main/res/font/ 로 복사합니다.
package com.goyo.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goyo.app.R

// ---- Color ----------------------------------------------------------------
object GoyoColor {
    val Accent = Color(0xFFC4B0FF)      // 라벤더: 주 버튼, 강조 숫자, 주인공 블록
    val Black = Color(0xFF000000)       // 앱 배경, 라벤더 위 글씨
    val Text = Color(0xFFEDEDED)        // 본문
    val Text2 = Color(0xFF8C8C8C)       // 보조 글자
    val Accent35 = Accent.copy(alpha = 0.35f)
    val Line = Accent.copy(alpha = 0.30f)
    val Divider = Color(0xFF1C1C1C)
    val Surface = Color(0xFF111111)
    val BorderMuted = Color(0xFF333333)
}

/** 타임라인 막대의 코골이 강도별 불투명도 */
object SnoreOpacity {
    const val NONE = 0.18f
    const val LOW = 0.45f
    const val MID = 0.70f
    const val HIGH = 1.0f
}

/** 점수 구간별 커버 그림 */
enum class NightArt { MOON, CLOUD, STORM }
fun nightArtFor(score: Int): NightArt = when {
    score >= 80 -> NightArt.MOON
    score >= 50 -> NightArt.CLOUD
    else -> NightArt.STORM
}

// ---- Type -----------------------------------------------------------------
val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
    Font(R.font.pretendard_extrabold, FontWeight.ExtraBold),
    Font(R.font.pretendard_black, FontWeight.Black),
)

@Immutable
data class GoyoType(
    val reportScore: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Black, fontSize = 120.sp, lineHeight = 100.sp, letterSpacing = (-0.06).em),
    val displayTitle: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Black, fontSize = 76.sp, lineHeight = 80.sp, letterSpacing = (-0.045).em),
    val measureClock: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.ExtraBold, fontSize = 78.sp, lineHeight = 82.sp, letterSpacing = (-0.045).em),
    val screenTitle: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Black, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-0.02).em),
    val numberLarge: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-0.02).em),
    val numberMedium: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 30.sp, letterSpacing = (-0.02).em),
    val section: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 24.sp),
    val body: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    val bodySmall: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    val caption: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    val label: TextStyle = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, lineHeight = 16.sp),
)

val LocalGoyoType = staticCompositionLocalOf { GoyoType() }

// ---- Theme ----------------------------------------------------------------
private val GoyoScheme = darkColorScheme(
    primary = GoyoColor.Accent,
    onPrimary = GoyoColor.Black,
    background = GoyoColor.Black,
    onBackground = GoyoColor.Text,
    surface = GoyoColor.Surface,
    onSurface = GoyoColor.Text,
    onSurfaceVariant = GoyoColor.Text2,
    outline = GoyoColor.Line,
    outlineVariant = GoyoColor.Divider,
)

@Composable
fun GoyoTheme(content: @Composable () -> Unit) {
    // 다크 전용 앱: 시스템 라이트 모드여도 같은 색을 씁니다.
    MaterialTheme(colorScheme = GoyoScheme) {
        androidx.compose.runtime.CompositionLocalProvider(LocalGoyoType provides GoyoType(), content = content)
    }
}
