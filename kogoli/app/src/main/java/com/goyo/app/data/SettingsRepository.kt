package com.goyo.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

data class NightTimes(
    val bed: LocalTime = LocalTime.of(23, 30),
    val wake: LocalTime = LocalTime.of(7, 0),
)

@Singleton
class SettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) {
    private val bedKey = intPreferencesKey("bed_minutes")
    private val wakeKey = intPreferencesKey("wake_minutes")

    val times: Flow<NightTimes> = store.data.map { p ->
        val d = NightTimes()
        NightTimes(
            bed = p[bedKey]?.let(::fromMinutes) ?: d.bed,
            wake = p[wakeKey]?.let(::fromMinutes) ?: d.wake,
        )
    }

    suspend fun setBed(time: LocalTime) = store.edit { it[bedKey] = time.hour * 60 + time.minute }

    suspend fun setWake(time: LocalTime) = store.edit { it[wakeKey] = time.hour * 60 + time.minute }

    private fun fromMinutes(m: Int): LocalTime = LocalTime.of(m / 60, m % 60)
}
