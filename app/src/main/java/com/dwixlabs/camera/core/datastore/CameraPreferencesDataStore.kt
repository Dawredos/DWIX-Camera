package com.dwixlabs.camera.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.CameraSettings
import com.dwixlabs.camera.domain.model.CameraTimer
import com.dwixlabs.camera.domain.model.FlashMode
import com.dwixlabs.camera.domain.model.IotCompanionSettings
import com.dwixlabs.camera.domain.model.OperatingMode
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.PhotoResolutionOption
import com.dwixlabs.camera.domain.model.VideoFrameRate
import com.dwixlabs.camera.domain.model.VideoQualityOption
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dwixCameraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dwix_camera_prefs",
)

data class PermissionTrackingMetadata(
    val requestedCategories: Set<String> = emptySet(),
    val everGrantedCategories: Set<String> = emptySet(),
    val disabledFeatureCategories: Set<String> = emptySet(),
)

@Singleton
class CameraPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val DEFAULT_LENS = stringPreferencesKey("default_lens")
        val FLASH_MODE = stringPreferencesKey("flash_mode")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val TIMER = stringPreferencesKey("timer")
        val GRID_LINES = booleanPreferencesKey("grid_lines")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val STABILIZATION = booleanPreferencesKey("stabilization")
        val PHOTO_RES = stringPreferencesKey("photo_res")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val VIDEO_FPS = stringPreferencesKey("video_fps")
        val DEFAULT_FILTER = stringPreferencesKey("default_filter")

        val OPERATING_MODE = stringPreferencesKey("operating_mode")
        val SYNC_PAUSED = booleanPreferencesKey("sync_paused")
        val WIFI_ONLY_MEDIA = booleanPreferencesKey("wifi_only_media")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        val REQUESTED_PERMS = stringSetPreferencesKey("requested_perms")
        val EVER_GRANTED_PERMS = stringSetPreferencesKey("ever_granted_perms")
        val DISABLED_FEATURES = stringSetPreferencesKey("disabled_features")
        val ENCRYPTED_AGENT_BINDING = stringPreferencesKey("encrypted_agent_binding")
        val ENCRYPTED_DEVICE_ID = stringPreferencesKey("encrypted_device_id")
    }

    val cameraSettings: Flow<CameraSettings> = context.dwixCameraDataStore.data.map { prefs ->
        CameraSettings(
            defaultLensFacing = safeEnum(prefs[Keys.DEFAULT_LENS], CameraLensFacing.REAR),
            flashMode = safeEnum(prefs[Keys.FLASH_MODE], FlashMode.OFF),
            aspectRatio = safeEnum(prefs[Keys.ASPECT_RATIO], CameraAspectRatio.RATIO_4_3),
            timer = safeEnum(prefs[Keys.TIMER], CameraTimer.OFF),
            gridLinesEnabled = prefs[Keys.GRID_LINES] ?: true,
            shutterSoundEnabled = prefs[Keys.SHUTTER_SOUND] ?: true,
            stabilizationEnabled = prefs[Keys.STABILIZATION] ?: true,
            photoResolution = safeEnum(prefs[Keys.PHOTO_RES], PhotoResolutionOption.MAX),
            videoQuality = safeEnum(prefs[Keys.VIDEO_QUALITY], VideoQualityOption.FHD),
            videoFrameRate = safeEnum(prefs[Keys.VIDEO_FPS], VideoFrameRate.FPS_30),
            defaultFilter = safeEnum(prefs[Keys.DEFAULT_FILTER], CameraFilterPreset.NATURAL),
        )
    }

    val companionSettings: Flow<IotCompanionSettings> = context.dwixCameraDataStore.data.map { prefs ->
        IotCompanionSettings(
            operatingMode = safeEnum(prefs[Keys.OPERATING_MODE], OperatingMode.BALANCED),
            syncPaused = prefs[Keys.SYNC_PAUSED] ?: false,
            wifiOnlyMediaSync = prefs[Keys.WIFI_ONLY_MEDIA] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    val permissionMetadata: Flow<PermissionTrackingMetadata> = context.dwixCameraDataStore.data.map { prefs ->
        PermissionTrackingMetadata(
            requestedCategories = prefs[Keys.REQUESTED_PERMS] ?: emptySet(),
            everGrantedCategories = prefs[Keys.EVER_GRANTED_PERMS] ?: emptySet(),
            disabledFeatureCategories = prefs[Keys.DISABLED_FEATURES] ?: emptySet(),
        )
    }

    suspend fun setDefaultLens(lens: CameraLensFacing) {
        context.dwixCameraDataStore.edit { it[Keys.DEFAULT_LENS] = lens.name }
    }

    suspend fun setFlashMode(mode: FlashMode) {
        context.dwixCameraDataStore.edit { it[Keys.FLASH_MODE] = mode.name }
    }

    suspend fun setAspectRatio(ratio: CameraAspectRatio) {
        context.dwixCameraDataStore.edit { it[Keys.ASPECT_RATIO] = ratio.name }
    }

    suspend fun setTimer(timer: CameraTimer) {
        context.dwixCameraDataStore.edit { it[Keys.TIMER] = timer.name }
    }

    suspend fun setGridLinesEnabled(enabled: Boolean) {
        context.dwixCameraDataStore.edit { it[Keys.GRID_LINES] = enabled }
    }

    suspend fun setShutterSoundEnabled(enabled: Boolean) {
        context.dwixCameraDataStore.edit { it[Keys.SHUTTER_SOUND] = enabled }
    }

    suspend fun setStabilizationEnabled(enabled: Boolean) {
        context.dwixCameraDataStore.edit { it[Keys.STABILIZATION] = enabled }
    }

    suspend fun setPhotoResolution(resolution: PhotoResolutionOption) {
        context.dwixCameraDataStore.edit { it[Keys.PHOTO_RES] = resolution.name }
    }

    suspend fun setVideoQuality(quality: VideoQualityOption) {
        context.dwixCameraDataStore.edit { it[Keys.VIDEO_QUALITY] = quality.name }
    }

    suspend fun setVideoFrameRate(frameRate: VideoFrameRate) {
        context.dwixCameraDataStore.edit { it[Keys.VIDEO_FPS] = frameRate.name }
    }

    suspend fun setDefaultFilter(filter: CameraFilterPreset) {
        context.dwixCameraDataStore.edit { it[Keys.DEFAULT_FILTER] = filter.name }
    }

    suspend fun setOperatingMode(mode: OperatingMode) {
        context.dwixCameraDataStore.edit { it[Keys.OPERATING_MODE] = mode.name }
    }

    suspend fun setSyncPaused(paused: Boolean) {
        context.dwixCameraDataStore.edit { it[Keys.SYNC_PAUSED] = paused }
    }

    suspend fun setWifiOnlyMediaSync(wifiOnly: Boolean) {
        context.dwixCameraDataStore.edit { it[Keys.WIFI_ONLY_MEDIA] = wifiOnly }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dwixCameraDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun markRequested(category: PermissionCategory) {
        context.dwixCameraDataStore.edit { prefs ->
            val current = prefs[Keys.REQUESTED_PERMS] ?: emptySet()
            prefs[Keys.REQUESTED_PERMS] = current + category.name
        }
    }

    suspend fun recordGranted(grantedCategories: Set<PermissionCategory>) {
        if (grantedCategories.isEmpty()) return
        context.dwixCameraDataStore.edit { prefs ->
            val current = prefs[Keys.EVER_GRANTED_PERMS] ?: emptySet()
            prefs[Keys.EVER_GRANTED_PERMS] = current + grantedCategories.map { it.name }
        }
    }

    suspend fun setFeatureEnabled(category: PermissionCategory, enabled: Boolean) {
        context.dwixCameraDataStore.edit { prefs ->
            val current = prefs[Keys.DISABLED_FEATURES] ?: emptySet()
            prefs[Keys.DISABLED_FEATURES] = if (enabled) current - category.name else current + category.name
        }
    }

    val encryptedBinding: Flow<String?> = context.dwixCameraDataStore.data.map { it[Keys.ENCRYPTED_AGENT_BINDING] }
    val encryptedDeviceId: Flow<String?> = context.dwixCameraDataStore.data.map { it[Keys.ENCRYPTED_DEVICE_ID] }

    suspend fun saveEncryptedBinding(value: String?) {
        context.dwixCameraDataStore.edit { prefs ->
            if (value == null) prefs.remove(Keys.ENCRYPTED_AGENT_BINDING) else prefs[Keys.ENCRYPTED_AGENT_BINDING] = value
        }
    }

    suspend fun saveEncryptedDeviceId(value: String) {
        context.dwixCameraDataStore.edit { it[Keys.ENCRYPTED_DEVICE_ID] = value }
    }

    private inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T =
        raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
}
