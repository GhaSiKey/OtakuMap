package com.gaoshiqi.otakumap

import android.content.Intent
import android.content.res.Configuration
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager2.widget.ViewPager2
import com.gaoshiqi.map.MapActivity
import com.gaoshiqi.map.R as MapR
import com.gaoshiqi.map.data.LitePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Validate the actual activity in either orientation without relying on network-loaded tiles. */
@RunWith(AndroidJUnit4::class)
class MapWindowTest {
    @Test
    fun cardsFitTheMapWindowAndRetainSelectionOnRecreation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intent = Intent(instrumentation.targetContext, MapActivity::class.java).apply {
            putParcelableArrayListExtra("extra_points", ArrayList(List(8) { index ->
                LitePoint("$index", null, "Location $index", "", "2", "6:38", emptyList(), subjectName = "Title")
            }))
        }
        ActivityScenario.launch<MapActivity>(intent).use { scenario ->
            fun checkWindow(initial: Boolean) {
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    val expected = if (initial) 0 else 1
                    val config = activity.resources.configuration
                    val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
                    InstrumentationRegistry.getArguments().getString("expectedOrientation")?.let { orientation ->
                        assertEquals(orientation, if (landscape) "landscape" else "portrait")
                    }
                    if (landscape) {
                        val list = activity.findViewById<RecyclerView>(MapR.id.point_list)
                        val map = activity.findViewById<View>(MapR.id.map)
                        assertTrue(list.width > 0 && list.width <= map.width)
                        assertTrue(list.width <= activity.resources.getDimensionPixelSize(MapR.dimen.map_side_panel_width))
                        assertTrue(map.right <= list.left || list.right <= map.left)
                        val card = checkNotNull(list.findViewHolderForAdapterPosition(expected)).itemView
                        assertTrue(card.isSelected)
                        if (initial) {
                            // Very short split-screen windows may need to scroll to reach the next row.
                            if (list.height > card.bottom + list.paddingBottom * 2) {
                                val next = checkNotNull(list.findViewHolderForAdapterPosition(1)).itemView
                                assertTrue(next.top < list.height)
                            }
                            list.scrollToPosition(1)
                        }
                    } else {
                        val pager = activity.findViewById<ViewPager2>(MapR.id.viewPager)
                        assertEquals(expected, pager.currentItem)
                        assertEquals(8, pager.adapter?.itemCount)
                        if (initial) pager.setCurrentItem(1, false)
                    }
                }
            }
            checkWindow(initial = true)
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(MapR.id.point_list) ?: return@onActivity
                checkNotNull(list.findViewHolderForAdapterPosition(1)).itemView.performClick()
            }
            scenario.recreate()
            checkWindow(initial = false)
        }
    }
}
