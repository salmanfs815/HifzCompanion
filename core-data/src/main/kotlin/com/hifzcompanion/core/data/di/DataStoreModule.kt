package com.hifzcompanion.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.hifzcompanion.core.data.repository.FileTestSwitches
import com.hifzcompanion.core.data.repository.TodayPlanRepositoryImpl
import com.hifzcompanion.core.data.repository.UserSettingsRepositoryImpl
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.repository.TodayPlanRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataStoreModule {

    @Binds
    @Singleton
    abstract fun bindUserSettingsRepository(impl: UserSettingsRepositoryImpl): UserSettingsRepository

    @Binds
    @Singleton
    abstract fun bindTodayPlanRepository(impl: TodayPlanRepositoryImpl): TodayPlanRepository

    @Binds
    abstract fun bindTestSwitches(impl: FileTestSwitches): TestSwitches

    companion object {
        @Provides
        @Singleton
        fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
            return PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("user_settings") }
            )
        }
    }
}
