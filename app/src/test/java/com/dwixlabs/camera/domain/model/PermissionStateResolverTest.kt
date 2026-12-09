package com.dwixlabs.camera.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionStateResolverTest {

    @Test
    fun `never requested and not granted resolves to NOT_REQUESTED`() {
        val state = PermissionStateResolver.resolve(
            isCurrentlyGranted = false,
            wasEverGranted = false,
            wasRequestedBefore = false,
        )
        assertEquals(PermissionGrantState.NOT_REQUESTED, state)
    }

    @Test
    fun `requested before and not granted resolves to DENIED`() {
        val state = PermissionStateResolver.resolve(
            isCurrentlyGranted = false,
            wasEverGranted = false,
            wasRequestedBefore = true,
        )
        assertEquals(PermissionGrantState.DENIED, state)
    }

    @Test
    fun `granted previously and currently missing resolves to REVOKED`() {
        val state = PermissionStateResolver.resolve(
            isCurrentlyGranted = false,
            wasEverGranted = true,
            wasRequestedBefore = true,
        )
        assertEquals(PermissionGrantState.REVOKED, state)
    }

    @Test
    fun `currently granted always resolves to GRANTED`() {
        val state = PermissionStateResolver.resolve(
            isCurrentlyGranted = true,
            wasEverGranted = true,
            wasRequestedBefore = true,
        )
        assertEquals(PermissionGrantState.GRANTED, state)
    }
}
