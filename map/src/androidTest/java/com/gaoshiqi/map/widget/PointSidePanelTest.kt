package com.gaoshiqi.map.widget

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.map.PointBookmarks
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.map.databinding.ItemLitePointBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

/** 使用真实布局和列表；空图片、无地图 SDK 初始化，不依赖网络或 API Key。 */
@RunWith(AndroidJUnit4::class)
class PointSidePanelTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val points = List(12) {
        LitePoint("$it", null, "Location $it", "", "1", "60", listOf(35.0, 139.0), subjectId = 1, subjectName = "Anime")
    }

    private fun list(width: Int, height: Int, night: Boolean = false): RecyclerView {
        val app = instrumentation.targetContext
        val config = Configuration(app.resources.configuration).apply {
            orientation = if (width > height) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
            val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
            screenWidthDp = width
            screenHeightDp = height
            fontScale = 1f
        }
        val context = ContextThemeWrapper(
            app.createConfigurationContext(config), com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar
        )
        return RecyclerView(context).apply { itemAnimator = null }
    }

    private fun RecyclerView.render(widthDp: Int, heightDp: Int) {
        fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec(
            (dp * resources.displayMetrics.density).roundToInt(), View.MeasureSpec.EXACTLY
        )
        measure(exact(widthDp), exact(heightDp))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test
    fun restoredCardClickScrollAndMarkerUseOriginalPositions() = instrumentation.runOnMainSync {
        val list = list(1200, 720)
        val adapter = LitePointAdapter(points)
        val selections = mutableListOf<Int>()
        val panel = PointSidePanel(list, adapter, 2) { selections += it }
        fun card(index: Int) = checkNotNull(list.findViewHolderForAdapterPosition(index)).itemView
        fun scrollBy(dy: Int) {
            panel.onScrollStateChanged(list, RecyclerView.SCROLL_STATE_DRAGGING)
            list.scrollBy(0, dy)
            panel.onScrollStateChanged(list, RecyclerView.SCROLL_STATE_IDLE)
        }

        list.render(380, 640)
        assertTrue(card(2).isSelected)
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, card(2).layoutParams.height)
        assertTrue(card(3).bottom <= list.height)
        assertTrue(selections.isEmpty())
        card(3).performClick()
        list.render(380, 640)
        assertFalse(card(2).isSelected)
        assertTrue(card(3).isSelected)

        val stride = card(3).top - card(2).top
        scrollBy(card(3).top + stride + card(3).height / 2 - list.height / 2)
        assertEquals(listOf(3, 4), selections)
        scrollBy(20 * stride)
        scrollBy(-20 * stride)
        assertEquals(listOf(3, 4, 11, 0), selections)

        // Marker 点击打断惯性滚动；迟到的 idle 不能把选择改回列表中心。
        panel.onScrollStateChanged(list, RecyclerView.SCROLL_STATE_SETTLING)
        panel.select(8)
        panel.onScrollStateChanged(list, RecyclerView.SCROLL_STATE_IDLE)
        list.render(380, 640)
        assertEquals(8, selections.last())
        assertTrue(card(8).isSelected)
    }

    @Test
    fun bookmarkUpdatesUseStableIdsAndOnlyChangeMatchingRows() = instrumentation.runOnMainSync {
        val list = list(1200, 720).apply { layoutManager = LinearLayoutManager(context) }
        val point = points.first()
        val adapter = LitePointAdapter(listOf(point, point.copy(subjectId = 2), point, point.copy(subjectId = 0)))
        val writes = mutableListOf<Boolean>()
        adapter.onBookmarkClick = { _, save -> writes.add(save) }
        val holder = adapter.onCreateViewHolder(list, 0)
        adapter.onBindViewHolder(holder, 0)
        val button = ItemLitePointBinding.bind(holder.itemView).btnBookmark
        assertFalse(button.isEnabled)
        button.performClick()
        assertTrue(writes.isEmpty())
        adapter.setBookmarks(PointBookmarks(emptySet()))
        adapter.onBindViewHolder(holder, 0)
        assertTrue(button.isEnabled)
        button.performClick()
        assertEquals(listOf(true), writes)

        val changed = mutableListOf<Int>()
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) {
                assertEquals(1, itemCount)
                assertTrue(payload != null)
                changed.add(positionStart)
            }
        })
        adapter.setBookmarks(PointBookmarks(emptySet(), setOf("1_0")))
        button.performClick() // a click before RecyclerView has rebound the disabled button
        assertEquals(listOf(true), writes)
        assertEquals(listOf(0, 2), changed)
        changed.clear()
        adapter.setBookmarks(PointBookmarks(setOf("1_0")))
        assertEquals(listOf(0, 2), changed)
        adapter.onBindViewHolder(holder, 0)
        button.performClick()
        assertEquals(listOf(true, false), writes)
        adapter.onBindViewHolder(holder, 3)
        assertEquals(View.GONE, button.visibility)
        assertFalse(button.isEnabled)
        adapter.onBindViewHolder(holder, 1)
        assertTrue(button.isEnabled)
        assertEquals(View.VISIBLE, button.visibility)
        button.performClick()
        assertEquals(listOf(true, false, true), writes)
    }

    @Test
    fun narrowCardKeepsActionsSeparateAndPortraitFillsPager() = instrumentation.runOnMainSync {
        val list = list(560, 300, night = true)
        val adapter = LitePointAdapter(points)
        var saved = -1
        adapter.onBookmarkClick = { point, shouldSave ->
            assertTrue(shouldSave)
            saved = point.id.toInt()
        }
        adapter.setBookmarks(PointBookmarks(savedIds = emptySet()))
        PointSidePanel(list, adapter, 0) { error("Button click selected the card") }
        list.render(230, 240)
        val card = ItemLitePointBinding.bind(list.getChildAt(0))
        assertTrue(card.root.height <= list.height)
        assertTrue(card.itemTitle.width > 0)
        val background = card.root.cardBackgroundColor.defaultColor
        assertTrue(ColorUtils.calculateContrast(card.itemTitle.currentTextColor, background) >= 4.5)
        assertTrue(ColorUtils.calculateContrast(card.itemSubtitle.currentTextColor, background) >= 4.5)
        assertEquals(View.VISIBLE, card.itemCoverStatus.visibility)
        assertFalse(card.itemCoverStatus.isClickable)
        assertTrue(card.btnBookmark.right <= card.btnOpenMaps.left || card.btnOpenMaps.right <= card.btnBookmark.left)
        card.btnBookmark.performClick()
        assertEquals(0, saved)

        val portraitList = this.list(400, 800).apply {
            layoutManager = LinearLayoutManager(context, RecyclerView.HORIZONTAL, false)
        }
        val portrait = LitePointAdapter(points).onCreateViewHolder(portraitList, 0).itemView
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, portrait.layoutParams.height)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, portrait.layoutParams.width)
    }
}
