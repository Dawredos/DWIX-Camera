package com.dwixlabs.camera.feature.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class CameraMainDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    CAMERA("camera", "Camera", Icons.Outlined.CameraAlt),
    GALLERY("gallery", "Gallery", Icons.Outlined.PhotoLibrary),
    ALBUMS("albums", "Albums", Icons.Outlined.Collections),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings),
}

object CameraSubRoutes {
    const val PERMISSIONS = "settings/permissions"
    const val DEVICE_CONNECTIVITY = "settings/connectivity"
}
