package com.dwixlabs.camera.di

import android.content.Context
import androidx.room.Room
import com.dwixlabs.camera.core.database.AgentCommandDao
import com.dwixlabs.camera.core.database.AuthorizedAlbumDao
import com.dwixlabs.camera.core.database.DwixCameraDatabase
import com.dwixlabs.camera.core.database.ExcludedNotificationAppDao
import com.dwixlabs.camera.core.database.FavoriteMediaDao
import com.dwixlabs.camera.core.database.MediaSyncRecordDao
import com.dwixlabs.camera.data.repository.CameraSettingsRepositoryImpl
import com.dwixlabs.camera.data.repository.GalleryRepository
import com.dwixlabs.camera.data.repository.MediaStoreGalleryRepository
import com.dwixlabs.camera.data.repository.PermissionStateRepositoryImpl
import com.dwixlabs.camera.data.repository.StorageInfoRepositoryImpl
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import com.dwixlabs.camera.domain.repository.PermissionStateRepository
import com.dwixlabs.camera.domain.repository.StorageInfoRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CameraCoreModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DwixCameraDatabase =
        Room.databaseBuilder(context, DwixCameraDatabase::class.java, "dwix_camera.db")
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()

    @Provides
    fun provideFavoriteDao(db: DwixCameraDatabase): FavoriteMediaDao = db.favoriteMediaDao()

    @Provides
    fun provideAuthorizedAlbumDao(db: DwixCameraDatabase): AuthorizedAlbumDao = db.authorizedAlbumDao()

    @Provides
    fun provideExcludedAppDao(db: DwixCameraDatabase): ExcludedNotificationAppDao = db.excludedNotificationAppDao()

    @Provides
    fun provideMediaSyncDao(db: DwixCameraDatabase): MediaSyncRecordDao = db.mediaSyncRecordDao()

    @Provides
    fun provideAgentCommandDao(db: DwixCameraDatabase): AgentCommandDao = db.agentCommandDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CameraAppModule {

    @Binds
    @Singleton
    abstract fun bindCameraSettingsRepository(impl: CameraSettingsRepositoryImpl): CameraSettingsRepository

    @Binds
    @Singleton
    abstract fun bindPermissionStateRepository(impl: PermissionStateRepositoryImpl): PermissionStateRepository

    @Binds
    @Singleton
    abstract fun bindStorageInfoRepository(impl: StorageInfoRepositoryImpl): StorageInfoRepository

    @Binds
    @Singleton
    abstract fun bindGalleryRepository(impl: MediaStoreGalleryRepository): GalleryRepository
}
