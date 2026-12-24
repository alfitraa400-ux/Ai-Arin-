package com.example.server

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinPerformanceManagerTest {

    @Test
    fun `auto mode detects Oppo Reno 6 8GB cool profile and 4GB ultra-light profile`() {
        // 4 GB RAM device (~3.8 GB real usable RAM)
        val fourGb = ArinPerformanceManager.resolveForRamGb(ArinPerformanceMode.AUTO, 3.8)
        assertEquals(ArinPerformanceMode.RAM_4_LIGHT, fourGb.effectiveTier)
        assertTrue(fourGb.isUltraLight)
        assertEquals(2, fourGb.spriteSampleSize)
        assertTrue(fourGb.skipPrewarm)
        assertEquals(12 * 1024, fourGb.spriteCacheMaxKb)
        assertEquals(10_000L, fourGb.clockPollIntervalMs)
        assertFalse(fourGb.enableIdleSway)

        // Oppo Reno 6 "8+8 GB" (~7.6 GB real physical RAM)
        val reno6 = ArinPerformanceManager.resolveForRamGb(ArinPerformanceMode.AUTO, 7.6)
        assertEquals(ArinPerformanceMode.RAM_8_COOL, reno6.effectiveTier)
        assertFalse(reno6.isUltraLight)
        assertEquals(1, reno6.spriteSampleSize)
        assertTrue(reno6.prewarmCoreOnly)
        assertFalse(reno6.skipPrewarm)
        assertEquals(32 * 1024, reno6.spriteCacheMaxKb)
        assertTrue(reno6.useRgb565Sprites)
        assertFalse(reno6.enableIdleParticles)
    }

    @Test
    fun `manual override and config store persistence work accurately`() {
        val forcedLight = ArinPerformanceManager.resolveForRamGb(ArinPerformanceMode.RAM_4_LIGHT, 8.0)
        assertEquals(ArinPerformanceMode.RAM_4_LIGHT, forcedLight.effectiveTier)
        assertTrue(forcedLight.isUltraLight)

        val context: Context = ApplicationProvider.getApplicationContext()
        val store = ArinClientConfigStore(context)
        store.save(ArinClientConfig(performanceMode = ArinPerformanceMode.RAM_4_LIGHT))
        assertEquals(ArinPerformanceMode.RAM_4_LIGHT, store.load().performanceMode)

        store.save(ArinClientConfig(performanceMode = ArinPerformanceMode.RAM_8_COOL))
        assertEquals(ArinPerformanceMode.RAM_8_COOL, store.load().performanceMode)
    }
}
