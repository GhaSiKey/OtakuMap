package com.gaoshiqi.map.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LitePointTest {

    private fun point(cn: String?, name: String, geo: List<Double> = listOf(35.0, 139.0)) =
        LitePoint(id = "p", cn = cn, name = name, image = "https://img", ep = "1", s = "10", geo = geo)

    @Test
    fun displayName_prefersCnThenName() {
        assertEquals("中文", point("中文", "原名").displayName())
        assertEquals("原名", point(null, "原名").displayName())
        assertEquals("原名", point("  ", "原名").displayName())
    }

    /** Anitabi 实际数据（番剧 328609，点位 82a8a1d5）存在 cn 与 name 都为空的情况 */
    @Test
    fun displayName_blankNamesFallBack() {
        val unnamed = point(null, "")
        assertEquals("", unnamed.displayName())
        assertEquals("Unnamed", unnamed.displayName("Unnamed"))
        assertEquals("Unnamed", point("", "   ").displayName("Unnamed"))
        assertEquals("原名", point(null, "原名").displayName("Unnamed"))
    }

    @Test
    fun hasValidGeo_requiresTwoCoordinates() {
        assertTrue(point(null, "a").hasValidGeo())
        assertFalse(point(null, "a", geo = emptyList()).hasValidGeo())
        assertFalse(point(null, "a", geo = listOf(35.0)).hasValidGeo())
    }
}
