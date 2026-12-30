package com.gaoshiqi.camera.util

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.system.Os
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.camera.ComparisonPhotoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ComparisonPhotoWriterTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val folder = TemporaryFolder(context.cacheDir)

    private val dayMs = TimeUnit.DAYS.toMillis(1)
    private val now = System.currentTimeMillis() / 1000L * 1000L
    private val manager = newManager()
    private fun newManager() = PhotoManager(object : ContextWrapper(context) {
        override fun getFilesDir(): File = folder.root
    })
    private val directory get() = File(folder.root, "camera_photos")
    private val composed = Bitmap.createBitmap(24, 32, Bitmap.Config.ARGB_8888)
    private val original = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)

    @Test
    fun saveRemovesOnlyStaleOwnedDirectFiles() = runBlocking(Dispatchers.IO) {
        folder.newFolder("camera_photos")
        val old = staged()
        val current = staged(prefix = ".comparison-IMG_20240101_120000_")
        val nested = File(directory, "IMG_20240101_120000_1.tmp").apply { mkdir() }
        val inside = staged(parent = nested)
        assertTrue(nested.setLastModified(now - 2 * dayMs))
        val keep = listOf(
            "IMG_20240101_120000.jpg", "IMG_20240101_120000_1_original.jpg", "other.tmp",
            "IMG_20240101_120000_other.tmp", "IMG_20240101_120000_01.tmp", "IMG_20240230_120000_2.tmp",
            "IMG_20240101_120000_9999999999999999999.tmp", ".comparison-unrelated.tmp"
        ).map { name ->
            File(directory, name).apply {
                writeText("keep")
                assertTrue(setLastModified(now - 2 * dayMs))
            }
        }

        assertPair(manager.saveComparison(composed, original))
        assertFalse(old.exists())
        assertFalse(current.exists())
        assertTrue(inside.exists())
        keep.forEach { assertEquals(it.name, "keep", it.readText()) }
    }

    @Test
    fun expiryUsesFileTimeAndScansAreThrottledAcrossManagersByElapsedTime() {
        folder.newFolder("camera_photos")
        val expired = staged(modified = now - dayMs - 1000L)
        val boundary = staged(modified = now - dayMs)
        val fresh = staged(modified = now)
        val future = staged(modified = now + dayMs)
        val unknown = staged(modified = 0L)
        manager.cleanStaleTemps(now, 0L)
        assertFalse(expired.exists())
        val next = staged()
        val other = newManager()
        other.cleanStaleTemps(now + 3 * dayMs, 1L)
        assertTrue(listOf(boundary, fresh, future, unknown, next).all { it.exists() })
        other.cleanStaleTemps(now - dayMs, TimeUnit.HOURS.toMillis(1))
        assertTrue(next.exists())
        other.cleanStaleTemps(now + 1000L, TimeUnit.HOURS.toMillis(2))
        assertFalse(boundary.exists())
        assertFalse(next.exists())
        assertTrue(listOf(fresh, future, unknown).all { it.exists() })
    }

    @Test
    fun cleanupSkipsSymbolicAndHardLinks() {
        folder.newFolder("camera_photos")
        val target = staged(parent = folder.root)
        val symbolic = File(directory, "IMG_20240101_120000_1.tmp")
        Os.symlink(target.path, symbolic.path)
        // Android can deny link(2) in app sandboxes. Exercise the actual lstat predicate
        // with the mode of a real staged file and a simulated second hard link.
        val mode = Os.lstat(target.path).st_mode
        assertTrue(PhotoManager.isSingleRegularFile(mode, 1L))
        assertFalse(PhotoManager.isSingleRegularFile(mode, 2L))
        val stale = staged()
        manager.cleanStaleTemps(now + 2 * dayMs)
        assertFalse(stale.exists())
        assertTrue(OsConstants.S_ISLNK(Os.lstat(symbolic.path).st_mode))
        assertTrue(target.exists())
    }

    @Test
    fun cleanupNeverFollowsLinkedPhotoDirectory() {
        val outside = folder.newFolder("other")
        val stale = staged(parent = outside)
        Os.symlink(outside.path, directory.path)
        try {
            manager.cleanStaleTemps()
            assertTrue(stale.exists())
        } finally {
            Os.remove(directory.path)
        }
    }

    @Test
    fun deletionFailureDoesNotBlockGalleryAndIsRetriedLater() {
        folder.newFolder("camera_photos")
        val stale = staged()
        val jpeg = File(directory, "old.jpg").apply { writeText("keep") }
        val mode = Os.lstat(directory.path).st_mode
        Os.chmod(directory.path, OsConstants.S_IRUSR or OsConstants.S_IXUSR)
        try {
            assertEquals(jpeg.path, manager.getAllPhotos().single().uri)
            assertTrue(stale.exists())
        } finally {
            Os.chmod(directory.path, mode)
        }
        manager.cleanStaleTemps(now, Long.MAX_VALUE)
        assertFalse(stale.exists())
        assertEquals("keep", jpeg.readText())
    }

    @Test
    fun concurrentCleanupSkipsBothStagedFilesEvenAfterClockJump() = runBlocking(Dispatchers.IO) {
        val ready = CountDownLatch(1)
        val release = CountDownLatch(1)
        val writer = ComparisonPhotoWriter(directory, compress = { bitmap, stream ->
            if (bitmap === original) {
                ready.countDown()
                assertTrue(release.await(10, TimeUnit.SECONDS))
            }
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        })
        val save = async { writer.save(composed, original) }
        try {
            assertTrue(ready.await(10, TimeUnit.SECONDS))
            manager.cleanStaleTemps(now + 2 * dayMs)
            val pending = directory.listFiles()!!
            assertEquals(2, pending.size)
            assertTrue(pending.all { it.name.startsWith(".comparison-") && ComparisonPhotoWriter.isStagingName(it.name) })
        } finally {
            release.countDown()
        }
        assertPair(save.await())
        val stale = staged()
        assertEquals(2, manager.getPhotoCount())
        assertFalse(stale.exists())
    }

    private fun staged(
        parent: File = directory,
        prefix: String = "IMG_20240101_120000_",
        modified: Long = now - 2 * dayMs
    ): File = File.createTempFile(prefix, ".tmp", parent).apply {
        assertTrue(setLastModified(modified))
    }

    @Test
    fun concurrentSavesPublishTwoDistinctDecodablePairs() = runBlocking(Dispatchers.IO) {
        val results = List(2) { async { manager.saveComparison(composed, original) } }.awaitAll()
        results.forEach { assertPair(it) }
        val paths = results.flatMap { listOf(it.composedPhotoPath, it.originalPhotoPath) }.toSet()
        assertEquals(4, paths.size)
        assertEquals(paths, manager.getAllPhotos().map { it.uri }.toSet())
        assertEquals(4, manager.getPhotoCount())
        assertEquals(4, directory.listFiles()!!.size)
    }

    @Test
    fun falseWithPartialOutputAndTrueWithEmptyOutputBothFail() = runBlocking(Dispatchers.IO) {
        expectFailure(ComparisonPhotoWriter(directory, compress = { _, stream ->
            stream.write(1)
            false
        }))
        assertEmptyDirectory()
        expectFailure(ComparisonPhotoWriter(directory, compress = { _, _ -> true }))
        assertEmptyDirectory()
    }

    @Test
    fun secondWriteFailsWithoutPublishingThenSameBitmapsCanBeRetried() = runBlocking(Dispatchers.IO) {
        val old = manager.saveComparison(composed, original)
        val before = directory.listFiles()!!.associate { it.name to it.readBytes().toList() }
        var failOriginal = true
        val writer = ComparisonPhotoWriter(directory, compress = { bitmap, stream ->
            if (bitmap === original && failOriginal) {
                assertEquals(2, manager.getPhotoCount())
                stream.write(1)
                throw IOException("Interrupted second write")
            }
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        })
        expectFailure(writer)
        assertEquals(before, directory.listFiles()!!.associate { it.name to it.readBytes().toList() })

        failOriginal = false
        val retry = writer.save(composed, original)
        assertPair(old)
        assertPair(retry)
        assertEquals(4, manager.getPhotoCount())
        assertEquals(4, directory.listFiles()!!.size)
    }

    @Test
    fun secondRenameFailureRollsBackFirstPhotoAndBothTemporaryFiles() = runBlocking(Dispatchers.IO) {
        val writer = ComparisonPhotoWriter(directory, rename = { temp, target ->
            !target.name.endsWith("_original.jpg") && temp.renameTo(target)
        })
        expectFailure(writer)
        assertEmptyDirectory()
    }

    @Test
    fun existingOriginalIsNeitherReplacedNorDeletedDuringRollback() = runBlocking(Dispatchers.IO) {
        lateinit var existing: File
        val writer = ComparisonPhotoWriter(directory, rename = { temp, target ->
            if (target.name.endsWith("_comparison.jpg")) {
                existing = File(directory, target.name.removeSuffix("_comparison.jpg") + "_original.jpg")
                existing.writeText("keep me")
            }
            temp.renameTo(target)
        })
        expectFailure(writer)
        assertEquals(existing, directory.listFiles()!!.single())
        assertEquals("keep me", existing.readText())
    }

    @Test
    fun cancellationDuringEitherRenameRollsBackEntirePair() = runBlocking(Dispatchers.IO) {
        for (suffix in listOf("_comparison.jpg", "_original.jpg")) {
            val task = launch {
                val writer = ComparisonPhotoWriter(directory, rename = { temp, target ->
                    val renamed = temp.renameTo(target)
                    if (target.name.endsWith(suffix)) cancel()
                    renamed
                })
                writer.save(composed, original)
                fail("Cancellation must propagate")
            }
            task.join()
            assertTrue(task.isCancelled)
            assertEmptyDirectory()
        }
    }

    private suspend fun expectFailure(writer: ComparisonPhotoWriter) {
        try {
            writer.save(composed, original)
            fail("Expected save to throw IOException")
        } catch (_: IOException) {
            // Expected; callers verify both the gallery and the on-disk contents.
        }
    }

    private fun assertEmptyDirectory() {
        assertEquals(0, manager.getPhotoCount())
        assertTrue(directory.listFiles()!!.isEmpty())
    }

    private fun assertPair(result: ComparisonPhotoResult) {
        val comparison = File(result.composedPhotoPath)
        val source = File(requireNotNull(result.originalPhotoPath))
        assertEquals(directory, comparison.parentFile)
        assertEquals(directory, source.parentFile)
        assertTrue(comparison.name.startsWith("IMG_"))
        assertTrue(comparison.name.endsWith("_comparison.jpg"))
        assertEquals(comparison.name.removeSuffix("_comparison.jpg") + "_original.jpg", source.name)
        assertJpeg(comparison, composed)
        assertJpeg(source, original)
    }

    private fun assertJpeg(file: File, expected: Bitmap) {
        val options = BitmapFactory.Options()
        val decoded = requireNotNull(BitmapFactory.decodeFile(file.absolutePath, options))
        assertEquals("image/jpeg", options.outMimeType)
        assertEquals(expected.width, decoded.width)
        assertEquals(expected.height, decoded.height)
    }
}
