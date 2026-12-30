package com.gaoshiqi.camera.comparison

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class ComparisonImagesTest {
    private val fixtures = ComparisonFixtures()
    @get:Rule val folder = fixtures.folder
    private val images = ComparisonImages(fixtures.context)

    @Test
    fun correctsAllExifOrientationsBeforeCropping() = runBlocking {
        // Expected quadrant order, left to right then top to bottom, after orienting the JPEG.
        val expected = listOf("RGBY", "GRYB", "YBGR", "BYRG", "RBGY", "BRYG", "YGBR", "GYRB")
        for ((index, quadrants) in expected.withIndex()) {
            val photo = fixtures.jpeg(orientation = index + 1)
            val originalBytes = photo.readBytes()
            val image = images.gallery(fixtures.uri(photo))
            assertEquals(if (index < 4) 160 else 96, image.width)
            assertEquals(if (index < 4) 96 else 160, image.height)
            assertEquals("EXIF ${index + 1}", quadrants, colors(image))
            assertTrue(originalBytes.contentEquals(photo.readBytes()))
        }
        assertEquals("RGBY", colors(images.gallery(fixtures.uri(fixtures.jpeg()))))
    }

    @Test
    fun boundsBothDimensionsWithoutLosingOriginalAspectOrRecyclingPreviousImages() = runBlocking {
        val tall = fixtures.jpeg(384, 8192)
        val wide = fixtures.jpeg(8192, 384)
        val first = images.gallery(fixtures.uri(tall))
        val second = images.gallery(fixtures.uri(wide))
        for (bitmap in listOf(first, second)) {
            assertEquals(Bitmap.Config.ARGB_8888, bitmap.config)
            assertTrue(bitmap.width <= 1920 && bitmap.height <= 1920)
            assertTrue(bitmap.byteCount <= 1920 * 1920 * 4)
            assertFalse(bitmap.isRecycled)
            assertEquals("RGBY", colors(bitmap))
        }
        assertTrue(abs(first.width * 8192f / first.height - 384) < 6)
        assertTrue(abs(second.height * 8192f / second.width - 384) < 6)
        val uri = fixtures.uri(fixtures.jpeg(2048, 1536, 6)).toString()
        val ref = images.reference(uri)
        val cover = images.cover(uri)
        assertTrue(ref.width <= 1280 && ref.height <= 1280)
        assertTrue(cover.width <= 240 && cover.height <= 320)
        assertEquals("BRYG", colors(ref))
        assertEquals("BRYG", colors(cover))
        assertEquals("RGBY", colors(first))
    }

    private fun colors(bitmap: Bitmap): String {
        val palette = mapOf('R' to Color.RED, 'G' to Color.GREEN, 'B' to Color.BLUE, 'Y' to Color.YELLOW)
        return (0..3).map { i ->
            val pixel = bitmap.getPixel(bitmap.width * (1 + i % 2 * 2) / 4, bitmap.height * (1 + i / 2 * 2) / 4)
            palette.entries.single { (_, color) ->
                abs(Color.red(pixel) - Color.red(color)) < 30 && abs(Color.green(pixel) - Color.green(color)) < 30 &&
                    abs(Color.blue(pixel) - Color.blue(color)) < 30
            }.key
        }.joinToString("")
    }
}
