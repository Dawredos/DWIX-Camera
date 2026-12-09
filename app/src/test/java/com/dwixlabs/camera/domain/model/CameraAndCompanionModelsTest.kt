package com.dwixlabs.camera.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraAndCompanionModelsTest {

    @Test
    fun `camera core categories are separated from optional IoT companion categories`() {
        assertTrue(PermissionCategory.CAMERA.isCameraCore)
        assertTrue(PermissionCategory.MICROPHONE.isCameraCore)
        assertTrue(PermissionCategory.MEDIA_ACCESS.isCameraCore)

        assertFalse(PermissionCategory.LOCATION.isCameraCore)
        assertFalse(PermissionCategory.BACKGROUND_LOCATION.isCameraCore)
        assertFalse(PermissionCategory.NOTIFICATION_ACCESS.isCameraCore)
        assertFalse(PermissionCategory.FOREGROUND_SERVICE.isCameraCore)
    }

    @Test
    fun `storage summary computes used bytes safely`() {
        val summary = StorageSummary(totalBytes = 100L, availableBytes = 40L)
        assertEquals(60L, summary.usedBytes)

        val clamped = StorageSummary(totalBytes = 50L, availableBytes = 80L)
        assertEquals(0L, clamped.usedBytes)
    }
}
