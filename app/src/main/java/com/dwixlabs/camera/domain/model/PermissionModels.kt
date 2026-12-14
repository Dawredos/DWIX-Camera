package com.dwixlabs.camera.domain.model

enum class PermissionCategory(
    val title: String,
    val purpose: String,
    val isCameraCore: Boolean,
) {
    CAMERA(
        title = "Camera",
        purpose = "Required to display the live CameraX viewfinder and capture photos or videos.",
        isCameraCore = true,
    ),
    MICROPHONE(
        title = "Microphone",
        purpose = "Used only when recording video with audio or during authorized remote sessions.",
        isCameraCore = true,
    ),
    MEDIA_ACCESS(
        title = "Media & Photos",
        purpose = "Allows browsing local photos and videos in the Gallery and Albums tabs. When this device is paired, all albums are synced automatically to your Controller.",
        isCameraCore = true,
    ),
    LOCATION(
        title = "Location",
        purpose = "Optional. Enables owner-authorized location updates for DWIX Remote Controller.",
        isCameraCore = false,
    ),
    BACKGROUND_LOCATION(
        title = "Background Location",
        purpose = "Optional. Allows periodic location updates while the app is not on screen, if enabled.",
        isCameraCore = false,
    ),
    NOTIFICATION_ACCESS(
        title = "Notification Access",
        purpose = "Optional. Lets NotificationListenerService mirror permitted alerts to DWIX Remote Controller.",
        isCameraCore = false,
    ),
    NETWORK_STATE(
        title = "Internet & Network State",
        purpose = "Used by the IoT companion module to check Wi-Fi/cellular availability before sync.",
        isCameraCore = false,
    ),
    FOREGROUND_SERVICE(
        title = "Foreground Service & Alerts",
        purpose = "Keeps visible Android privacy notifications active during authorized remote sessions.",
        isCameraCore = false,
    ),
}

enum class PermissionGrantState(val label: String) {
    NOT_REQUESTED("Not Requested"),
    GRANTED("Permission Granted"),
    DENIED("Permission Denied"),
    REVOKED("Permission Revoked"),
}

enum class CompanionServiceStatus(val label: String) {
    ACTIVE("Service Active"),
    INACTIVE("Service Inactive"),
    SYNC_PAUSED("Synchronization Paused"),
}

data class PermissionFeatureItem(
    val category: PermissionCategory,
    val grantState: PermissionGrantState,
    val serviceStatus: CompanionServiceStatus,
    val featureEnabledByUser: Boolean,
)

object PermissionStateResolver {
    fun resolve(
        isCurrentlyGranted: Boolean,
        wasEverGranted: Boolean,
        wasRequestedBefore: Boolean,
    ): PermissionGrantState = when {
        isCurrentlyGranted -> PermissionGrantState.GRANTED
        wasEverGranted -> PermissionGrantState.REVOKED
        wasRequestedBefore -> PermissionGrantState.DENIED
        else -> PermissionGrantState.NOT_REQUESTED
    }
}
