package com.dwixlabs.camera.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorite_media")
data class FavoriteMediaEntity(
    @PrimaryKey val contentUri: String,
    val addedAt: Long,
)

@Entity(tableName = "authorized_albums")
data class AuthorizedAlbumEntity(
    @PrimaryKey val bucketId: String,
    val bucketName: String,
    val authorizedAt: Long,
)

@Entity(tableName = "excluded_notification_apps")
data class ExcludedNotificationAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
)

@Entity(
    tableName = "media_sync_records",
    indices = [Index("bucketId"), Index("syncStatus")],
)
data class MediaSyncRecordEntity(
    @PrimaryKey val mediaStoreId: Long,
    val contentUri: String,
    val bucketId: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val thumbnailStoragePath: String?,
    val originalStoragePath: String?,
    val syncStatus: String, // PENDING | THUMBNAIL_SYNCED | ORIGINAL_UPLOADED | FAILED
    val updatedAt: Long,
)

@Entity(tableName = "agent_commands", indices = [Index("createdAt")])
data class AgentCommandEntity(
    @PrimaryKey val commandId: String,
    val deviceId: String,
    val commandType: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val expiresAt: Long,
    val summary: String?,
    val errorCode: String?,
    val errorMessage: String?,
)

@Dao
interface FavoriteMediaDao {
    @Query("SELECT contentUri FROM favorite_media")
    fun observeFavoriteUris(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteMediaEntity)

    @Query("DELETE FROM favorite_media WHERE contentUri = :uri")
    suspend fun removeFavorite(uri: String)
}

@Dao
interface AuthorizedAlbumDao {
    @Query("SELECT * FROM authorized_albums ORDER BY bucketName ASC")
    fun observeAuthorizedAlbums(): Flow<List<AuthorizedAlbumEntity>>

    @Query("SELECT bucketId FROM authorized_albums")
    suspend fun getAuthorizedBucketIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun authorizeAlbum(entity: AuthorizedAlbumEntity)

    @Query("DELETE FROM authorized_albums WHERE bucketId = :bucketId")
    suspend fun revokeAlbum(bucketId: String)
}

@Dao
interface ExcludedNotificationAppDao {
    @Query("SELECT * FROM excluded_notification_apps ORDER BY appLabel ASC")
    fun observeAll(): Flow<List<ExcludedNotificationAppEntity>>

    @Query("SELECT packageName FROM excluded_notification_apps")
    suspend fun getExcludedPackages(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun exclude(entity: ExcludedNotificationAppEntity)

    @Query("DELETE FROM excluded_notification_apps WHERE packageName = :packageName")
    suspend fun include(packageName: String)
}

@Dao
interface MediaSyncRecordDao {
    @Query("SELECT * FROM media_sync_records ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MediaSyncRecordEntity>>

    @Query("SELECT * FROM media_sync_records WHERE mediaStoreId = :mediaStoreId LIMIT 1")
    suspend fun getById(mediaStoreId: Long): MediaSyncRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: MediaSyncRecordEntity)

    /** Controller baru (atau permintaan sinkron penuh) harus menerima ulang semua thumbnail. */
    @Query("DELETE FROM media_sync_records")
    suspend fun clearAll()
}

@Dao
interface AgentCommandDao {
    @Query("SELECT * FROM agent_commands ORDER BY createdAt DESC LIMIT 50")
    fun observeRecent(): Flow<List<AgentCommandEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AgentCommandEntity)

    @Query("UPDATE agent_commands SET status = 'EXPIRED', updatedAt = :nowMillis WHERE status IN ('PENDING', 'DELIVERED', 'ACCEPTED', 'EXECUTING') AND expiresAt <= :nowMillis")
    suspend fun expireStale(nowMillis: Long)
}

@Database(
    entities = [
        FavoriteMediaEntity::class,
        AuthorizedAlbumEntity::class,
        ExcludedNotificationAppEntity::class,
        MediaSyncRecordEntity::class,
        AgentCommandEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class DwixCameraDatabase : RoomDatabase() {
    abstract fun favoriteMediaDao(): FavoriteMediaDao
    abstract fun authorizedAlbumDao(): AuthorizedAlbumDao
    abstract fun excludedNotificationAppDao(): ExcludedNotificationAppDao
    abstract fun mediaSyncRecordDao(): MediaSyncRecordDao
    abstract fun agentCommandDao(): AgentCommandDao
}
