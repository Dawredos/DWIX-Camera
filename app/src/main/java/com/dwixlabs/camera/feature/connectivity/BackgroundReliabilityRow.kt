package com.dwixlabs.camera.feature.connectivity

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dwixlabs.camera.core.service.BackgroundReliability
import com.dwixlabs.camera.core.service.CompanionLinkManager

/**
 * Agar koneksi ke Controller tetap hidup (termasuk setelah restart), HP tidak boleh
 * "menghemat baterai" aplikasi ini. Menampilkan status + tombol ke pengaturan sistem.
 */
@Composable
fun BackgroundReliabilityRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var unrestricted by remember { mutableStateOf(BackgroundReliability.isIgnoringBatteryOptimizations(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        unrestricted = BackgroundReliability.isIgnoringBatteryOptimizations(context)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Auto-start after restart", style = MaterialTheme.typography.titleMedium)
        Text(
            text = if (unrestricted) {
                "Battery optimization is off for this app. The connection restarts automatically after the phone reboots."
            } else {
                "Allow this app to run in the background so the Controller can still reach this phone after a restart."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "If the Controller shows this phone Offline after you swipe the app away from Recent apps, " +
                "turn on Autostart for DWIX Camera and lock the app in Recent apps (hold its card, tap the lock).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!unrestricted) {
                FilledTonalButton(onClick = {
                    try {
                        context.startActivity(BackgroundReliability.requestIgnoreIntent(context))
                    } catch (_: ActivityNotFoundException) {
                        context.startActivity(BackgroundReliability.appDetailsIntent(context))
                    }
                }) { Text("Allow background") }
            }
            TextButton(onClick = {
                if (!BackgroundReliability.openOemAutostartSettings(context)) {
                    context.startActivity(BackgroundReliability.appDetailsIntent(context))
                }
            }) {
                Text("Autostart settings")
            }
        }
    }
}

/**
 * Jalur resmi Android (CompanionDeviceManager, API 33+) supaya DwixLinkService dikecualikan dari
 * pembatasan baterai latar belakang -- mekanisme yang sama yang dipakai aplikasi companion
 * smartwatch/earbud. Satu kali setup, menampilkan dialog konfirmasi sistem.
 */
@Composable
fun CompanionAssociationRow(modifier: Modifier = Modifier) {
    if (!CompanionLinkManager.isSupported()) return
    val context = LocalContext.current

    var associated by remember {
        mutableStateOf(CompanionLinkManager.hasActiveAssociation(context))
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        associated = CompanionLinkManager.hasActiveAssociation(context)
    }

    val launcher: ActivityResultLauncher<IntentSenderRequest> = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            associated = CompanionLinkManager.hasActiveAssociation(context)
        } else {
            errorText = "Pendaftaran dibatalkan."
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Companion device link (disarankan)", style = MaterialTheme.typography.titleMedium)
        Text(
            text = if (associated) {
                "Terdaftar sebagai companion device -- lapisan tambahan ini aktif menjaga koneksi walau aplikasi digeser dari Recent apps."
            } else {
                "Daftarkan aplikasi ini sebagai companion device (jalur resmi Android, sama seperti aplikasi smartwatch) " +
                    "supaya lebih tahan terhadap pembatasan baterai saat digeser dari Recent apps."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!associated) {
            FilledTonalButton(onClick = {
                errorText = null
                CompanionLinkManager.requestAssociation(
                    context = context,
                    onPendingIntentSender = { sender ->
                        launcher.launch(IntentSenderRequest.Builder(sender).build())
                    },
                    onAssociationCreated = { associated = true },
                    onFailure = { error -> errorText = error?.toString() ?: "Gagal mendaftar." },
                )
            }) { Text("Daftarkan sebagai companion device") }
        }
        errorText?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}
