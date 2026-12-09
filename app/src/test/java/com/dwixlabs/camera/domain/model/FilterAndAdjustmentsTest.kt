package com.dwixlabs.camera.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterAndAdjustmentsTest {

    @Test
    fun `all ten camera filter presets are defined`() {
        assertEquals(10, CameraFilterPreset.entries.size)
    }

    @Test
    fun `filter adjustments neutral check detects modifications`() {
        val neutral = FilterAdjustments()
        assertTrue(neutral.isNeutral)

        val edited = neutral.copy(contrast = 0.25f)
        assertFalse(edited.isNeutral)
    }
}
