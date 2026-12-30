package com.gaoshiqi.camera.util

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BitmapComposerTest {
    private val metadata = PolaroidMetadata("Point", "Subject", "1", 35.6, 139.7)

    @Test
    fun subtitlePrefixesOnlyNumericEpisodesAndPreservesLabels() {
        fun subtitle(episode: String?) = BitmapComposer.buildSubtitleText(
            metadata.copy(episode = episode, lat = 0.0, lng = 0.0)
        )
        assertEquals("EP007", subtitle(" 007 "))
        for (label in listOf("EP10", "ep2", "OP", "OP1", "ED", "MV", "EP10 ED", "10.5", "SP 01")) {
            assertEquals(label, subtitle("  $label\t"))
        }
        for (missing in listOf(null, "", " \t", " null ", "NULL")) {
            assertEquals("", subtitle(missing))
        }
    }

    @Test
    fun subtitleOmitsSeparatorWhenEpisodeIsMissing() {
        val coordinates = "%.2f°N %.2f°E".format(metadata.lat, metadata.lng)
        assertEquals(coordinates, BitmapComposer.buildSubtitleText(metadata.copy(episode = " null ")))
        assertEquals("EP1 · $coordinates", BitmapComposer.buildSubtitleText(metadata))
        assertEquals("EP10 ED · $coordinates", BitmapComposer.buildSubtitleText(metadata.copy(episode = " EP10 ED ")))
    }

    @Test
    fun repeatedCompositionKeepsExactSizeImmutableInputsUsable() {
        // 400px 拍立得去掉左右边距后，与 320px 竖拼使用相同的 320 × 180 图块。
        val shared = quadrants(320, 180)
        val cover = immutableBitmap(120, 160) { _, _ -> Color.CYAN }
        assertFalse(shared.isMutable)
        assertFalse(cover.isMutable)

        repeat(3) {
            val vertical = BitmapComposer.composeVertically(shared, shared, targetWidth = 320)
            assertEquals(Color.RED, vertical.getPixel(20, 20))
            assertEquals(Color.YELLOW, vertical.getPixel(300, 340))
            assertFalse(shared.isRecycled)

            val card = BitmapComposer.composePolaroidStyle(shared, shared, cover, metadata, targetWidth = 400)
            assertEquals(400, card.width)
            assertEquals(628, card.height)
            assertEquals(Color.RED, card.getPixel(80, 80))
            assertEquals(Color.YELLOW, card.getPixel(320, 370))
            assertEquals(Color.CYAN, card.getPixel(120, 498))
            assertFalse(shared.isRecycled)
            assertFalse(cover.isRecycled)
            assertEquals(Color.RED, shared.getPixel(0, 0))
            assertEquals(Color.CYAN, cover.getPixel(0, 0))
        }
    }

    @Test
    fun verticalCenterCropsWideCameraAndTallReferenceBeforeScaling() {
        // 只保留居中的 16 × 9 色块，任意偏向一侧或直接拉伸都会露出黑边。
        val wide = immutableBitmap(32, 9) { x, _ ->
            if (x in 8..23) Color.GREEN else Color.BLACK
        }
        val tall = immutableBitmap(16, 17) { _, y ->
            if (y in 4..12) Color.BLUE else Color.BLACK
        }

        val result = BitmapComposer.composeVertically(wide, tall, targetWidth = 160)
        assertEquals(160, result.width)
        assertEquals(180, result.height)
        assertEquals(Color.GREEN, result.getPixel(8, 45))
        assertEquals(Color.GREEN, result.getPixel(151, 45))
        assertEquals(Color.BLUE, result.getPixel(80, 98))
        assertEquals(Color.BLUE, result.getPixel(80, 171))
    }

    @Test
    fun defaultVerticalMirrorsOnlyCameraAndStandaloneMirrorPreservesOriginalSize() {
        val shared = quadrants(32, 18)
        val result = BitmapComposer.composeVertically(shared, shared, mirrorCamera = true)
        assertEquals(1080, result.width)
        assertEquals(1214, result.height)
        assertEquals(Color.GREEN, result.getPixel(0, 0))
        assertEquals(Color.RED, result.getPixel(1079, 0))
        assertEquals(Color.YELLOW, result.getPixel(0, 606))
        assertEquals(Color.BLUE, result.getPixel(1079, 606))
        assertEquals(Color.RED, result.getPixel(0, 607))
        assertEquals(Color.GREEN, result.getPixel(1079, 607))
        assertEquals(Color.BLUE, result.getPixel(0, 1213))
        assertEquals(Color.YELLOW, result.getPixel(1079, 1213))

        val original = BitmapComposer.mirrorBitmap(shared)
        assertNotSame(shared, original)
        assertEquals(32, original.width)
        assertEquals(18, original.height)
        assertEquals(Color.GREEN, original.getPixel(0, 0))
        assertEquals(Color.BLUE, original.getPixel(31, 17))
        assertEquals(Color.RED, shared.getPixel(0, 0))
    }

    @Test
    fun defaultPolaroidKeepsRoundedFrameGapAndUnmirroredCenterCroppedCover() {
        val shared = quadrants(32, 18)
        val cover = immutableBitmap(32, 16) { x, _ ->
            when (x) {
                in 10..15 -> Color.CYAN
                in 16..21 -> Color.MAGENTA
                else -> Color.BLACK
            }
        }
        val card = BitmapComposer.composePolaroidStyle(shared, shared, cover, metadata, mirrorCamera = true)
        val background = 0xFFD4EDDA.toInt()
        assertEquals(1080, card.width)
        assertEquals(1393, card.height)
        assertEquals(background, card.getPixel(39, 300))
        assertEquals(background, card.getPixel(40, 40))
        assertEquals(background, card.getPixel(540, 606))
        assertEquals(background, card.getPixel(1039, 1172))
        assertEquals(background, card.getPixel(540, 1353))
        assertEquals(Color.GREEN, card.getPixel(80, 80))
        assertEquals(Color.RED, card.getPixel(1000, 80))
        assertEquals(Color.YELLOW, card.getPixel(80, 560))
        assertEquals(Color.BLUE, card.getPixel(1000, 560))
        assertEquals(Color.RED, card.getPixel(80, 650))
        assertEquals(Color.YELLOW, card.getPixel(1000, 1130))
        assertEquals(Color.WHITE, card.getPixel(60, 1183))
        assertEquals(Color.CYAN, card.getPixel(75, 1263))
        assertEquals(Color.MAGENTA, card.getPixel(165, 1263))
        assertEquals(Color.WHITE, card.getPixel(180, 1263))
    }

    @Test
    fun polaroidAllowsSameBitmapInAllSlotsAndReuseWithoutCover() {
        val shared = immutableBitmap(120, 160) { _, _ -> Color.MAGENTA }
        val withCover = BitmapComposer.composePolaroidStyle(shared, shared, shared, metadata, targetWidth = 400)
        assertEquals(Color.MAGENTA, withCover.getPixel(120, 498))
        assertFalse(shared.isRecycled)

        val withoutCover = BitmapComposer.composePolaroidStyle(shared, shared, null, metadata, targetWidth = 400)
        assertEquals(withCover.height, withoutCover.height)
        assertEquals(Color.MAGENTA, withoutCover.getPixel(120, 120))
        assertEquals(Color.WHITE, withoutCover.getPixel(120, 420))
        assertEquals(Color.MAGENTA, shared.getPixel(0, 0))
    }

    private fun quadrants(width: Int, height: Int) = immutableBitmap(width, height) { x, y ->
        when {
            y < height / 2 -> if (x < width / 2) Color.RED else Color.GREEN
            else -> if (x < width / 2) Color.BLUE else Color.YELLOW
        }
    }

    private fun immutableBitmap(width: Int, height: Int, colorAt: (Int, Int) -> Int): Bitmap {
        val pixels = IntArray(width * height) { colorAt(it % width, it / width) }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}
