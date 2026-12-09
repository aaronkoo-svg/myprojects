package com.goyo.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.goyo.detector.Sensitivity
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

data class NightTimes(
    val bed: LocalTime = LocalTime.of(23, 30),
    val wake: LocalTime = LocalTime.of(7, 0),
)

data class Settings(
    val times: NightTimes = NightTimes(),
    val mode: MeasureMode = MeasureMode.SCHEDULED,
    /** 취침 알림을 보낼 요일(취침 시각 기준). 비어 있으면 알림 없음 */
    val repeatDays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    /** 소리 보관 기간(일). 0이면 보관 안 함 */
    val retentionDays: Int = 7,
    val onboardingDone: Boolean = false,
    val customTags: Set<String> = emptySet(),
    val adsRemoved: Boolean = false,
    val lastAdShownAt: Long = 0,
    /** 앱을 켠 횟수(첫 실행에는 광고 안 보여줌) */
    val launchCount: Int = 0,
    /** 취침 알림을 이미 보낸 밤의 취침 시각(epoch ms). 한 밤에 한 번만 보내려고 */
    val lastBedtimeReminder: Long = 0,
    /** 배터리 제한 안내 창을 마지막으로 띄운 때(하루 한 번까지) */
    val lastBatteryAsk: Long = 0,
    /** 코골이 감도 */
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    /** 광고 제거 제안을 이미 보여 줬는지(한 번만) */
    val paywallOffered: Boolean = false,
)

@Singleton
class SettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) {
    private object K {
        val bed = intPreferencesKey("bed_minutes")
        val wake = intPreferencesKey("wake_minutes")
        val mode = stringPreferencesKey("mode")
        val repeat = intPreferencesKey("repeat_days_mask")
        val retention = intPreferencesKey("retention_days")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val customTags = stringSetPreferencesKey("custom_tags")
        val adsRemoved = booleanPreferencesKey("ads_removed")
        val lastAd = longPreferencesKey("last_ad_shown_at")
        val launches = intPreferencesKey("launch_count")
        val lastReminder = longPreferencesKey("last_bedtime_reminder")
        val lastBatteryAsk = longPreferencesKey("last_battery_ask")
        val sensitivity = stringPreferencesKey("sensitivity")
        val installId = stringPreferencesKey("install_id")
        val paywallOffered = booleanPreferencesKey("paywall_offered")
    }

    val settings: Flow<Settings> = store.data.map { p ->
        val d = Settings()
        Settings(
            times = NightTimes(
                bed = p[K.bed]?.let(::fromMinutes) ?: d.times.bed,
                wake = p[K.wake]?.let(::fromMinutes) ?: d.times.wake,
            ),
            mode = p[K.mode]?.let { runCatching { MeasureMode.valueOf(it) }.getOrNull() } ?: d.mode,
            repeatDays = p[K.repeat]?.let(::fromMask) ?: d.repeatDays,
            retentionDays = p[K.retention] ?: d.retentionDays,
            onboardingDone = p[K.onboarding] ?: false,
            customTags = p[K.customTags] ?: emptySet(),
            adsRemoved = p[K.adsRemoved] ?: false,
            lastAdShownAt = p[K.lastAd] ?: 0,
            launchCount = p[K.launches] ?: 0,
            lastBedtimeReminder = p[K.lastReminder] ?: 0,
            lastBatteryAsk = p[K.lastBatteryAsk] ?: 0,
            paywallOffered = p[K.paywallOffered] ?: false,
            sensitivity = p[K.sensitivity]?.let { runCatching { Sensitivity.valueOf(it) }.getOrNull() } ?: Sensitivity.NORMAL,
        )
    }

    val times: Flow<NightTimes> = settings.map { it.times }

    suspend fun current(): Settings = settings.first()

    suspend fun setBed(time: LocalTime) = store.edit { it[K.bed] = toMinutes(time) }
    suspend fun setWake(time: LocalTime) = store.edit { it[K.wake] = toMinutes(time) }
    suspend fun setMode(mode: MeasureMode) = store.edit { it[K.mode] = mode.name }
    suspend fun setRepeatDays(days: Set<DayOfWeek>) = store.edit { it[K.repeat] = toMask(days) }
    suspend fun setRetentionDays(days: Int) = store.edit { it[K.retention] = days }
    suspend fun setOnboardingDone() = store.edit { it[K.onboarding] = true }
    suspend fun addCustomTag(tag: String) = store.edit { it[K.customTags] = (it[K.customTags] ?: emptySet()) + tag }
    suspend fun setAdsRemoved(removed: Boolean) = store.edit { it[K.adsRemoved] = removed }
    suspend fun setLastAdShownAt(at: Long) = store.edit { it[K.lastAd] = at }
    /** 내보내는 학습 데이터에서 밤을 익명으로 묶는 데만 쓰는 무작위 값(기기·계정 정보 아님) */
    suspend fun installId(): String {
        var id = ""
        store.edit { p ->
            id = p[K.installId] ?: java.util.UUID.randomUUID().toString().also { p[K.installId] = it }
        }
        return id
    }

    suspend fun setPaywallOffered() = store.edit { it[K.paywallOffered] = true }
    suspend fun setSensitivity(level: Sensitivity) = store.edit { it[K.sensitivity] = level.name }
    suspend fun setLastBedtimeReminder(bedAt: Long) = store.edit { it[K.lastReminder] = bedAt }

    suspend fun setLastBatteryAsk(at: Long) = store.edit { it[K.lastBatteryAsk] = at }
    suspend fun incrementLaunchCount() = store.edit { it[K.launches] = (it[K.launches] ?: 0) + 1 }

    private fun toMinutes(t: LocalTime) = t.hour * 60 + t.minute
    private fun fromMinutes(m: Int): LocalTime = LocalTime.of(m / 60, m % 60)

    companion object {
        fun toMask(days: Set<DayOfWeek>): Int = days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) }
        fun fromMask(mask: Int): Set<DayOfWeek> = DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()
    }
}
