package com.gaoshiqi.otakumap.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class AnitabiThumbnailTest {
    @Test
    fun repairsOnlyVerifiedWebpThumbnailFormats() {
        for (path in listOf(
            "points/554779/aeacb502_1798302372385.webp",
            "user/2205/bangumi/554779/points/lf0jn6u-1793630717553.webp"
        )) {
            val base = "https://image.anitabi.cn/$path"
            val fixed = normalizeAnitabiThumbnail("$base&plan=h160")
            assertEquals("$base?plan=h160", fixed)
            assertEquals(fixed, normalizeAnitabiThumbnail(fixed))
        }
    }

    @Test
    fun preservesOtherHostsQueriesFragmentsAndUnsupportedPaths() {
        val path = "points/554779/a.webp&plan=h160"
        val root = "https://image.anitabi.cn/"
        listOf(
            "", "file:///$path", "https://image.anitabi.cn.example/$path", "${root}extra/$path",
            "${root}points/554779/a.jpg&plan=h160", "${root}points/554779/a.webp&plan=h360",
            "${root}points/554779/other.webp?src=a.webp&plan=h160", "${root}points/554779/a#b.webp&plan=h160",
            "${root}points/554779/a.webp?plan=h160&key=abc", "$root$path?sig=abc", "$root$path&other=1"
        ).forEach { assertEquals(it, normalizeAnitabiThumbnail(it)) }
    }
}
