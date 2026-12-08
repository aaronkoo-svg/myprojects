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
            // 쌓인 기록은 Migration으로 지키고, 1단계 시험 때 만든 아주 옛날 스키마(1)만 지웁니다.
            .addMigrations(GoyoDatabase.MIGRATION_2_3, GoyoDatabase.MIGRATION_3_4)
            .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
            .build()

    @Provides
    fun sessionDao(db: GoyoDatabase): SessionDao = db.sessionDao()

    @Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): DataStore<Preferences> = context.settingsStore
}
