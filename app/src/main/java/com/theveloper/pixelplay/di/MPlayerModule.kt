package com.theveloper.pixelplay.di

import com.theveloper.pixelplay.data.database.NeteaseDao
import com.theveloper.pixelplay.data.database.PixelPlayDatabase
import com.theveloper.pixelplay.data.database.PluginDao
import com.theveloper.pixelplay.data.database.QqMusicDao
import com.theveloper.pixelplay.data.download.DownloadDao
import com.theveloper.pixelplay.data.recommendation.OnlineRecommendationRepository
import com.theveloper.pixelplay.data.recommendation.OnlineRecommendationRepositoryImpl
import com.theveloper.pixelplay.data.repository.OnlineLibraryRepository
import com.theveloper.pixelplay.data.repository.OnlineLibraryRepositoryImpl
import com.theveloper.pixelplay.data.service.player.PlaybackSourceGateway
import com.theveloper.pixelplay.data.service.player.PlaybackSourceResolver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * MPlayer-exclusive DI bindings decoupled from upstream PixelPlayer's [AppModule].
 * Owns online library/recommendation repositories, audio source plugin gateway/DAO,
 * download DAO, and NetEase/QQ Music DAOs.
 */
@Module
@InstallIn(SingletonComponent::class)
object MPlayerModule {

    @Singleton
    @Provides
    fun provideOnlineLibraryRepository(
        implementation: OnlineLibraryRepositoryImpl
    ): OnlineLibraryRepository = implementation

    @Singleton
    @Provides
    fun provideOnlineRecommendationRepository(
        implementation: OnlineRecommendationRepositoryImpl
    ): OnlineRecommendationRepository = implementation

    @Singleton
    @Provides
    fun providePlaybackSourceGateway(
        resolver: PlaybackSourceResolver
    ): PlaybackSourceGateway = resolver

    @Singleton
    @Provides
    fun provideNeteaseDao(database: PixelPlayDatabase): NeteaseDao {
        return database.neteaseDao()
    }

    @Singleton
    @Provides
    fun provideQqMusicDao(database: PixelPlayDatabase): QqMusicDao {
        return database.qqmusicDao()
    }

    @Singleton
    @Provides
    fun providePluginDao(database: PixelPlayDatabase): PluginDao {
        return database.pluginDao()
    }

    @Singleton
    @Provides
    fun provideDownloadDao(database: PixelPlayDatabase): DownloadDao {
        return database.downloadDao()
    }
}
