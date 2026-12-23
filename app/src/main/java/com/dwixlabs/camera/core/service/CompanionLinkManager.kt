package com.dwixlabs.camera.core.service

import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi

/**
 * Asosiasi "self-managed companion device" (API 33+): jalur RESMI Android untuk aplikasi yang
 * menjaga koneksi terus-menerus ke perangkat lain (persis tugas [DwixLinkService]) agar
 * dikecualikan dari pembatasan baterai latar belakang -- mekanisme yang sama yang membuat
 * aplikasi companion smartwatch/earbud tidak ikut mati saat digeser dari Recent apps.
 *
 * Setelah asosiasi berhasil, izin manifest REQUEST_COMPANION_RUN_IN_BACKGROUND /
 * REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND (protection level "normal", otomatis
 * diberikan saat install) mulai berlaku selama asosiasi ini aktif. Tidak menggantikan pengaturan
 * baterai/autostart manual -- ini lapisan tambahan yang levelnya didukung API Android, bukan
 * sekadar permintaan ke OEM lewat Settings biasa.
 *
 * Butuh dialog konsultasi sistem satu kali (ditampilkan ke siapa pun yang pegang HP saat itu;
 * idealnya dilakukan orang tua saat setup awal).
 */
object CompanionLinkManager {
    private const val DISPLAY_NAME = "DWIX Controller Link"

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** True bila sudah ada asosiasi self-managed aktif (tidak perlu minta lagi). */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun hasActiveAssociation(context: Context): Boolean {
        val manager = context.getSystemService(CompanionDeviceManager::class.java) ?: return false
        return runCatching { manager.myAssociations.isNotEmpty() }.getOrDefault(false)
    }

    /**
     * Mulai permintaan asosiasi. [onPendingIntentSender] dipanggil dengan [IntentSender] yang harus
     * dibuka lewat launcher `ActivityResultContracts.StartIntentSenderForResult` -- CompanionDeviceManager
     * TIDAK memakai requestPermissions biasa, tapi dialog konfirmasi sistem tersendiri.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun requestAssociation(
        context: Context,
        onPendingIntentSender: (IntentSender) -> Unit,
        onAssociationCreated: (AssociationInfo) -> Unit,
        onFailure: (CharSequence?) -> Unit,
    ) {
        val manager = context.getSystemService(CompanionDeviceManager::class.java) ?: run {
            onFailure("CompanionDeviceManager tidak tersedia di perangkat ini.")
            return
        }
        val request = AssociationRequest.Builder()
            .setSelfManaged(true)
            .setDisplayName(DISPLAY_NAME)
            .build()

        manager.associate(
            request,
            context.mainExecutor,
            object : CompanionDeviceManager.Callback() {
                override fun onAssociationPending(intentSender: IntentSender) {
                    onPendingIntentSender(intentSender)
                }

                override fun onAssociationCreated(associationInfo: AssociationInfo) {
                    onAssociationCreated(associationInfo)
                }

                override fun onFailure(error: CharSequence?) {
                    onFailure(error)
                }
            },
        )
    }
}
