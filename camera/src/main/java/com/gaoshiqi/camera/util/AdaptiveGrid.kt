package com.gaoshiqi.camera.util

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/** 相册网格按窗口宽度自适应列数：手机 3 列，平板/横屏更多列 */
@Composable
fun adaptiveCells(minItemWidthDp: Int = 110, minColumns: Int = 3, maxColumns: Int = 8): GridCells {
    val widthDp = LocalConfiguration.current.screenWidthDp
    val columns = (widthDp / minItemWidthDp).coerceIn(minColumns, maxColumns)
    return GridCells.Fixed(columns)
}
