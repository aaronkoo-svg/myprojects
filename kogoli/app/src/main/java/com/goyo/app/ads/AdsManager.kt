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
            MobileAds.initialize(context) {}
            scope.launch {
                MobileAds.setAppMuted(true)
                MobileAds.setAppVolume(0f)
                load()
                loadInterstitial()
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

    // ---- [측정 켜기] 전면 광고 ----
    private var interstitial: InterstitialAd? = null
    private var interstitialLoading = false

    private fun loadInterstitial() {
        if (interstitial != null || interstitialLoading) return
        interstitialLoading = true
        InterstitialAd.load(
            context,
            BuildConfig.ADMOB_INTERSTITIAL_UNIT,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    interstitialLoading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialLoading = false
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
     * [측정 켜기]를 누른 뒤(측정은 이미 켜진 상태) 전면 광고. 광고가 준비 안 됐거나 광고 제거를 샀으면 바로 [onDone].
     */
    fun showOnMeasureStart(activity: Activity, onDone: () -> Unit) {
        scope.launch {
            val s = settings.current()
            val ad = interstitial
            if (showing || ad == null || !AdPolicy.canShowOnMeasureStart(s.adsRemoved)) {
                if (!s.adsRemoved) loadInterstitial()
                onDone()
                return@launch
            }
            showing = true
            interstitial = null
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() = done()
                override fun onAdFailedToShowFullScreenContent(error: AdError) = done()
                private fun done() {
                    showing = false
                    loadInterstitial()
                    onDone()
                }
            }
            settings.setLastAdShownAt(System.currentTimeMillis())
            ad.show(activity)
        }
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
