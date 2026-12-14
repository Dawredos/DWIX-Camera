package com.dwixlabs.camera.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.dwixlabs.camera.core.design.cute.CuteCameraTheme
import com.dwixlabs.camera.core.design.cute.CuteColors

/*
 * Nama konstanta lama (Studio*) dipertahankan supaya semua layar (Gallery, Settings, Permissions,
 * Device Connectivity/IoT) otomatis ikut tema pink tanpa mengubah kodenya satu per satu.
 */
val StudioObsidian = CuteColors.BlushTop          // latar layar
val StudioSurface = CuteColors.Cream              // kartu
val StudioSurfaceVariant = CuteColors.BlushMid
val StudioOutline = CuteColors.SoftPink
val StudioAmber = CuteColors.HotPink              // aksen utama (dulu amber)
val StudioCoral = Color(0xFFC2185B)               // peringatan / error (pink tua)
val StudioEmerald = CuteColors.HotPink            // status sukses (pink cerah)
val StudioTextPrimary = CuteColors.Berry
val StudioTextMuted = CuteColors.BerryMuted

/** Tema seluruh aplikasi: Soft Candy Pink (sama dengan layar kamera). */
@Composable
fun DwixCameraTheme(content: @Composable () -> Unit) {
    CuteCameraTheme(content = content)
}
