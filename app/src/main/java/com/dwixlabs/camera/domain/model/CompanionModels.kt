package com.dwixlabs.camera.domain.model

enum class OperatingMode(
    val label: String,
    val description: String,
) {
    POWER_SAVING(
        label = "Power Saving",
        description = "Reduced synchronization, minimal network usage, and deferred noncritical operations.",
    ),
    BALANCED(
        label = "Balanced",
        description = "Normal IoT synchronization with efficient event-driven updates.",
    ),
    REAL_TIME(
        label = "Real-Time",
        description = "Faster synchronization when actively requested; WebSocket or WebRTC active only when required.",
    ),
}

data class StorageSummary(
    val totalBytes: Long,
    val availableBytes: Long,
) {
    val usedBytes: Long
        get() = (totalBytes - availableBytes).coerceAtLeast(0L)
}

data class IotCompanionSettings(
    val operatingMode: OperatingMode = OperatingMode.BALANCED,
    val syncPaused: Boolean = false,
    val wifiOnlyMediaSync: Boolean = true,
    val onboardingCompleted: Boolean = false,
    /**
     * Saat aktif, foreground service kamera+mic tetap berjalan (notifikasi permanen "Pemantauan aktif")
     * sehingga Controller bisa langsung minta live kapan pun tanpa HP ini perlu dibuka ulang.
     * Hanya bisa dinyalakan secara lokal dari Settings di HP ini, tidak bisa dari Controller.
     */
    val continuousMonitoringEnabled: Boolean = false,
)
