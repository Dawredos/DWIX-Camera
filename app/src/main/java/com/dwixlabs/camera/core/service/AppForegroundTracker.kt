package com.dwixlabs.camera.core.service

/**
 * Menandai apakah UI aplikasi sedang terlihat.
 * Android 12+ melarang memulai Foreground Service bertipe kamera / mediaProjection dan membuka layar
 * persetujuan dari latar belakang, jadi sesi kamera/layar jarak jauh hanya bisa dimulai saat aplikasi terlihat.
 */
object AppForegroundTracker {
    @Volatile
    var isForeground: Boolean = false
        private set

    private var started = 0

    @Synchronized
    fun onActivityStarted() {
        started++
        isForeground = true
    }

    @Synchronized
    fun onActivityStopped() {
        started = (started - 1).coerceAtLeast(0)
        isForeground = started > 0
    }
}
