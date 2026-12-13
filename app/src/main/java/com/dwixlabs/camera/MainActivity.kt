package com.dwixlabs.camera

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dwixlabs.camera.core.design.DwixCameraTheme
import com.dwixlabs.camera.core.design.cute.CuteColors
import com.dwixlabs.camera.domain.model.IotCompanionSettings
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import com.dwixlabs.camera.feature.camera.CameraScreen
import com.dwixlabs.camera.feature.camera.CameraViewModel
import com.dwixlabs.camera.feature.connectivity.DeviceConnectivityScreen
import com.dwixlabs.camera.feature.connectivity.DeviceConnectivityViewModel
import com.dwixlabs.camera.feature.gallery.AlbumsScreen
import com.dwixlabs.camera.feature.gallery.GalleryScreen
import com.dwixlabs.camera.feature.gallery.GalleryViewModel
import com.dwixlabs.camera.feature.navigation.CameraMainDestination
import com.dwixlabs.camera.feature.navigation.CameraSubRoutes
import com.dwixlabs.camera.feature.permissions.PermissionsScreen
import com.dwixlabs.camera.feature.permissions.PermissionsViewModel
import com.dwixlabs.camera.feature.settings.SettingsScreen
import com.dwixlabs.camera.feature.settings.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var cameraSettingsRepository: CameraSettingsRepository

    @Inject
    lateinit var pairingStore: com.dwixlabs.camera.core.pairing.PairingStore

    override fun onStart() {
        super.onStart()
        // Aplikasi terlihat = saat paling aman menyalakan service koneksi (Android 12+ membatasi start dari latar belakang).
        com.dwixlabs.camera.core.service.LinkServiceController.sync(this, pairingStore.current)
        com.dwixlabs.camera.core.service.AppForegroundTracker.onActivityStarted()
    }

    override fun onStop() {
        com.dwixlabs.camera.core.service.AppForegroundTracker.onActivityStopped()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val companionSettings by cameraSettingsRepository.companionSettings.collectAsStateWithLifecycle(
                initialValue = IotCompanionSettings(),
            )

            DwixCameraTheme {
                if (!companionSettings.onboardingCompleted) {
                    val permVm: PermissionsViewModel = hiltViewModel()
                    PermissionsScreen(
                        viewModel = permVm,
                        isInitialSetup = true,
                        onDoneOrBack = {},
                    )
                } else {
                    DwixCameraShell()
                }
            }
        }
    }
}

@Composable
private fun DwixCameraShell() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isTopLevelRoute = CameraMainDestination.entries.any { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

    // Hanya tab Camera yang memakai tema pastel; tab lain tetap tema gelap bawaan.
    val isCameraRoute = currentDestination?.hierarchy?.any { it.route == CameraMainDestination.CAMERA.route } == true

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = if (isCameraRoute) CuteColors.BlushTop else MaterialTheme.colorScheme.background,
        bottomBar = {
            if (isTopLevelRoute) {
                NavigationBar(
                    containerColor = if (isCameraRoute) CuteColors.BlushMid else NavigationBarDefaults.containerColor,
                ) {
                    CameraMainDestination.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label, maxLines = 1) },
                            colors = if (isCameraRoute) {
                                NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = CuteColors.HotPink,
                                    indicatorColor = CuteColors.HotPink,
                                    unselectedIconColor = CuteColors.BerryMuted,
                                    unselectedTextColor = CuteColors.BerryMuted,
                                )
                            } else {
                                NavigationBarItemDefaults.colors()
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CameraMainDestination.CAMERA.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(CameraMainDestination.CAMERA.route) {
                val vm: CameraViewModel = hiltViewModel()
                CameraScreen(
                    viewModel = vm,
                    onOpenGallery = {
                        navController.navigate(CameraMainDestination.GALLERY.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenPermissions = {
                        navController.navigate(CameraSubRoutes.PERMISSIONS)
                    },
                )
            }
            composable(CameraMainDestination.GALLERY.route) {
                val vm: GalleryViewModel = hiltViewModel()
                GalleryScreen(
                    viewModel = vm,
                    onOpenPermissions = {
                        navController.navigate(CameraSubRoutes.PERMISSIONS)
                    },
                    onBackToCamera = {
                        navController.navigate(CameraMainDestination.CAMERA.route) {
                            popUpTo(navController.graph.findStartDestination().id)
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(CameraMainDestination.ALBUMS.route) {
                val vm: GalleryViewModel = hiltViewModel()
                AlbumsScreen(
                    viewModel = vm,
                    onOpenAlbumInGallery = { bucketId ->
                        vm.selectAlbum(bucketId)
                        navController.navigate(CameraMainDestination.GALLERY.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(CameraMainDestination.SETTINGS.route) {
                val vm: SettingsViewModel = hiltViewModel()
                SettingsScreen(
                    viewModel = vm,
                    onOpenPermissions = {
                        navController.navigate(CameraSubRoutes.PERMISSIONS)
                    },
                    onOpenDeviceConnectivity = {
                        navController.navigate(CameraSubRoutes.DEVICE_CONNECTIVITY)
                    },
                )
            }
            composable(CameraSubRoutes.PERMISSIONS) {
                val vm: PermissionsViewModel = hiltViewModel()
                PermissionsScreen(
                    viewModel = vm,
                    isInitialSetup = false,
                    onDoneOrBack = { navController.popBackStack() },
                )
            }
            composable(CameraSubRoutes.DEVICE_CONNECTIVITY) {
                val vm: DeviceConnectivityViewModel = hiltViewModel()
                DeviceConnectivityScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenPermissions = {
                        navController.navigate(CameraSubRoutes.PERMISSIONS)
                    },
                )
            }
        }
    }
}
