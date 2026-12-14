package com.dwixlabs.camera.feature.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dwixlabs.camera.core.pairing.PairingStore
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.PermissionFeatureItem
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import com.dwixlabs.camera.domain.repository.PermissionStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PermissionsViewModel @Inject constructor(
    private val permissionStateRepository: PermissionStateRepository,
    private val cameraSettingsRepository: CameraSettingsRepository,
    private val pairingStore: PairingStore,
    // Lazy: aplikasi yang belum dipasangkan tidak membangun grafik koneksi.
    private val companionRepository: dagger.Lazy<AgentCompanionRepository>,
) : ViewModel() {

    val items: StateFlow<List<PermissionFeatureItem>> = permissionStateRepository.observePermissionItems()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun refreshFromSystem() {
        viewModelScope.launch {
            permissionStateRepository.refreshFromSystem()
            // Izin media baru diberikan -> langsung kirim semua album ke Controller (jika sudah terhubung).
            if (pairingStore.current.isPaired) {
                runCatching { companionRepository.get().syncAuthorizedGalleryNow() }
            }
        }
    }

    fun markPermissionRequested(category: PermissionCategory) {
        viewModelScope.launch {
            permissionStateRepository.markPermissionRequested(category)
        }
    }

    fun setFeatureEnabled(category: PermissionCategory, enabled: Boolean) {
        viewModelScope.launch {
            permissionStateRepository.setFeatureEnabled(category, enabled)
        }
    }

    fun completeInitialSetup() {
        viewModelScope.launch {
            cameraSettingsRepository.setOnboardingCompleted(true)
        }
    }
}
