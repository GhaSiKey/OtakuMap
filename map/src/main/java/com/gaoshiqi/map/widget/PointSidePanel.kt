package com.gaoshiqi.map.widget

import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView

/** 横屏自由滚动，不吸附卡片；只在滚动停止时更新一次地图。 */
internal class PointSidePanel(
    private val list: RecyclerView,
    private val adapter: LitePointAdapter,
    initialPosition: Int,
    private val onSelected: (Int) -> Unit
) : RecyclerView.OnScrollListener() {
    private val layout = LinearLayoutManager(list.context)
    private val centerFinder = LinearSnapHelper()
    private var scrolling = false

    init {
        adapter.onPointClick = ::select
        adapter.selectedPosition = initialPosition
        list.layoutManager = layout
        list.adapter = adapter
        list.scrollToPosition(initialPosition)
        list.addOnScrollListener(this)
    }

    /** 点击 Marker 或卡片后以该点为准，不让之前的惯性滚动覆盖选择。 */
    fun select(position: Int) {
        scrolling = false
        list.stopScroll()
        val first = layout.findFirstCompletelyVisibleItemPosition()
        val last = layout.findLastCompletelyVisibleItemPosition()
        if (position !in first..last) list.scrollToPosition(position)
        publishSelection(position)
    }

    override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
        if (newState != RecyclerView.SCROLL_STATE_IDLE) {
            scrolling = true
            return
        }
        if (!scrolling) return
        scrolling = false

        // 首尾卡片在大屏上未必能滚到中心；列表无需滚动时保留手动选择。
        val up = list.canScrollVertically(-1)
        val down = list.canScrollVertically(1)
        val position = when {
            !up && !down -> return
            !up -> 0
            !down -> adapter.itemCount - 1
            else -> centerFinder.findSnapView(layout)?.let(list::getChildAdapterPosition) ?: return
        }
        if (position != RecyclerView.NO_POSITION && position != adapter.selectedPosition) {
            publishSelection(position)
        }
    }

    private fun publishSelection(position: Int) {
        adapter.selectedPosition = position
        onSelected(position)
    }
}
