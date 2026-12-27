package com.promax.mode.di

import android.content.Context
import com.promax.mode.data.GameSpaceDao
import com.promax.mode.data.GameSpaceDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context
    ): GameSpaceDatabase = GameSpaceDatabase.getInstance(context)

    @Provides
    fun provideGameSpaceDao(database: GameSpaceDatabase): GameSpaceDao =
        database.gameSpaceDao()
}
