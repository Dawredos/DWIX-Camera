package com.dwixlabs.camera.feature.connectivity

import android.content.ActivityNotFoundException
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
