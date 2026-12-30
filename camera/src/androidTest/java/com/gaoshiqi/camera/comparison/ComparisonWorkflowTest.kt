package com.gaoshiqi.camera.comparison

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gaoshiqi.camera.ComparisonPhotoResult
import com.gaoshiqi.camera.comparison.viewmodel.CaptureState
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonCameraIntent
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonCameraViewModel
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonLensFacing
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonScreenState
import com.gaoshiqi.camera.comparison.viewmodel.ReferenceImageState
import com.gaoshiqi.camera.util.ComparisonPhotoWriter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class ComparisonWorkflowTest {
    private val fixtures = ComparisonFixtures()
    @get:Rule val folder = fixtures.folder

    private suspend fun model(
        ref: File,
        cover: String = "",
        save: suspend (Bitmap, Bitmap) -> ComparisonPhotoResult = { _, _ -> error("Unexpected save") }
    ) = withContext(Dispatchers.Main) {
        ComparisonCameraViewModel(fixtures.context, ref.absolutePath, "Station", "Title", cover, "1", 0.0, 0.0, save)
    }

    private suspend fun ComparisonCameraViewModel.send(vararg intents: ComparisonCameraIntent) =
        withContext(Dispatchers.Main) { intents.forEach(::handleIntent) }

    @Test
    fun earlyPickerResultWaitsForReferenceAndDoesNotDependOnCameraReadiness() = runBlocking {
        val reference = fixtures.jpeg()
        val pick = ComparisonCameraIntent.GalleryImageSelected(fixtures.uri(fixtures.jpeg(orientation = 6)))
        // Both events run in one main-thread dispatch: Glide cannot deliver the reference yet.
        val vm = withContext(Dispatchers.Main) {
            model(reference).apply {
                assertSame(ReferenceImageState.Loading, uiState.value.referenceState)
                handleIntent(pick)
            }
        }
        val ready = withTimeout(10000) { vm.uiState.first { it.screenState is ComparisonScreenState.PhotoPreview } }
        val preview = ready.screenState as ComparisonScreenState.PhotoPreview
        assertEquals(96, preview.originalBitmap.width)
        assertEquals(160, preview.originalBitmap.height)
        vm.send(ComparisonCameraIntent.RetakePhoto, ComparisonCameraIntent.TakePhoto)
        assertSame(CaptureState.Idle, vm.uiState.value.captureState)
        assertFalse(vm.uiState.value.canTakePhoto)
    }

    @Test
    fun pendingUriSurvivesReferenceRetryAndMissingPhotoCanBeReselected() = runBlocking {
        val ref = folder.newFile()
        val vm = model(ref)
        withTimeout(10000) {
            vm.uiState.first { it.referenceState is ReferenceImageState.Error }
            val missing = fixtures.uri(File(folder.root, "expired.jpg"))
            vm.send(ComparisonCameraIntent.GalleryImageSelected(missing))
            fixtures.jpeg().copyTo(ref, overwrite = true)
            vm.send(ComparisonCameraIntent.RetryLoadReference)
            val failed = vm.uiState.first { it.captureState is CaptureState.Error }
            assertTrue(failed.referenceState is ReferenceImageState.Success)
            assertEquals(fixtures.context.getString(com.gaoshiqi.camera.R.string.comparison_gallery_failed),
                (failed.captureState as CaptureState.Error).message)
            vm.send(ComparisonCameraIntent.GalleryImageSelected(fixtures.uri(fixtures.jpeg())))
            vm.uiState.first { it.screenState is ComparisonScreenState.PhotoPreview }
            vm.send(ComparisonCameraIntent.RetakePhoto)
        }
    }

    @Test
    fun closingDuringReferenceLoadDiscardsSelectionAndOnlyDeliversOnce() = runBlocking {
        val ref = fixtures.jpeg()
        val pick = ComparisonCameraIntent.GalleryImageSelected(fixtures.uri(fixtures.jpeg()))
        withContext(Dispatchers.Main) {
            val vm = model(ref)
            vm.handleIntent(pick)
            assertFalse(vm.consumeClose())
            vm.handleIntent(ComparisonCameraIntent.NavigateBack)
            vm.handleIntent(pick)
            assertTrue(vm.consumeClose())
            assertFalse(vm.consumeClose())
            assertSame(ComparisonScreenState.Camera, vm.uiState.value.screenState)
            assertSame(CaptureState.Idle, vm.uiState.value.captureState)
        }
    }

    @Test
    fun duplicateSelectionAndSaveAreIgnoredAndRetryUsesTheSamePixels() = runBlocking {
        val attempts = AtomicInteger()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val photos = folder.newFolder("output")
        val writer = ComparisonPhotoWriter(photos)
        val vm = model(fixtures.jpeg(), cover = folder.newFile().absolutePath) { composed, original ->
            if (attempts.incrementAndGet() == 1) {
                started.complete(Unit)
                release.await()
                throw IOException("Simulated write failure")
            }
            writer.save(composed, original)
        }
        withTimeout(15000) {
            vm.uiState.first { it.referenceState is ReferenceImageState.Success }
            val selected = fixtures.jpeg(orientation = 6)
            val select = ComparisonCameraIntent.GalleryImageSelected(fixtures.uri(selected))
            val invalid = ComparisonCameraIntent.GalleryImageSelected(fixtures.uri(folder.newFile()))
            vm.send(select, invalid, ComparisonCameraIntent.SwitchCamera, ComparisonCameraIntent.ConfirmPhoto)
            val preview = vm.uiState.first { it.screenState is ComparisonScreenState.PhotoPreview }
            val pair = preview.screenState as ComparisonScreenState.PhotoPreview
            assertEquals(ComparisonLensFacing.BACK, preview.lensFacing)
            assertEquals(96, pair.originalBitmap.width)
            assertEquals(160, pair.originalBitmap.height)
            assertEquals(1080, pair.composedBitmap.width)
            assertEquals(1393, pair.composedBitmap.height)
            assertEquals(0, attempts.get())
            vm.send(ComparisonCameraIntent.ConfirmPhoto, ComparisonCameraIntent.ConfirmPhoto)
            started.await()
            vm.send(ComparisonCameraIntent.NavigateBack, ComparisonCameraIntent.RetakePhoto, invalid)
            assertSame(CaptureState.Saving, vm.uiState.value.captureState)
            assertEquals(1, attempts.get())
            assertFalse(vm.uiState.value.shouldClose)
            release.complete(Unit)
            val failed = vm.uiState.first { it.captureState is CaptureState.Error }
            assertSame(pair, failed.screenState)
            assertFalse(failed.shouldClose)
            // No new picker grant or recapture should be needed for a retry.
            selected.writeBytes(byteArrayOf())
            vm.send(ComparisonCameraIntent.ConfirmPhoto, ComparisonCameraIntent.ConfirmPhoto)
            val completed = vm.uiState.first { it.shouldClose }
            val saved = completed.captureState as CaptureState.Saved
            assertFalse(completed.screenState is ComparisonScreenState.PhotoPreview)
            assertFalse(completed.referenceState is ReferenceImageState.Success)
            vm.send(ComparisonCameraIntent.ConfirmPhoto, ComparisonCameraIntent.NavigateBack)
            assertEquals(2, attempts.get())
            assertEquals(2, photos.listFiles()!!.size)
            assertEquals(1080, BitmapFactory.decodeFile(saved.composedPhotoPath).width)
            val original = BitmapFactory.decodeFile(saved.originalPhotoPath)
            assertEquals(96, original.width)
            assertEquals(160, original.height)
        }
    }

    @Test
    fun badReferenceCanRetryAndInvalidGallerySelectionCanBeReplaced() = runBlocking {
        val badRef = folder.newFile()
        val vm = model(badRef)
        withTimeout(15000) {
            vm.uiState.first { it.referenceState is ReferenceImageState.Error }
            fixtures.jpeg().copyTo(badRef, overwrite = true)
            vm.send(ComparisonCameraIntent.RetryLoadReference, ComparisonCameraIntent.RetryLoadReference)
            val ready = vm.uiState.first { it.referenceState is ReferenceImageState.Success }
            vm.send(ComparisonCameraIntent.GalleryImageSelected(fixtures.uri(folder.newFile())))
            val failed = vm.uiState.first { it.captureState is CaptureState.Error }
            assertSame(ComparisonScreenState.Camera, failed.screenState)
            val pick = ComparisonCameraIntent.GalleryImageSelected(fixtures.uri(fixtures.jpeg()))
            repeat(3) {
                vm.send(pick)
                val preview = vm.uiState.first { it.screenState is ComparisonScreenState.PhotoPreview }
                assertSame(ready.referenceState, preview.referenceState)
                assertFalse((preview.referenceState as ReferenceImageState.Success).bitmap.isRecycled)
                vm.send(ComparisonCameraIntent.RetakePhoto)
                assertSame(ComparisonScreenState.Camera, vm.uiState.value.screenState)
            }
            vm.send(pick, ComparisonCameraIntent.NavigateBack)
            assertTrue(vm.uiState.value.shouldClose)
            assertSame(ComparisonScreenState.Camera, vm.uiState.value.screenState)
        }
    }
}
