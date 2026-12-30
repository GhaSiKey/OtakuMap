package com.gaoshiqi.camera.comparison

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.camera.ComparisonCameraModule
import com.gaoshiqi.camera.ComparisonPhotoData
import com.gaoshiqi.camera.R
import com.gaoshiqi.camera.util.PhotoManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** This host can only be launched by the test APK. Never open the device's real photo picker. */
class EmbeddedCameraTestActivity : ComponentActivity() {
    var point by mutableStateOf<ComparisonPhotoData?>(null)
    lateinit var selected: Uri
    val callbacks = mutableListOf<String>()
    var closed by mutableStateOf(0)
    private val picker = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?
            ) {
                check(contract is ActivityResultContracts.PickVisualMedia)
                dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(selected))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("reference")?.let { path ->
            point = ComparisonPhotoData(path, savedInstanceState.getString("point")!!, savedInstanceState.getString("subject")!!)
        }
        setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                point?.let { data ->
                    ComparisonCameraModule.ComparisonCameraRoute(
                        data,
                        onPhotoSaved = { path, original -> callbacks.addAll(listOf(path, requireNotNull(original))) },
                        onClose = { closed++; point = null }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        point?.let {
            outState.putString("reference", it.referenceImageUrl)
            outState.putString("point", it.pointName)
            outState.putString("subject", it.subjectName)
        }
        super.onSaveInstanceState(outState)
    }
}

@RunWith(AndroidJUnit4::class)
class EmbeddedCameraTest {
    private val fixtures = ComparisonFixtures()
    @get:Rule val folder = fixtures.folder
    @get:Rule val compose = createAndroidComposeRule<EmbeddedCameraTestActivity>()

    @Test
    fun dismissReopenSamePointAndReplaceInPlaceNeverReplayPreviousResult() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("emulatedCamera") == "true")
        val context = fixtures.context
        assertEquals("com.gaoshiqi.camera.test", context.packageName)
        assertTrue(android.os.Build.HARDWARE.startsWith("ranchu") || android.os.Build.HARDWARE.startsWith("goldfish"))
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA))
        val a = ComparisonPhotoData(fixtures.jpeg().absolutePath, "Station A", "Title A")
        val b = ComparisonPhotoData(fixtures.jpeg().absolutePath, "Station B", "Title B")
        val selected = fixtures.uri(fixtures.jpeg(orientation = 6))
        val manager = PhotoManager(context)
        val before = manager.getAllPhotos().map { it.uri }.toSet()
        val pick = context.getString(R.string.comparison_pick_from_gallery)
        val confirm = context.getString(R.string.camera_confirm)
        val ref = context.getString(R.string.comparison_reference_image)
        fun awaitDescription(label: String) {
            compose.waitUntil(10000) { compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
        }
        fun open(point: ComparisonPhotoData) {
            compose.runOnIdle { compose.activity.point = point }
            compose.waitUntil(8000) { compose.onAllNodesWithText(point.pointName).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(point.pointName).assertIsDisplayed()
            awaitDescription(ref)
        }
        compose.runOnIdle { compose.activity.selected = selected }
        open(a)
        compose.onNodeWithContentDescription(pick).assertIsEnabled().performClick()
        awaitDescription(confirm)
        // Configuration changes retain the preview, but dismissing the route must not.
        compose.activityRule.scenario.recreate()
        awaitDescription(confirm)
        compose.onNodeWithContentDescription(confirm).performClick()
        compose.waitUntil(10000) { compose.activity.closed == 1 }
        compose.waitForIdle()
        val paths = compose.runOnIdle { compose.activity.callbacks.toList() }
        assertEquals(2, paths.size)
        assertEquals(2, paths.toSet().size)
        assertEquals(paths.toSet(), manager.getAllPhotos().map { it.uri }.toSet() - before)
        try {
            open(b)
            open(a)
            compose.onNodeWithContentDescription(context.getString(R.string.camera_back)).performClick()
            compose.waitUntil(8000) { compose.activity.closed == 2 }
            compose.waitForIdle()
            open(a)
            compose.runOnIdle {
                assertEquals(2, compose.activity.closed)
                assertEquals(paths, compose.activity.callbacks)
            }
        } finally {
            paths.forEach { assertTrue(manager.deletePhoto(it)) }
        }
    }
}
