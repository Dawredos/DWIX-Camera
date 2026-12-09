package com.dwixlabs.camera.domain.model

enum class MediaType {
    PHOTO,
    VIDEO,
}

enum class GalleryFilter {
    ALL,
    PHOTOS,
    VIDEOS,
    FAVORITES,
}

data class MediaItem(
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val bucketId: String,
    val albumName: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long?,
    val dateTakenMillis: Long,
    val dateModifiedSec: Long,
    val isFavorite: Boolean = false,
)

data class MediaAlbum(
    val bucketId: String,
    val name: String,
    val itemCount: Int,
    val coverUri: String?,
    val isRemoteSyncAuthorized: Boolean = false,
)
