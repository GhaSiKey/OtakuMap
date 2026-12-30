package com.gaoshiqi.otakumap.glide

import org.junit.Assert.assertEquals
import org.junit.Test

class BangumiImageUrlTest {
    @Test
    fun upgradesLegacyCoverAndPreservesRawPathAndQuery() {
        val path = "/pic/cover/l/a%20b.jpg?size=2&next=http%3A%2F%2Ftest#frame"
        assertEquals("https://lain.bgm.tv$path", upgradeBangumiImageUrl("http://lain.bgm.tv$path"))
        assertEquals("https://lain.bgm.tv$path", upgradeBangumiImageUrl("http://lain.bgm.tv:80$path"))
        assertEquals("https://LAIN.BGM.TV$path", upgradeBangumiImageUrl("HTTP://LAIN.BGM.TV$path"))
    }

    @Test
    fun leavesOtherHostsLocalFilesAndHttpsAlone() {
        listOf(
            "https://lain.bgm.tv/pic/a.jpg", "https://image.anitabi.cn/a.jpg?plan=h160",
            "http://lain.bgm.tv.example.org/a", "http://lain.bgm.tv@other.example/a",
            "http://example.org/?url=http://lain.bgm.tv/pic/", "http://lain.bgm.tv:8080/a",
            "content://media/external/images/1", "/photos/local.jpg", ""
        ).forEach { assertEquals(it, upgradeBangumiImageUrl(it)) }
    }
}
