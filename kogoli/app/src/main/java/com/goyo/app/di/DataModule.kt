package com.goyo.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.goyo.app.data.GoyoDatabase
import com.goyo.app.data.SessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): GoyoDatabase =
        Room.databaseBuilder(context, GoyoDatabase::class.java, "goyo.db")
            // 출시 전: 스키마가 바뀌면 시험 기록을 지우고 새로 만듭니다. 출시 뒤에는 Migration을 씁니다.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun sessionDao(db: GoyoDatabase): SessionDao = db.sessionDao()

    @Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): DataStore<Preferences> = context.settingsStore
}
