package com.dwixlabs.camera.feature.permissions

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dwixlabs.camera.core.design.StudioAmber
import com.dwixlabs.camera.core.design.StudioStatusChip
import com.dwixlabs.camera.core.design.StudioCoral
import com.dwixlabs.camera.core.design.StudioEmerald
import com.dwixlabs.camera.core.design.StudioTextMuted
import com.dwixlabs.camera.domain.model.CompanionServiceStatus
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.PermissionFeatureItem
import com.dwixlabs.camera.domain.model.PermissionGrantState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
    viewModel: PermissionsViewModel,
    isInitialSetup: Boolean,
    onDoneOrBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingCategory by remember { mutableStateOf<PermissionCategory?>(null) }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        pendingCategory?.let { viewModel.markPermissionRequested(it) }
        pendingCategory = null
        viewModel.refreshFromSystem()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshFromSystem()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(if (isInitialSetup) "Permissions & Services Setup" else "Permissions & Services")
                },
                navigationIcon = {
                    if (!isInitialSetup) {
                        IconButton(onClick = onDoneOrBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (isInitialSetup) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = {
                                viewModel.completeInitialSetup()
                                onDoneOrBack()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Continue to Camera")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Text(
                        text = "Each capability in DWIX Camera has an independent permission state. Granting Camera access works standalone and never unlocks Location, Notifications, or IoT synchronization.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            items(items, key = { it.category.name }) { item ->
                PermissionCategoryCard(
                    item = item,
                    onRequest = {
                        when (item.category) {
                            PermissionCategory.NOTIFICATION_ACCESS -> {
                                viewModel.markPermissionRequested(item.category)
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            }
                            PermissionCategory.NETWORK_STATE -> {
                                viewModel.refreshFromSystem()
                            }
                            else -> {
                                val perms = permissionsForCategory(item.category)
                                if (perms.isEmpty()) {
                                    viewModel.refreshFromSystem()
                                } else {
                                    pendingCategory = item.category
                                    multiPermissionLauncher.launch(perms)
                                }
                            }
                        }
                    },
                    onOpenSystemSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        context.startActivity(intent)
                    },
                    onToggleFeature = { enabled ->
                        viewModel.setFeatureEnabled(item.category, enabled)
                    },
                )
            }
        }
    }
}

@Composable
private fun PermissionCategoryCard(
    item: PermissionFeatureItem,
    onRequest: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onToggleFeature: (Boolean) -> Unit,
) {
    val permColor: Color = when (item.grantState) {
        PermissionGrantState.GRANTED -> StudioEmerald
        PermissionGrantState.NOT_REQUESTED -> StudioAmber
        PermissionGrantState.DENIED, PermissionGrantState.REVOKED -> StudioCoral
    }
    val serviceColor: Color = when (item.serviceStatus) {
        CompanionServiceStatus.ACTIVE -> StudioEmerald
        CompanionServiceStatus.SYNC_PAUSED -> StudioAmber
        CompanionServiceStatus.INACTIVE -> StudioTextMuted
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.category.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (item.category.isCameraCore) "Core Camera / Media" else "Optional IoT Companion",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = item.featureEnabledByUser,
                    onCheckedChange = onToggleFeature,
                )
            }

            Text(
                text = item.category.purpose,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioStatusChip(label = item.grantState.label, color = permColor)
                StudioStatusChip(label = item.serviceStatus.label, color = serviceColor)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.grantState != PermissionGrantState.GRANTED) {
                    FilledTonalButton(onClick = onRequest) {
                        Text(
                            if (item.category == PermissionCategory.NOTIFICATION_ACCESS) {
                                "Open Notification Access"
                            } else {
                                "Request Permission"
                            },
                        )
                    }
                }
                OutlinedButton(onClick = onOpenSystemSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("App Settings")
                }
            }
        }
    }
}

private fun permissionsForCategory(category: PermissionCategory): Array<String> = when (category) {
    PermissionCategory.CAMERA -> arrayOf(Manifest.permission.CAMERA)
    PermissionCategory.MICROPHONE -> arrayOf(Manifest.permission.RECORD_AUDIO)
    PermissionCategory.LOCATION -> arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    PermissionCategory.BACKGROUND_LOCATION ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    PermissionCategory.MEDIA_ACCESS -> when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    PermissionCategory.FOREGROUND_SERVICE ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyArray()
        }
    PermissionCategory.NOTIFICATION_ACCESS,
    PermissionCategory.NETWORK_STATE,
    -> emptyArray()
}
