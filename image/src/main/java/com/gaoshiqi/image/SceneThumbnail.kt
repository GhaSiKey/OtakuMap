package com.gaoshiqi.image

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import com.bumptech.glide.Glide

/** Bind the image and its overlay together so recycled cells never retry a previous location. */
fun ImageView.loadSceneThumbnail(url: String?, @DrawableRes placeholder: Int, status: TextView) {
    requestThumbnail(url, placeholder, status, retry = false)
}

private fun ImageView.requestThumbnail(
    url: String?, @DrawableRes placeholder: Int, status: TextView, retry: Boolean
) {
    status.setOnClickListener(null)
    status.isClickable = false
    status.isFocusable = false
    status.visibility = View.GONE
    if (url.isNullOrBlank()) {
        Glide.with(context).clear(this)
        setImageResource(placeholder)
        status.setText(R.string.scene_image_missing)
        status.visibility = View.VISIBLE
        return
    }

    ImageLoader.loadCoverWithCallback(
        this, url, placeholder,
        bypassDiskCache = retry,
        onSuccess = { status.visibility = View.GONE },
        onError = {
            status.setText(R.string.scene_image_retry)
            status.setOnClickListener { requestThumbnail(url, placeholder, status, retry = true) }
            status.isFocusable = true
            status.visibility = View.VISIBLE
        }
    )
}
