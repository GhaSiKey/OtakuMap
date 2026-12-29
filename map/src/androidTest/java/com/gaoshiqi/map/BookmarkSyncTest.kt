package com.gaoshiqi.map

import android.content.Intent
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageButton
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.room.SavedPointEntity
import com.gaoshiqi.room.SavedPointRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Always run in the map library's standalone APK, never against OtakuMap's user data. */
@RunWith(AndroidJUnit4::class)
class BookmarkSyncTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val point = LitePoint(
        UUID.randomUUID().toString(), "车站", "Station", "", "1", "09:10", listOf(35.1, 139.2),
        subjectId = 321, subjectName = "Test title", subjectCover = "cover"
    )

    @Test
    fun mapAndSheetTrackExternalChangesAndSurviveRecreationAndDismissal() {
        assertEquals("com.gaoshiqi.map.test", context.packageName)
        val repository = SavedPointRepository(context)
        val id = SavedPointEntity.generateId(point.subjectId, point.id)
        val intent = Intent(context, MapActivity::class.java)
            .putParcelableArrayListExtra("extra_points", arrayListOf(point))
        try {
            ActivityScenario.launch<MapActivity>(intent).use { scenario ->
                scenario.awaitBookmark(saved = false)
                scenario.onActivity { activity ->
                    val button = activity.findViewById<ImageButton>(R.id.btn_bookmark)
                    button.performClick()
                    button.performClick()
                }
                scenario.awaitBookmark(saved = true)
                val saved = runBlocking { repository.allSavedPoints.first().single { it.id == id } }
                assertEquals(point.cn, saved.pointNameCn)
                assertEquals(point.s, saved.timeInEpisode)
                assertEquals(point.lat(), saved.lat, 0.0)
                scenario.recreate()
                scenario.awaitBookmark(saved = true)
                scenario.onActivity { activity ->
                    MapBottomSheetFragment.show(activity.supportFragmentManager, point)
                    activity.supportFragmentManager.executePendingTransactions()
                }
                scenario.awaitBookmark(saved = true, sheet = true)
                runBlocking { repository.setSaved(saved, false) }
                scenario.awaitBookmark(saved = false, sheet = true)
                scenario.awaitBookmark(saved = false)
                scenario.onActivity { activity ->
                    val sheet = activity.sheet()
                    sheet.requireView().findViewById<ImageButton>(R.id.btn_save).performClick()
                    sheet.dismissNow()
                }
                // Closing the sheet cannot cancel its already accepted write.
                scenario.awaitBookmark(saved = true)
                runBlocking {
                    withTimeout(5000) {
                        repository.observeSavedIds(listOf(point.subjectId)).first { id in it }
                    }
                }
            }
        } finally {
            runBlocking { repository.removePointById(id) }
        }
    }

    private fun MapActivity.sheet() = supportFragmentManager.fragments.filterIsInstance<MapBottomSheetFragment>().single()

    private fun ActivityScenario<MapActivity>.awaitBookmark(saved: Boolean, sheet: Boolean = false) {
        val done = CountDownLatch(1)
        onActivity { activity ->
            val root = if (sheet) activity.sheet().requireView() else activity.window.decorView
            val buttonId = if (sheet) R.id.btn_save else R.id.btn_bookmark
            val action = activity.getString(if (saved) R.string.unsave_point else R.string.save_point)
            val listener = object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val button = root.findViewById<ImageButton>(buttonId)
                    if (button != null && button.visibility == View.VISIBLE && button.isEnabled &&
                        button.contentDescription == action
                    ) {
                        root.viewTreeObserver.removeOnPreDrawListener(this)
                        done.countDown()
                    }
                    return true
                }
            }
            root.viewTreeObserver.addOnPreDrawListener(listener)
            root.invalidate()
        }
        assertTrue("No enabled bookmark for saved=$saved, sheet=$sheet", done.await(10, TimeUnit.SECONDS))
    }
}
