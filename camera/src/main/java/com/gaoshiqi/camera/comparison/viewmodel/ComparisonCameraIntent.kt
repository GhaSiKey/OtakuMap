package com.gaoshiqi.camera.comparison.viewmodel

import android.net.Uri

/**
 * 对比拍照模块用户意图
 */
sealed class ComparisonCameraIntent {
    /** 拍照 */
    data object TakePhoto : ComparisonCameraIntent()

    /** 切换前后摄像头 */
    data object SwitchCamera : ComparisonCameraIntent()

    /** 确认保存照片 */
    data object ConfirmPhoto : ComparisonCameraIntent()

    /** 重新拍照 */
    data object RetakePhoto : ComparisonCameraIntent()

    /** 返回/关闭 */
    data object NavigateBack : ComparisonCameraIntent()

    /** 重试加载参考图 */
    data object RetryLoadReference : ComparisonCameraIntent()

    /** 从相册选择的图片进行合成 */
    data class GalleryImageSelected(val uri: Uri) : ComparisonCameraIntent()
}
