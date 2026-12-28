package com.gaoshiqi.otakumap.utils

import android.view.View
import androidx.recyclerview.widget.RecyclerView

/**
 * 大屏上把列表内容宽度限制在 [maxDp]（默认 840dp）并居中，避免整行拉满平板/桌面窗口。
 * 通过左右 padding 实现，保留滚动区域覆盖全屏。
 */
fun RecyclerView.centerContentWithin(maxDp: Int = 840) {
    clipToPadding = false
    addOnLayoutChangeListener { v, left, _, right, _, _, _, _, _ ->
        val width = right - left
        if (width <= 0) return@addOnLayoutChangeListener
        val density = v.resources.displayMetrics.density
        val maxPx = (maxDp * density).toInt()
        val side = ((width - maxPx) / 2).coerceAtLeast(0)
        if (paddingLeft != side || paddingRight != side) {
            // 仅调整左右 padding，保留调用方已有的上下 padding
            setPadding(side, paddingTop, side, paddingBottom)
        }
    }
}

/** 通用 View 版本：仅在当前宽度超过限制时调整左右 padding */
fun View.centerWithin(maxDp: Int = 840) {
    val maxPx = (maxDp * resources.displayMetrics.density).toInt()
    addOnLayoutChangeListener { v, left, _, right, _, _, _, _, _ ->
        val width = right - left
        val side = ((width - maxPx) / 2).coerceAtLeast(0)
        if (paddingLeft != side || paddingRight != side) {
            v.setPadding(side, paddingTop, side, paddingBottom)
        }
    }
}
