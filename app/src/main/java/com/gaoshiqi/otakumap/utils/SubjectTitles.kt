package com.gaoshiqi.otakumap.utils

import android.widget.TextView
import androidx.core.view.isVisible

internal data class SubjectTitles(val primary: String, val secondary: String?)

internal fun subjectTitles(name: String?, nameCn: String?): SubjectTitles {
    val translated = nameCn.orEmpty().trim()
    val primary = name.orEmpty().trim().ifEmpty { translated }
    return SubjectTitles(primary, translated.takeIf { it.isNotEmpty() && it != primary })
}

internal fun bindSubjectTitles(title: TextView, titleCn: TextView, name: String?, nameCn: String?) {
    val titles = subjectTitles(name, nameCn)
    title.text = titles.primary.ifEmpty { title.context.getString(com.gaoshiqi.map.R.string.unknown_subject) }
    titleCn.text = titles.secondary
    titleCn.isVisible = titles.secondary != null
}
