package com.dwixlabs.camera.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.dwixlabs.camera.core.database.AuthorizedAlbumDao
import com.dwixlabs.camera.core.database.AuthorizedAlbumEntity
import com.dwixlabs.camera.core.database.FavoriteMediaDao
import com.dwixlabs.camera.core.database.FavoriteMediaEntity
import com.dwixlabs.camera.domain.model.MediaAlbum
import com.dwixlabs.camera.domain.model.MediaItem
import com.dwixlabs.camera.domain.model.MediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface GalleryRepository {
    val selectedAlbumBucketId: Flow<String?>
    fun observeMediaItems(): Flow<List<MediaItem>>
    fun observeAlbums(): Flow<List<MediaAlbum>>
    fun selectAlbumBucket(bucketId: String?)
    suspend fun refreshMediaStore()
    suspend fun toggleFavorite(contentUri: String, currentlyFavorite: Boolean)
    suspend fun deleteMediaItem(contentUri: String): Result<Unit>
    suspend fun toggleAlbumSyncAuthorization(bucketId: String, albumName: String, authorize: Boolean)
}

@Singleton
class MediaStoreGalleryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val favoriteMediaDao: FavoriteMediaDao,
    private val authorizedAlbumDao: AuthorizedAlbumDao,
) : GalleryRepository {

    private val rawMediaFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _selectedAlbumBucketId = MutableStateFlow<String?>(null)
    override val selectedAlbumBucketId: Flow<String?> = _selectedAlbumBucketId

    override fun selectAlbumBucket(bucketId: String?) {
        _selectedAlbumBucketId.value = bucketId
    }

    override fun observeMediaItems(): Flow<List<MediaItem>> = combine(
        rawMediaFlow,
        favoriteMediaDao.observeFavoriteUris(),
    ) { items, favoriteUris ->
        val favSet = favoriteUris.toSet()
        items.map { it.copy(isFavorite = it.contentUri in favSet) }
    }

    override fun observeAlbums(): Flow<List<MediaAlbum>> = combine(
        rawMediaFlow,
        authorizedAlbumDao.observeAuthorizedAlbums(),
    ) { items, authorized ->
        val authSet = authorized.map { it.bucketId }.toSet()
        items.groupBy { it.bucketId }
            .map { (bucketId, list) ->
                MediaAlbum(
                    bucketId = bucketId,
                    name = list.first().albumName,
                    itemCount = list.size,
                    coverUri = list.firstOrNull()?.contentUri,
                    isRemoteSyncAuthorized = bucketId in authSet,
                )
            }
            .sortedByDescending { it.itemCount }
    }

    override suspend fun refreshMediaStore() = withContext(Dispatchers.IO) {
        val photos = queryMediaCollection(
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.PHOTO,
        )
        val videos = queryMediaCollection(
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.VIDEO,
        )
        rawMediaFlow.value = (photos + videos).sortedByDescending { it.dateTakenMillis }
    }

    override suspend fun toggleFavorite(contentUri: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            favoriteMediaDao.removeFavorite(contentUri)
        } else {
            favoriteMediaDao.addFavorite(FavoriteMediaEntity(contentUri, System.currentTimeMillis()))
        }
    }

    override suspend fun deleteMediaItem(contentUri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val rows = context.contentResolver.delete(Uri.parse(contentUri), null, null)
            if (rows <= 0) {
                error("System denied direct deletion or file no longer exists.")
            }
            favoriteMediaDao.removeFavorite(contentUri)
            refreshMediaStore()
        }
    }

    override suspend fun toggleAlbumSyncAuthorization(
        bucketId: String,
        albumName: String,
        authorize: Boolean,
    ) {
        if (authorize) {
            authorizedAlbumDao.authorizeAlbum(
                AuthorizedAlbumEntity(bucketId, albumName, System.currentTimeMillis()),
            )
        } else {
            authorizedAlbumDao.revokeAlbum(bucketId)
        }
    }

    private fun queryMediaCollection(
        collection: Uri,
        mediaType: MediaType,
    ): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (mediaType == MediaType.VIDEO) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.DATE_TAKEN)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val durationCol = if (mediaType == MediaType.VIDEO) {
                    cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                } else {
                    -1
                }
                val takenCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                } else {
                    -1
                }

                while (cursor.moveToNext() && items.size < 300) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    val dateAddedMs = cursor.getLong(addedCol) * 1000L
                    val dateTakenMs = if (takenCol >= 0) cursor.getLong(takenCol).takeIf { it > 0 } ?: dateAddedMs else dateAddedMs

                    items.add(
                        MediaItem(
                            mediaStoreId = id,
                            contentUri = contentUri,
                            displayName = cursor.getString(nameCol) ?: "Media_$id",
                            mimeType = cursor.getString(mimeCol) ?: "*/*",
                            mediaType = mediaType,
                            bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) ?: "default" else "default",
                            albumName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) ?: "Camera" else "Camera",
                            sizeBytes = cursor.getLong(sizeCol),
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol),
                            durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else null,
                            dateTakenMillis = dateTakenMs,
                            dateModifiedSec = cursor.getLong(modCol),
                        ),
                    )
                }
            }
        }
        return items
    }
}
