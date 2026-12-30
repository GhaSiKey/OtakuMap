package com.gaoshiqi.camera.comparison

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.camera.ComparisonCameraModule
import com.gaoshiqi.camera.ComparisonPhotoData
import com.gaoshiqi.camera.comparison.viewmodel.CaptureState
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonCameraIntent
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonCameraViewModel
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonLensFacing
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonScreenState
import com.gaoshiqi.camera.util.PhotoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Opt in only on a dedicated AVD with both cameras set to emulated. Never open a device camera by default. */
@RunWith(AndroidJUnit4::class)
class VirtualCameraTest {
    private val fixtures = ComparisonFixtures()
    @get:Rule val folder = fixtures.folder

    @Test
    fun captureRetakeSwitchAndSaveOnce() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("emulatedCamera") == "true")
        val context = fixtures.context
        assertEquals("com.gaoshiqi.camera.test", context.packageName)
        assertTrue(android.os.Build.HARDWARE.startsWith("ranchu") || android.os.Build.HARDWARE.startsWith("goldfish"))
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA))
        val data = ComparisonPhotoData(fixtures.jpeg(320, 180).absolutePath, "Point", "Title")
        val contract = ComparisonCameraModule.CaptureContract()
        val manager = PhotoManager(context)
        val previous = manager.getAllPhotos().map { it.uri }.toSet()
        ActivityScenario.launchActivityForResult<ComparisonCameraActivity>(contract.createIntent(context, data)).use { scenario ->
            lateinit var model: ComparisonCameraViewModel
            scenario.onActivity { activity ->
                model = ViewModelProvider(activity)[ComparisonCameraViewModel::class.java]
                val orientation = activity.resources.configuration.orientation
                InstrumentationRegistry.getArguments().getString("expectedOrientation")?.let { expected ->
                    assertEquals(expected, if (orientation == Configuration.ORIENTATION_LANDSCAPE) "landscape" else "portrait")
                }
            }
            fun capture(front: Boolean) {
                // The former test waited for an independent CameraX observer, masking an early
                // enabled shutter. Trigger immediately when the app itself allows the action.
                val frozen = runBlocking {
                    withTimeout(15000) {
                        withContext(Dispatchers.Main) {
                            val ready = model.uiState.first { it.canTakePhoto }
                            assertFalse(ready.isSwitchingCamera)
                            assertTrue(ready.switchFrame == null)
                            assertEquals(front, ready.lensFacing == ComparisonLensFacing.FRONT)
                            model.handleIntent(ComparisonCameraIntent.TakePhoto)
                            model.handleIntent(ComparisonCameraIntent.TakePhoto)
                            requireNotNull((model.uiState.value.captureState as? CaptureState.Composing)?.frame)
                        }
                    }
                }
                val preview = runBlocking {
                    withTimeout(12000) { model.uiState.first { it.screenState is ComparisonScreenState.PhotoPreview } }
                }.screenState as ComparisonScreenState.PhotoPreview
                val frame = preview.originalBitmap
                assertFalse(frame.isRecycled)
                assertTrue(frame.width in 1..1920 && frame.height in 1..1081)
                assertTrue("Unexpected preview size ${frame.width}x${frame.height}",
                    kotlin.math.abs(frame.height - frame.width * 9f / 16f) <= 2f)
                assertEquals(1080, preview.composedBitmap.width)
                assertOrientation(frozen, frame, front)
            }
            capture(front = false)
            scenario.recreate()
            scenario.onActivity {
                assertTrue(model === ViewModelProvider(it)[ComparisonCameraViewModel::class.java])
                model.handleIntent(ComparisonCameraIntent.RetakePhoto)
                model.handleIntent(ComparisonCameraIntent.TakePhoto)
                assertFalse(model.uiState.value.canTakePhoto)
                assertEquals(CaptureState.Idle, model.uiState.value.captureState)
            }
            runBlocking { withTimeout(15000) { model.uiState.first { it.canTakePhoto } } }
            lateinit var previousView: PreviewView
            scenario.onActivity {
                previousView = checkNotNull(it.window.decorView.findPreview())
                model.handleIntent(ComparisonCameraIntent.SwitchCamera)
                model.handleIntent(ComparisonCameraIntent.TakePhoto)
                model.handleIntent(ComparisonCameraIntent.SwitchCamera)
                val switching = model.uiState.value
                assertFalse(switching.canTakePhoto)
                assertTrue(switching.isSwitchingCamera)
                assertTrue(switching.switchFrame != null)
                assertEquals(ComparisonLensFacing.FRONT, switching.lensFacing)
                assertEquals(CaptureState.Idle, switching.captureState)
            }
            capture(front = true)
            scenario.onActivity { assertFalse(previousView.isAttachedToWindow) }
            scenario.onActivity {
                model.handleIntent(ComparisonCameraIntent.ConfirmPhoto)
                model.handleIntent(ComparisonCameraIntent.ConfirmPhoto)
            }
            // Do not ask ActivityScenario to finish before Compose has delivered the save result.
            runBlocking {
                withTimeout(15000) { model.uiState.first { it.captureState is CaptureState.Saved && it.shouldClose } }
            }
            val result = scenario.result
            assertEquals(Activity.RESULT_OK, result.resultCode)
            val saved = requireNotNull(contract.parseResult(result.resultCode, result.resultData))
            val paths = setOf(saved.composedPhotoPath, requireNotNull(saved.originalPhotoPath))
            assertEquals(2, paths.size)
            assertEquals(paths, manager.getAllPhotos().map { it.uri }.toSet() - previous)
            for (path in paths) {
                assertTrue(File(path).length() > 0)
                assertTrue(BitmapFactory.decodeFile(path).width > 0)
                assertTrue(manager.deletePhoto(path))
            }
        }
    }

    // Verify the actual frozen frame, not two snapshots of a moving scene. Front-camera
    // output keeps the pre-existing single horizontal flip relative to the preview.
    private fun assertOrientation(frozen: Bitmap, original: Bitmap, front: Boolean) {
        assertEquals(frozen.width, original.width)
        assertEquals(frozen.height, original.height)
        for (y in 1..5) for (x in 1..7) {
            val px = frozen.width * x / 8
            val py = frozen.height * y / 6
            val sourceX = if (front) frozen.width - 1 - px else px
            assertEquals(frozen.getPixel(sourceX, py), original.getPixel(px, py))
        }
    }

    private fun View.findPreview(): PreviewView? {
        if (this is PreviewView) return this
        if (this is ViewGroup) {
            for (i in 0 until childCount) getChildAt(i).findPreview()?.let { return it }
        }
        return null
    }
}
