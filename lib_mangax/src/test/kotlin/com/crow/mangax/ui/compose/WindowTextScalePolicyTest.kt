package com.crow.mangax.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowTextScalePolicyTest {
    @Test
    fun `窄窗保持原字号且平板连续放大`() {
        assertEquals(1f, windowTextBoost(320f, 1f), 0.0001f)
        assertEquals(1f, windowTextBoost(600f, 1f), 0.0001f)
        assertEquals(1.05f, windowTextBoost(700f, 1f), 0.0001f)
        assertEquals(1.10f, windowTextBoost(800f, 1f), 0.0001f)
        assertEquals(1.17f, windowTextBoost(1200f, 1f), 0.0001f)
        assertEquals(1.17f, windowTextBoost(1600f, 1f), 0.0001f)
    }

    @Test
    fun `系统大字收敛额外倍率并保留系统字号`() {
        for (width in listOf(320f, 600f, 800f, 1200f)) {
            for (system in listOf(1f, 1.3f, 2f)) {
                val boost = windowTextBoost(width, system)
                assertTrue(boost >= 1f)
                assertTrue(system * boost >= system)
            }
        }
        assertTrue(windowTextBoost(1200f, 2f) < windowTextBoost(1200f, 1f))
        assertEquals(1f, windowTextBoost(Float.NaN, 1f), 0.0001f)
    }

    @Test
    fun `备份中的异常倍率回到安全范围`() {
        assertEquals(1f, safeTextPreference(Float.NaN), 0.0001f)
        assertEquals(1f, safeTextPreference(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0.8f, safeTextPreference(0.1f), 0.0001f)
        assertEquals(1.6f, safeTextPreference(5f), 0.0001f)
        for (scale in listOf(0.9f, 1f, 1.1f, 1.2f)) {
            assertEquals(scale, safeTextPreference(scale), 0.0001f)
        }
    }

    @Test
    fun independentPreferencesUseSystemScaleOnce() {
        val boost = windowTextBoost(1200f, 1.3f)
        val interfaceScale = textDensityScale(1.3f, boost, 1.2f)
        val detailScale = textDensityScale(1.3f, boost, 0.9f)
        assertEquals(1.3f * boost * 1.2f, interfaceScale, 0.0001f)
        assertEquals(1.3f * boost * 0.9f, detailScale, 0.0001f)
        assertTrue(detailScale < interfaceScale)
    }
}
