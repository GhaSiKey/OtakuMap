package com.gaoshiqi.map.widget

import android.widget.ImageButton
import androidx.core.view.isVisible
import com.gaoshiqi.map.PointBookmarks
import com.gaoshiqi.map.R
import com.gaoshiqi.map.bookmarkId
import com.gaoshiqi.map.data.LitePoint
import com.google.android.material.color.MaterialColors

/** Use the action displayed by this binding. A second stale click is an idempotent write, not a toggle. */
internal fun ImageButton.bindBookmark(
    point: LitePoint,
    bookmarks: PointBookmarks,
    onChange: (LitePoint, Boolean) -> Unit
) {
    val key = point.bookmarkId
    isVisible = key != null
    val saved = key != null && bookmarks.isSaved(key)
    isEnabled = key != null && bookmarks.canChange(key) && (saved || point.hasValidGeo())
    alpha = if (isEnabled) 1f else 0.45f
    contentDescription = context.getString(if (saved) R.string.unsave_point else R.string.save_point)
    if (saved) {
        setImageResource(R.drawable.ic_bookmark_filled)
        clearColorFilter()
    } else {
        setImageResource(R.drawable.ic_bookmark_border)
        setColorFilter(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
    }
    setOnClickListener {
        if (isEnabled) onChange(point, !saved)
    }
}
