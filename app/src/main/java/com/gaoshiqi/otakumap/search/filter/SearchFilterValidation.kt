package com.gaoshiqi.otakumap.search.filter

import java.math.BigDecimal
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal const val MAX_USER_TAGS = 10
internal const val MAX_TAG_LENGTH = 30

internal enum class TagIssue { DUPLICATE, TOO_MANY, TOO_LONG }

/** 详情页的公共标签不占手动标签配额。同名输入只提示，不应阻止应用其他筛选条件。 */
internal fun SearchFilterState.tagIssue(input: String): TagIssue? {
    val tag = input.trim()
    if (tag.isEmpty()) return null
    val current = normalized()
    return when {
        tag in current.metaTags || tag in current.tags -> TagIssue.DUPLICATE
        current.tags.size >= MAX_USER_TAGS -> TagIssue.TOO_MANY
        tag.codePointCount(0, tag.length) > MAX_TAG_LENGTH -> TagIssue.TOO_LONG
        else -> null
    }
}

internal enum class RangeIssue { INVALID_MIN, INVALID_MAX, REVERSED }

private val decimal = Regex("""[0-9]+(?:\.[0-9]+)?|\.[0-9]+""")
private val integer = Regex("[0-9]+")
private val isoDate = Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}""")

// BigDecimal 不接受 NaN/Infinity，且不会将略大于 10 的值舍入到 10。
internal fun RangeCondition.ratingIssue(): RangeIssue? = checkBounds { value ->
    value.takeIf { decimal.matches(it) }?.toBigDecimalOrNull()?.takeIf { it <= BigDecimal.TEN }
}

internal fun RangeCondition.countIssue(): RangeIssue? = integerIssue(minimum = 0)
internal fun RangeCondition.rankIssue(): RangeIssue? = integerIssue(minimum = 1)

private fun RangeCondition.integerIssue(minimum: Int): RangeIssue? = checkBounds { value ->
    value.takeIf { integer.matches(it) }?.toIntOrNull()?.takeIf { it >= minimum }
}

internal fun RangeCondition.dateIssue(): RangeIssue? = checkBounds(::parseFilterDate)

private inline fun <T : Comparable<T>> RangeCondition.checkBounds(parse: (String) -> T?): RangeIssue? {
    val lower = if (min.isBlank()) null else parse(min.trim()) ?: return RangeIssue.INVALID_MIN
    val upper = if (max.isBlank()) null else parse(max.trim()) ?: return RangeIssue.INVALID_MAX
    return if (lower != null && upper != null && lower > upper) RangeIssue.REVERSED else null
}

// MaterialDatePicker 午夜时间戳以 UTC 为准。API 24 上不用 java.time，也不共享可变格式化器。
private fun dateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
    timeZone = TimeZone.getTimeZone("UTC")
    isLenient = false
}

internal fun parseFilterDate(value: String): Date? =
    if (isoDate.matches(value)) dateFormat().parse(value, ParsePosition(0)) else null

internal fun formatFilterDate(timestamp: Long): String = dateFormat().format(Date(timestamp))
