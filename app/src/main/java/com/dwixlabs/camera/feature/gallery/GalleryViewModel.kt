package com.dwixlabs.camera.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dwixlabs.camera.data.repository.GalleryRepository
import com.dwixlabs.camera.domain.model.GalleryFilter
import com.dwixlabs.camera.domain.model.MediaAlbum
import com.dwixlabs.camera.domain.model.MediaItem
import com.dwixlabs.camera.domain.model.MediaType
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.PermissionGrantState
import com.dwixlabs.camera.domain.repository.PermissionStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val hasMediaPermission: Boolean = false,
    val filter: GalleryFilter = GalleryFilter.ALL,
    val searchQuery: String = "",
    val selectedBucketId: String? = null,
    val items: List<MediaItem> = emptyList(),
    val albums: List<MediaAlbum> = emptyList(),
    val activeViewerItem: MediaItem? = null,
    val message: String? = null,
)

@HiltViewModel
class GalleryViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
    private val permissionStateRepository: PermissionStateRepository,
) : ViewModel() {

    private val filterFlow = MutableStateFlow(GalleryFilter.ALL)
    private val searchFlow = MutableStateFlow("")
    private val viewerUriFlow = MutableStateFlow<String?>(null)
    private val messageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<GalleryUiState> = combine(
        galleryRepository.observeMediaItems(),
        galleryRepository.observeAlbums(),
        permissionStateRepository.observePermissionItems(),
        filterFlow,
        searchFlow,
        galleryRepository.selectedAlbumBucketId,
        viewerUriFlow,
        messageFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allItems = values[0] as List<MediaItem>
        @Suppress("UNCHECKED_CAST")
        val albums = values[1] as List<MediaAlbum>
        @Suppress("UNCHECKED_CAST")
        val perms = values[2] as List<com.dwixlabs.camera.domain.model.PermissionFeatureItem>
        val filter = values[3] as GalleryFilter
        val query = values[4] as String
        val bucketId = values[5] as String?
        val viewerUri = values[6] as String?
        val message = values[7] as String?

        val mediaGranted = perms
            .firstOrNull { it.category == PermissionCategory.MEDIA_ACCESS }
            ?.grantState == PermissionGrantState.GRANTED

        val filtered = allItems.filter { item ->
            val matchesBucket = bucketId == null || item.bucketId == bucketId
            val matchesFilter = when (filter) {
                GalleryFilter.ALL -> true
                GalleryFilter.PHOTOS -> item.mediaType == MediaType.PHOTO
                GalleryFilter.VIDEOS -> item.mediaType == MediaType.VIDEO
                GalleryFilter.FAVORITES -> item.isFavorite
            }
            val matchesQuery = query.isBlank() ||
                item.displayName.contains(query, ignoreCase = true) ||
                item.albumName.contains(query, ignoreCase = true)
            matchesBucket && matchesFilter && matchesQuery
        }

        GalleryUiState(
            hasMediaPermission = mediaGranted,
            filter = filter,
            searchQuery = query,
            selectedBucketId = bucketId,
            items = filtered,
            albums = albums,
            activeViewerItem = allItems.firstOrNull { it.contentUri == viewerUri },
            message = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GalleryUiState(),
    )

    fun refresh() {
        viewModelScope.launch {
            permissionStateRepository.refreshFromSystem()
            galleryRepository.refreshMediaStore()
        }
    }

    fun setFilter(filter: GalleryFilter) {
        filterFlow.value = filter
    }

    fun onSearchChanged(query: String) {
        searchFlow.value = query
    }

    fun selectAlbum(bucketId: String?) {
        galleryRepository.selectAlbumBucket(bucketId)
    }

    fun openViewer(contentUri: String) {
        viewerUriFlow.value = contentUri
    }

    fun closeViewer() {
        viewerUriFlow.value = null
    }

    fun toggleFavorite(item: MediaItem) {
        viewModelScope.launch {
            galleryRepository.toggleFavorite(item.contentUri, item.isFavorite)
        }
    }

    fun deleteItem(item: MediaItem) {
        viewModelScope.launch {
            galleryRepository.deleteMediaItem(item.contentUri).fold(
                onSuccess = {
                    viewerUriFlow.value = null
                    messageFlow.value = "Deleted ${item.displayName}"
                },
                onFailure = { error ->
                    messageFlow.value = error.message ?: "Unable to delete media"
                },
            )
        }
    }

    fun toggleAlbumAuthorization(album: MediaAlbum, authorize: Boolean) {
        viewModelScope.launch {
            galleryRepository.toggleAlbumSyncAuthorization(album.bucketId, album.name, authorize)
        }
    }

    fun clearMessage() {
        messageFlow.value = null
    }
}
