package com.goyo.app.ui.report

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.goyo.app.R
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * 리포트 카드 광고(네이티브). 앱 색(검정·라벤더)에 맞춘 카드에 "광고" 표시를 붙입니다.
 * 광고를 못 불러오면 아무것도 그리지 않습니다. 광고에는 녹음·점수를 넘기지 않습니다.
 */
@Composable
fun NativeAdCard(load: ((NativeAd) -> Unit) -> Unit) {
    var ad by remember { mutableStateOf<NativeAd?>(null) }
    DisposableEffect(Unit) {
        var alive = true
        load { loaded -> if (alive) ad = loaded else loaded.destroy() }
        onDispose {
            alive = false
            ad?.destroy()
        }
    }
    val current = ad ?: return
    AndroidView(
        factory = { ctx -> NativeCard(ctx).let { holder -> holder.root.apply { tag = holder } } },
        update = { (it.tag as NativeCard).bind(current) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** NativeAdView는 상속할 수 없어 감싸서 만듭니다 */
private class NativeCard(context: Context) {
    val root = NativeAdView(context)
    private val resources = context.resources
    private val colorAccent = 0xFFC4B0FF.toInt()
    private val colorText = 0xFFEDEDED.toInt()
    private val colorText2 = 0xFF8C8C8C.toInt()
    private val bold = ResourcesCompat.getFont(context, R.font.pretendard_bold)
    private val regular = ResourcesCompat.getFont(context, R.font.pretendard_regular)
    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private val icon = ImageView(context)
    private val headline = TextView(context).apply { setTextColor(colorText); typeface = bold; textSize = 15f; maxLines = 1 }
    private val advertiser = TextView(context).apply { setTextColor(colorText2); typeface = regular; textSize = 12f; maxLines = 1 }
    private val body = TextView(context).apply { setTextColor(colorText2); typeface = regular; textSize = 13f; maxLines = 2 }
    private val media = MediaView(context)
    private val cta = Button(context).apply {
        setTextColor(Color.BLACK)
        typeface = bold
        textSize = 14f
        isAllCaps = false
        minHeight = dp(48)
        backgroundTintList = ColorStateList.valueOf(colorAccent)
        stateListAnimator = null
    }

    init {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(0xFF111111.toInt())
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFF333333.toInt())
            }
        }
        val badge = TextView(context).apply {
            text = context.getString(com.goyo.app.R.string.ad_label)
            setTextColor(colorAccent)
            typeface = bold
            textSize = 11f
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), colorAccent)
            }
        }
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) })
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(headline)
                    addView(advertiser)
                },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
            )
            addView(badge)
        }
        card.addView(top)
        card.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        card.addView(media, LinearLayout.LayoutParams(MATCH_PARENT, dp(150)).apply { topMargin = dp(10) })
        card.addView(cta, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        root.addView(card, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.headlineView = headline
        root.bodyView = body
        root.advertiserView = advertiser
        root.iconView = icon
        root.mediaView = media
        root.callToActionView = cta
    }

    fun bind(ad: NativeAd) {
        headline.text = ad.headline
        body.text = ad.body
        body.visibility = if (ad.body.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
        advertiser.text = ad.advertiser ?: ""
        advertiser.visibility = if (ad.advertiser.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
        icon.setImageDrawable(ad.icon?.drawable)
        icon.visibility = if (ad.icon == null) android.view.View.GONE else android.view.View.VISIBLE
        cta.text = ad.callToAction ?: cta.context.getString(com.goyo.app.R.string.ad_cta)
        media.mediaContent = ad.mediaContent
        media.visibility = if (ad.mediaContent == null) android.view.View.GONE else android.view.View.VISIBLE
        root.setNativeAd(ad)
    }
}
