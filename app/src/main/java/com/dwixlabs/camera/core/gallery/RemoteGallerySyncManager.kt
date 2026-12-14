package com.dwixlabs.camera.core.gallery

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Size
import com.dwixlabs.camera.core.database.MediaSyncRecordDao
import com.dwixlabs.camera.core.database.MediaSyncRecordEntity
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.network.AgentSocketState
import com.dwixlabs.camera.core.network.AgentWebSocketClient
import com.dwixlabs.camera.core.network.protocol.GalleryMediaMetadataDto
import com.dwixlabs.camera.data.repository.GalleryRepository
import com.dwixlabs.camera.domain.model.MediaItem
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mengirim metadata + thumbnail 320px SEMUA album langsung lewat relay (frame GALLERY_MEDIA),
 * otomatis begitu izin media diberikan pemilik. Tanpa pengaturan per-album.
 * Tidak ada penyimpanan cloud: foto tidak pernah menetap di server mana pun.
 */
@Singleton
class RemoteGallerySyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val galleryRepository: GalleryRepository,
    private val syncRecordDao: MediaSyncRecordDao,
    private val preferencesDataStore: CameraPreferencesDataStore,
    private val webSocketClient: AgentWebSocketClient,
    private val json: Json,
) {
    /** [force] = kirim ulang semua (maks. 25 terbaru), dipakai saat Controller meminta sinkron penuh. */
    suspend fun syncAuthorizedAlbums(
        deviceId: String,
        force: Boolean = false,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val companion = preferencesDataStore.companionSettings.first()
        if (companion.syncPaused) {
            return@withContext Result.success(0)
        }
        if (companion.wifiOnlyMediaSync && !isUnmeteredWifi()) {
            return@withContext Result.failure(IllegalStateException("Wi-Fi only mode is enabled."))
        }
        if (webSocketClient.state.value != AgentSocketState.CONNECTED) {
            return@withContext Result.failure(IllegalStateException("Not connected to the relay."))
        }

        // Izin media = otorisasi. Tanpa izin tidak ada yang dikirim.
        if (!hasMediaPermission()) return@withContext Result.success(0)

        if (force) syncRecordDao.clearAll()

        galleryRepository.refreshMediaStore()
        val mediaItems = galleryRepository.observeMediaItems().first()

        var syncedCount = 0
        for (item in mediaItems) {
            if (syncedCount >= MAX_ITEMS_PER_SYNC) break
            val existing = syncRecordDao.getById(item.mediaStoreId)
            if (existing != null && existing.dateModifiedSec == item.dateModifiedSec && existing.syncStatus == "THUMBNAIL_SYNCED") {
                continue
            }

            val thumbBytes = generateCompressedThumbnail(item) ?: continue
            val dto = GalleryMediaMetadataDto(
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
                thumbnailBase64 = Base64.encodeToString(thumbBytes, Base64.NO_WRAP),
            )
            if (!webSocketClient.sendFrame("GALLERY_MEDIA", json.encodeToString(dto))) break

            syncRecordDao.upsert(
                MediaSyncRecordEntity(
                    mediaStoreId = item.mediaStoreId,
                    contentUri = item.contentUri,
                    bucketId = item.bucketId,
                    displayName = item.displayName,
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    dateModifiedSec = item.dateModifiedSec,
                    thumbnailStoragePath = null,
                    originalStoragePath = existing?.originalStoragePath,
                    syncStatus = "THUMBNAIL_SYNCED",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            syncedCount++
            delay(25) // beri napas pada antrean WebSocket
        }
        Result.success(syncedCount)
    }

    private fun hasMediaPermission(): Boolean {
        fun granted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted("android.permission.READ_MEDIA_IMAGES") ||
                granted("android.permission.READ_MEDIA_VIDEO") ||
                granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        } else {
            granted("android.permission.READ_EXTERNAL_STORAGE")
        }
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
        bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
        bmp.recycle()
        out.toByteArray()
    }.getOrNull()

    private fun isUnmeteredWifi(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private companion object {
        const val MAX_ITEMS_PER_SYNC = 500
    }
}
