package com.gaoshiqi.otakumap.utils

import android.app.Activity
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/** 当前窗口宽度对应的断点（Material 窗口尺寸分类） */
enum class WindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

/**
 * 当前窗口尺寸分类。
 * 使用窗口度量而非屏幕物理尺寸，分屏、桌面窗口和折叠屏都按实际可用空间处理。
 */
fun Activity.windowSizeClass(): WindowSizeClass {
    val widthDp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds: Rect = windowManager.currentWindowMetrics.bounds
        bounds.width() / resources.displayMetrics.density
    } else {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        metrics.widthPixels / resources.displayMetrics.density
    }
    return widthToSizeClass(widthDp)
}

fun widthToSizeClass(widthDp: Float): WindowSizeClass = when {
    widthDp < 600f -> WindowSizeClass.COMPACT
    widthDp < 840f -> WindowSizeClass.MEDIUM
    else -> WindowSizeClass.EXPANDED
}

/**
 * Compose 侧的大屏自适应网格列数，按当前可用宽度计算（旋转/分屏会重组）。
 * [minItemWidthDp] 每个卡片建议最小宽度。
 */
@Composable
fun adaptiveGridCells(
    minItemWidthDp: Int,
    minColumns: Int = 2,
    maxColumns: Int = 8,
): GridCells {
    val widthDp = LocalConfiguration.current.screenWidthDp
    val columns = (widthDp / minItemWidthDp).coerceIn(minColumns, maxColumns)
    return GridCells.Fixed(columns)
}
