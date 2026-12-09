package com.dwixlabs.camera.feature.remotesession

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.dwixlabs.camera.core.network.protocol.RtcSessionRequestDto
import com.dwixlabs.camera.core.service.DwixAgentForegroundService
import com.dwixlabs.camera.core.webrtc.AgentWebRtcManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Requests official Android MediaProjection consent before starting an authorized screen-sharing session.
 */
@AndroidEntryPoint
class MediaProjectionConsentActivity : ComponentActivity() {

    @Inject lateinit var webRtcManager: AgentWebRtcManager

    private var pendingSessionId: String = ""
    private var pendingDeviceId: String = ""

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            DwixAgentForegroundService.start(this, "SCREEN")
            lifecycleScope.launch {
                // startForegroundService bersifat async; getMediaProjection butuh FGS tipe mediaProjection sudah aktif.
                if (!DwixAgentForegroundService.awaitRunning()) {
                    finish()
                    return@launch
                }
                webRtcManager.startAuthorizedScreenShareSession(
                    request = RtcSessionRequestDto(
                        sessionId = pendingSessionId,
                        deviceId = pendingDeviceId,
                        sessionType = "SCREEN",
                    ),
                    mediaProjectionPermissionIntent = data,
                )
                finish()
            }
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingSessionId = intent.getStringExtra(EXTRA_SESSION_ID).orEmpty()
        pendingDeviceId = intent.getStringExtra(EXTRA_DEVICE_ID).orEmpty()
        val mgr = getSystemService(MediaProjectionManager::class.java)
        if (mgr == null || pendingSessionId.isBlank() || pendingDeviceId.isBlank()) {
            finish()
            return
        }
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    companion object {
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_DEVICE_ID = "extra_device_id"
    }
}
