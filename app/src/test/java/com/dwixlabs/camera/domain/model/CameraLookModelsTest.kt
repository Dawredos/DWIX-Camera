package com.dwixlabs.camera.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraLookModelsTest {

    @Test
    fun `default look is neutral`() {
        assertTrue(CameraLook.None.isNeutral)
        assertEquals("", CameraLook.None.summary)
    }

    @Test
    fun `filter with zero intensity counts as inactive`() {
        val look = CameraLook(filter = CuteFilter.Y2K_CANDY, filterIntensity = 0f)
        assertFalse(look.hasFilter)
        assertTrue(look.isNeutral)
    }

    @Test
    fun `summary joins active filter and effect`() {
        val look = CameraLook(filter = CuteFilter.SOFT_PINK_GLOW, effect = CuteEffect.SPARKLE)
        assertEquals("Soft Pink Glow · Sparkle", look.summary)
        assertFalse(look.isNeutral)
    }

    @Test
    fun `five filters and five effects plus neutral options exist`() {
        assertEquals(6, CuteFilter.entries.size)
        assertEquals(6, CuteEffect.entries.size)
    }

    @Test
    fun `aspect ratios include 1x1 4x5 and 9x16`() {
        val labels = CameraAspectRatio.entries.map { it.label }
        assertTrue(labels.containsAll(listOf("1:1", "4:5", "9:16")))
    }
}
