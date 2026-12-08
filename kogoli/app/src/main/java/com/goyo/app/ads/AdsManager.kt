package com.goyo.app.ads

import android.app.Activity
import android.content.Context
import com.goyo.app.BuildConfig
import com.goyo.app.data.SettingsRepository
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.VideoOptions
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AdMob 앱 오프닝 광고. 광고 SDK에는 녹음·점수를 넘기지 않습니다. 광고는 음소거합니다.
 */
@Singleton
class AdsManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val initialized = AtomicBoolean(false)
    private var ad: AppOpenAd? = null
    private var loadedAt = 0L
    private var loading = false
    private var showing = false

    fun init() {
        if (!initialized.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            // 음소거는 초기화가 끝난 뒤에만 가능(먼저 부르면 IllegalStateException)
            MobileAds.initialize(context) {
                scope.launch {
                    runCatching {
                        MobileAds.setAppMuted(true)
                        MobileAds.setAppVolume(0f)
                    }
                    load()
                    loadInterstitial()
                }
            }
        }
    }

    private fun load() {
        if (loading || (ad != null && System.currentTimeMillis() - loadedAt < 4 * 3_600_000L)) return
        loading = true
        AppOpenAd.load(
            context,
            BuildConfig.ADMOB_APP_OPEN_UNIT,
            AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(loaded: AppOpenAd) {
                    ad = loaded
                    loadedAt = System.currentTimeMillis()
                    loading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                }
            },
        )
    }

    // ---- [측정 시작] 전면 광고 ----
    private var interstitial: InterstitialAd? = null
    private var interstitialLoading = false

    /** 개발용 시험 화면에서 보는 광고 상태(왜 안 뜨는지 확인용) */
    private val _status = kotlinx.coroutines.flow.MutableStateFlow("아직 불러오지 않음")
    val status: kotlinx.coroutines.flow.StateFlow<String> = _status

    private fun note(message: String) {
        android.util.Log.d("GoyoAds", message)
        _status.value = "${com.goyo.app.util.Formats.stamp(System.currentTimeMillis())} $message"
    }

    private fun loadInterstitial() {
        if (interstitial != null || interstitialLoading) return
        interstitialLoading = true
        note("측정 시작 광고 불러오는 중")
        InterstitialAd.load(
            context,
            BuildConfig.ADMOB_INTERSTITIAL_UNIT,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    interstitialLoading = false
                    note("측정 시작 광고 준비됨")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialLoading = false
                    note("측정 시작 광고 불러오기 실패: ${error.code} ${error.message}")
                }
            },
        )
    }

    /** 홈이 보일 때 미리 불러 두기(누르는 순간 바로 뜨게) */
    fun preloadMeasureStartAd() = scope.launch {
        if (!settings.current().adsRemoved) {
            init()
            loadInterstitial()
        }
    }

    /**
     * [측정 시작]을 누른 뒤(측정은 이미 켜진 상태) 전면 광고. 광고가 준비 안 됐거나 광고 제거를 샀으면 바로 [onDone].
     */
    fun showOnMeasureStart(activity: Activity, onDone: () -> Unit) {
        scope.launch {
            val s = settings.current()
            if (!AdPolicy.canShowOnMeasureStart(s.adsRemoved)) {
                onDone()
                return@launch
            }
            init()
            if (interstitial == null) {
                // 아직 못 불러왔으면 잠깐(최대 4초) 기다렸다가 보여 줍니다
                loadInterstitial()
                kotlinx.coroutines.withTimeoutOrNull(WAIT_FOR_AD_MS) {
                    while (interstitial == null && interstitialLoading) kotlinx.coroutines.delay(100)
                }
            }
            val ad = interstitial
            if (showing || ad == null) {
                note(if (showing) "다른 광고가 떠 있어 건너뜀" else "측정 시작 광고가 준비되지 않아 건너뜀")
                loadInterstitial()
                onDone()
                return@launch
            }
            showing = true
            interstitial = null
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() = done()
                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    note("측정 시작 광고 보여 주기 실패: ${error.code} ${error.message}")
                    done()
                }
                private fun done() {
                    showing = false
                    loadInterstitial()
                    onDone()
                }
            }
            settings.setLastAdShownAt(System.currentTimeMillis())
            note("측정 시작 광고 보여 줌")
            ad.show(activity)
        }
    }

    private companion object {
        const val WAIT_FOR_AD_MS = 4_000L
    }

    /** 리포트 카드 광고(네이티브) 하나를 불러옵니다. 규칙은 부르는 쪽에서 [AdPolicy.canShowNative]로 확인 */
    fun loadNative(onLoaded: (NativeAd) -> Unit) {
        init()
        AdLoader.Builder(context, BuildConfig.ADMOB_NATIVE_UNIT)
            .forNativeAd { onLoaded(it) }
            .withNativeAdOptions(NativeAdOptions.Builder().setVideoOptions(VideoOptions.Builder().setStartMuted(true).build()).build())
            .build()
            .loadAd(AdRequest.Builder().build())
    }

    /** 규칙에 맞고 광고가 준비됐으면 보여줍니다. 끝나면(또는 안 보여주면) [onDone] */
    fun maybeShow(activity: Activity, measuringScreenVisible: Boolean, onDone: () -> Unit) {
        scope.launch {
            val s = settings.current()
            val now = System.currentTimeMillis()
            val current = ad
            val hour = java.time.LocalTime.now().hour
            if (showing || current == null || !AdPolicy.canShow(s.launchCount, s.adsRemoved, s.lastAdShownAt, now, measuringScreenVisible, hour)) {
                if (!s.adsRemoved) load()
                onDone()
                return@launch
            }
            showing = true
            current.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() = done()
                override fun onAdFailedToShowFullScreenContent(error: AdError) = done()
                private fun done() {
                    ad = null
                    showing = false
                    load()
                    onDone()
                }
            }
            settings.setLastAdShownAt(now)
            current.show(activity)
        }
    }
}
