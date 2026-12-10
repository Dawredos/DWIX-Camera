package com.dwixlabs.camera.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.dwixlabs.camera.core.network.protocol.LocationUpdateDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Lokasi dari LocationManager bawaan Android: tanpa Google Play Services. */
@Singleton
class LocationSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun fetchSingleLocationFix(deviceId: String): Result<LocationUpdateDto> {
        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("Location permission has not been granted."))
        }
        val manager = context.getSystemService(LocationManager::class.java)
            ?: return Result.failure(IllegalStateException("Location service unavailable."))
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        // Urutan: jaringan (cepat, hemat baterai) lalu GPS bila izin akurat ada.
        val providers = buildList {
            add(LocationManager.NETWORK_PROVIDER)
            if (fine) add(LocationManager.GPS_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

        val fix = providers.firstNotNullOfOrNull { provider ->
            withTimeoutOrNull(FIX_TIMEOUT_MS) { currentLocation(manager, provider) }
        } ?: providers.firstNotNullOfOrNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            ?: return Result.failure(IllegalStateException("Location provider returned no fix."))

        return Result.success(
            LocationUpdateDto(
                locationId = UUID.randomUUID().toString(),
                deviceId = deviceId,
                latitude = fix.latitude,
                longitude = fix.longitude,
                accuracyMeters = fix.accuracy,
                altitudeMeters = if (fix.hasAltitude()) fix.altitude else null,
                provider = fix.provider?.uppercase() ?: "UNKNOWN",
                recordedAt = fix.time.takeIf { it > 0 } ?: System.currentTimeMillis(),
            ),
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            val executor = Executor { it.run() }
            runCatching {
                LocationManagerCompat.getCurrentLocation(manager, provider, signal, executor) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }

    private companion object {
        const val FIX_TIMEOUT_MS = 15_000L
    }
}
