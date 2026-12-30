package com.gaoshiqi.otakumap.widget

import androidx.core.view.isVisible
import com.gaoshiqi.otakumap.databinding.LayoutRequestRetryBinding
import com.gaoshiqi.otakumap.utils.RequestError

internal fun LayoutRequestRetryBinding.showRetry(error: RequestError, retry: () -> Unit) {
    retryMessage.text = error.text(root.context)
    retryButton.setOnClickListener {
        hideRetry()
        retry()
    }
    root.isVisible = true
}

internal fun LayoutRequestRetryBinding.hideRetry() {
    root.isVisible = false
    retryButton.setOnClickListener(null)
}
