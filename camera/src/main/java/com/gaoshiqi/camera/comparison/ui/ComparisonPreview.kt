package com.gaoshiqi.camera.comparison.ui

import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gaoshiqi.camera.R
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonCameraViewModel
import com.gaoshiqi.camera.comparison.viewmodel.ComparisonLensFacing
import com.gaoshiqi.camera.comparison.viewmodel.ReferenceImageState

/** 16:9 宽高比 */
private const val ASPECT_RATIO_16_9 = 16f / 9f

/**
 * 对比拍照预览组件
 * 竖屏上下排列，横屏左右排列。
 */
@Composable
fun ComparisonPreview(
    modifier: Modifier = Modifier,
    viewModel: ComparisonCameraViewModel,
    lensFacing: ComparisonLensFacing,
    referenceState: ReferenceImageState,
    capturedFrame: Bitmap? = null,
    switchFrame: Bitmap? = null,
    onRetryLoadReference: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember(context, lensFacing) {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // In COMPATIBLE mode STREAMING means a frame has actually reached this view.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // Reuse the same frame captured for composition. A gallery selection needs no camera snapshot.
    val flashAlpha = remember { Animatable(0f) }
    LaunchedEffect(capturedFrame) {
        if (capturedFrame != null) {
            flashAlpha.snapTo(0.9f)
            flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 150))
        } else {
            flashAlpha.snapTo(0f)
        }
    }
    val frozenBitmap = capturedFrame ?: switchFrame
    DisposableEffect(viewModel, lifecycleOwner, previewView, lensFacing) {
        val unbind = viewModel.bindCamera(lifecycleOwner, previewView, lensFacing)
        onDispose { unbind() }
    }

    // Keep both panes visible on short screens. Their bounds also cap the capture frame
    // on tablets, since PreviewView.bitmap uses the measured view dimensions.
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val maxPaneWidth = with(LocalDensity.current) { 1920.toDp() }
        val landscape = maxWidth > maxHeight
        val paneWidth = if (landscape) {
            minOf((maxWidth - 1.dp) / 2, maxHeight * ASPECT_RATIO_16_9, maxPaneWidth)
        } else {
            minOf(maxWidth, (maxHeight - 1.dp) * (ASPECT_RATIO_16_9 / 2f), maxPaneWidth)
        }.coerceAtLeast(0.dp)
        val panes: @Composable () -> Unit = {
            // 实时相机或用于合成的同一冻结帧。
            Box(
                modifier = Modifier
                    .width(paneWidth)
                    .aspectRatio(ASPECT_RATIO_16_9)
                    .clipToBounds()
                    .background(Color.DarkGray), // 加载时的背景
                contentAlignment = Alignment.Center
            ) {
                // 相机预览
                key(previewView) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // 定格画面
                if (frozenBitmap != null) {
                    Image(
                        bitmap = frozenBitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                // 闪白效果
                if (capturedFrame != null && flashAlpha.value > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = flashAlpha.value))
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(
                        width = if (landscape) 1.dp else paneWidth,
                        height = if (landscape) paneWidth / ASPECT_RATIO_16_9 else 1.dp
                    )
                    .background(Color.White.copy(alpha = 0.3f))
            )

            // 参考图按相同比例裁剪。
            Box(
                modifier = Modifier
                    .width(paneWidth)
                    .aspectRatio(ASPECT_RATIO_16_9),
                contentAlignment = Alignment.Center
            ) {
                when (referenceState) {
                    is ReferenceImageState.Loading -> {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                    is ReferenceImageState.Success -> {
                        Image(
                            bitmap = referenceState.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.comparison_reference_image),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    is ReferenceImageState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_error),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = stringResource(R.string.comparison_load_failed),
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                            TextButton(onClick = onRetryLoadReference) {
                                Text(
                                    text = stringResource(R.string.comparison_retry),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
        if (landscape) {
            Row { panes() }
        } else {
            Column { panes() }
        }
    }
}
