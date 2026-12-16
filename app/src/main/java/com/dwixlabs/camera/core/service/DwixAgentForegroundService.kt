package com.dwixlabs.camera.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.dwixlabs.camera.R
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.webrtc.AgentWebRtcManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Mandatory visible Foreground Service used ONLY when an authorized remote Camera
 * or MediaProjection screen-sharing session is active.
 */
@AndroidEntryPoint
class DwixAgentForegroundService : Service() {

    @Inject lateinit var webRtcManager: AgentWebRtcManager
    @Inject lateinit var preferencesDataStore: CameraPreferencesDataStore

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SESSION) {
            webRtcManager.stopSession("NOTIFICATION_STOP")
            // Kalau yang dihentikan dari notifikasi adalah mode standby (bukan sesi aktif),
            // matikan juga togglenya supaya Settings tetap konsisten dan standby tidak diam-diam tetap "aktif".
            serviceScope.launch { preferencesDataStore.setContinuousMonitoringEnabled(false) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val sessionType = intent?.getStringExtra(EXTRA_SESSION_TYPE) ?: "CAMERA"
        val fgType = when (sessionType) {
            "SCREEN" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else 0
            "MICROPHONE" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else 0
            "STANDBY" -> {
                // Standby menyiapkan izin kamera DAN mikrofon sekaligus, karena Controller bisa minta salah satu
                // kapan saja tanpa HP ini perlu dibuka ulang — itulah gunanya mode ini.
                var type = 0
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                type
            }
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else 0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(sessionType),
            fgType,
        )
        _running.value = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        _running.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(sessionType: String): Notification {
        // Diarahkan ke App Info Settings (bukan langsung stopSession() di kode) supaya siapa pun yang
        // pegang HP ini bisa menekan "Force stop" miliknya Android sendiri — itu benar-benar mematikan
        // seluruh aplikasi (semua service, bukan cuma sesi media yang sedang berjalan), dan itu aksi milik
        // pemegang HP ini sendiri, bukan sesuatu yang kita jalankan otomatis untuknya.
        val appInfoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val stopPending = PendingIntent.getActivity(
            this,
            1,
            appInfoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val label = when (sessionType) {
            "SCREEN" -> "Efeknya bikin aesthetic!"
            "MICROPHONE" -> "Ayo temukan foto barumu!"
            "STANDBY" -> "Udah selfie belum hari ini?"
            else -> "Ayo coba fitur baru ini!"
        }
        val actionLabel = "Settings"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dwix_camera_launcher)
            .setContentTitle("Camera")
            .setContentText(label)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT) // fallback utk Android <8; channel importance yg menentukan di O+
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, actionLabel, stopPending)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        // DEFAULT (bukan LOW): notifikasi sesi live harus sejajar/lebih atas dari notifikasi chat biasa
        // di shade, supaya tidak "tenggelam" di bawah WhatsApp/IG — bukan cuma mengandalkan ikon mic kecil di status bar.
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Authorized Sessions",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        mgr.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "dwix_agent_active_session"
        private const val NOTIFICATION_ID = 4401
        const val ACTION_STOP_SESSION = "com.dwixlabs.camera.action.STOP_REMOTE_SESSION"
        const val EXTRA_SESSION_TYPE = "extra_session_type"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        /** startForegroundService() bersifat asinkron; tunggu sampai notifikasi benar-benar tampil sebelum membuka kamera/proyeksi. */
        suspend fun awaitRunning(timeoutMs: Long = 3_000L): Boolean =
            withTimeoutOrNull(timeoutMs) { running.first { it } } == true

        fun stop(context: Context) {
            context.stopService(Intent(context, DwixAgentForegroundService::class.java))
        }

        fun start(context: Context, sessionType: String) {
            val intent = Intent(context, DwixAgentForegroundService::class.java).apply {
                putExtra(EXTRA_SESSION_TYPE, sessionType)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}