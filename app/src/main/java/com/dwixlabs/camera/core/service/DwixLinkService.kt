package com.dwixlabs.camera.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.dwixlabs.camera.MainActivity
import com.dwixlabs.camera.R
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.network.AgentSocketState
import com.dwixlabs.camera.core.network.AgentWebSocketClient
import com.dwixlabs.camera.core.pairing.PairingStore
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import com.dwixlabs.camera.domain.model.OperatingMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Menjaga koneksi ke Controller tetap hidup (pengganti FCM + WorkManager).
 * Hanya berjalan setelah pairing dan selama opsi "Keep connected" aktif. Satu WebSocket idle,
 * tanpa polling; sinkron berkala mengikuti Operating Mode.
 */
@AndroidEntryPoint
class DwixLinkService : Service() {

    @Inject lateinit var repository: AgentCompanionRepository
    @Inject lateinit var pairingStore: PairingStore
    @Inject lateinit var preferences: CameraPreferencesDataStore
    @Inject lateinit var webSocketClient: AgentWebSocketClient

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var workStarted = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand: pid=${android.os.Process.myPid()} startId=$startId")
        ensureChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(stateText(webSocketClient.state.value)),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else 0,
        )
        val state = pairingStore.current
        Log.i(TAG, "onStartCommand: isPaired=${state.isPaired} keepConnected=${state.keepConnected} relayConfigured=${state.isRelayConfigured}")
        if (!state.isPaired || !state.keepConnected) {
            Log.w(TAG, "onStartCommand: pairing/keepConnected false -> stopSelf (service will NOT run)")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!workStarted) {
            workStarted = true
            startWork()
        }
        return START_STICKY
    }

    private fun startWork() {
        scope.launch {
            pairingStore.state.collect { state ->
                if (!state.isPaired || !state.keepConnected) stopSelf()
            }
        }
        scope.launch {
            repository.ensureConnected()
            while (isActive) {
                val settings = preferences.companionSettings.first()
                if (!settings.syncPaused && webSocketClient.state.value == AgentSocketState.CONNECTED) {
                    runCatching { repository.syncTelemetryNow() }
                    runCatching { repository.syncAuthorizedGalleryNow() }
                }
                delay(syncIntervalMillis(settings.operatingMode))
            }
        }
        registerNetworkCallback()

        // Notifikasi ikut menampilkan status koneksi, jadi mudah dicek dari luar aplikasi.
        scope.launch {
            webSocketClient.state.collect { socketState ->
                Log.i(TAG, "socket state changed -> $socketState")
                runCatching {
                    getSystemService(NotificationManager::class.java)
                        ?.notify(NOTIFICATION_ID, buildNotification(stateText(socketState)))
                }
            }
        }

        // CPU yang tidur saat layar mati menunda ping WebSocket sampai koneksi diputus operator/router.
        // Wake lock parsial dipegang kecuali pada mode hemat daya.
        scope.launch {
            preferences.companionSettings.collect { settings ->
                if (settings.operatingMode == OperatingMode.POWER_SAVING) releaseWakeLock() else acquireWakeLock()
            }
        }

        // Penjaga: bila socket terputus permanen (mis. ditutup relay lalu berhenti mencoba), sambungkan lagi.
        scope.launch {
            while (isActive) {
                delay(WATCHDOG_INTERVAL_MS)
                if (webSocketClient.state.value == AgentSocketState.DISCONNECTED) {
                    runCatching { repository.ensureConnected() }
                }
            }
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DwixCamera:ControllerLink")
            ?.apply {
                setReferenceCounted(false)
                acquire()
            }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    /** Dipanggil saat pengguna menggeser aplikasi dari recent apps: pastikan koneksi tetap dijaga. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.w(TAG, "onTaskRemoved: pid=${android.os.Process.myPid()} isLinkWanted=${isLinkWanted()}")
        if (workStarted) scope.launch { runCatching { repository.ensureConnected() } }
        // Cadangan bila HP mematikan service ini setelah aplikasi digeser dari recent apps.
        if (isLinkWanted()) LinkRestartScheduler.schedule(this, 2_000L)
        super.onTaskRemoved(rootIntent)
    }

    private fun isLinkWanted(): Boolean {
        val s = pairingStore.current
        return s.isPaired && s.keepConnected && s.isRelayConfigured
    }

    private fun stateText(state: AgentSocketState): String = when (state) {
        AgentSocketState.CONNECTED -> "Tersambung ke Controller"
        AgentSocketState.CONNECTING, AgentSocketState.RECONNECTING -> "Menyambung ulang ke Controller…"
        AgentSocketState.DISCONNECTED -> "Terputus, mencoba lagi"
        AgentSocketState.UNCONFIGURED -> "Alamat relay belum diatur"
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                webSocketClient.reconnectNow()
                scope.launch { runCatching { repository.ensureConnected() } }
            }
        }
        networkCallback = callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }
    }

    override fun onDestroy() {
        Log.w(TAG, "onDestroy: pid=${android.os.Process.myPid()} isLinkWanted=${isLinkWanted()}")
        networkCallback?.let { cb ->
            runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        releaseWakeLock()
        // Ikut mati padahal koneksi masih diinginkan (bukan karena unpair / "Keep connected" dimatikan): nyalakan lagi.
        if (isLinkWanted()) LinkRestartScheduler.schedule(this, 5_000L)
        scope.cancel()
        super.onDestroy()
    }

    private fun syncIntervalMillis(mode: OperatingMode): Long = when (mode) {
        OperatingMode.POWER_SAVING -> 60L
        OperatingMode.BALANCED -> 30L
        OperatingMode.REAL_TIME -> 15L
    } * 60_000L

    private fun buildNotification(statusText: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dwix_camera_launcher)
            .setContentTitle("DWIX Camera aktif di latar belakang")
            .setContentText("$statusText • ketuk untuk membuka")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Koneksi Controller", NotificationManager.IMPORTANCE_LOW),
        )
    }

    private companion object {
        const val TAG = "DwixLinkService"
        const val CHANNEL_ID = "dwix_link"
        const val NOTIFICATION_ID = 4400
        const val WATCHDOG_INTERVAL_MS = 60_000L
    }
}
