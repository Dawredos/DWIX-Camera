package com.dwixlabs.camera.core.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Size
import com.dwixlabs.camera.core.database.AuthorizedAlbumDao
import com.dwixlabs.camera.core.database.MediaSyncRecordDao
import com.dwixlabs.camera.core.database.MediaSyncRecordEntity
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.network.protocol.GalleryMediaMetadataDto
import com.dwixlabs.camera.data.repository.GalleryRepository
import com.dwixlabs.camera.domain.model.MediaItem
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteGallerySyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val galleryRepository: GalleryRepository,
    private val authorizedAlbumDao: AuthorizedAlbumDao,
    private val syncRecordDao: MediaSyncRecordDao,
    private val preferencesDataStore: CameraPreferencesDataStore,
) {
    suspend fun syncAuthorizedAlbums(
        ownerUid: String,
        deviceId: String,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val companion = preferencesDataStore.companionSettings.first()
        if (companion.syncPaused) {
            return@withContext Result.success(0)
        }
        if (companion.wifiOnlyMediaSync && !isUnmeteredWifi()) {
            return@withContext Result.failure(IllegalStateException("Wi-Fi only mode is enabled."))
        }
        if (FirebaseApp.getApps(context).isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Firebase Storage is not configured."))
        }

        val authorizedBuckets = authorizedAlbumDao.getAuthorizedBucketIds().toSet()
        if (authorizedBuckets.isEmpty()) return@withContext Result.success(0)

        galleryRepository.refreshMediaStore()
        val mediaItems = galleryRepository.observeMediaItems().first()
            .filter { it.bucketId in authorizedBuckets }

        var syncedCount = 0
        val storage = FirebaseStorage.getInstance()
        val firestore = FirebaseFirestore.getInstance()

        for (item in mediaItems.take(25)) {
            val existing = syncRecordDao.getById(item.mediaStoreId)
            if (existing != null && existing.dateModifiedSec == item.dateModifiedSec && existing.syncStatus == "THUMBNAIL_SYNCED") {
                continue
            }

            val thumbBytes = generateCompressedThumbnail(item) ?: continue
            val thumbPath = "users/$ownerUid/devices/$deviceId/thumbnails/${item.mediaStoreId}.jpg"

            runCatching {
                storage.reference.child(thumbPath).putBytes(thumbBytes).await()
                val metadata = GalleryMediaMetadataDto(
                    mediaStoreId = item.mediaStoreId,
                    deviceId = deviceId,
                    bucketId = item.bucketId,
                    albumName = item.albumName,
                    displayName = item.displayName,
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    width = item.width,
                    height = item.height,
                    durationMs = item.durationMs,
                    dateTakenMillis = item.dateTakenMillis,
                    thumbnailStoragePath = thumbPath,
                )
                firestore.collection("users").document(ownerUid)
                    .collection("devices").document(deviceId)
                    .collection("galleryMedia").document(item.mediaStoreId.toString())
                    .set(metadata)
                    .await()

                syncRecordDao.upsert(
                    MediaSyncRecordEntity(
                        mediaStoreId = item.mediaStoreId,
                        contentUri = item.contentUri,
                        bucketId = item.bucketId,
                        displayName = item.displayName,
                        mimeType = item.mimeType,
                        sizeBytes = item.sizeBytes,
                        dateModifiedSec = item.dateModifiedSec,
                        thumbnailStoragePath = thumbPath,
                        originalStoragePath = existing?.originalStoragePath,
                        syncStatus = "THUMBNAIL_SYNCED",
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                syncedCount++
            }
        }
        Result.success(syncedCount)
    }

    private fun generateCompressedThumbnail(item: MediaItem): ByteArray? = runCatching {
        val uri = Uri.parse(item.contentUri)
        val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(320, 320), null)
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } ?: return@runCatching null

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 76, out)
        bmp.recycle()
        out.toByteArray()
    }.getOrNull()

    private fun isUnmeteredWifi(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
