package com.gaoshiqi.otakumap.search.filter

import android.os.Parcelable
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.SearchFilter
import kotlinx.parcelize.Parcelize

/**
 * 搜索排序方式
 * @param apiValue API 请求中使用的排序字段值
 * @param labelResId 界面显示的字符串资源 ID
 */
enum class SortOption(val apiValue: String, val labelResId: Int) {
    MATCH("match", R.string.filter_sort_match),
    HEAT("heat", R.string.filter_sort_heat),
    RANK("rank", R.string.filter_sort_rank),
    SCORE("score", R.string.filter_sort_score);
}

/**
 * 条目类型
 * @param typeId Bangumi API 中的类型 ID
 * @param labelResId 界面显示的字符串资源 ID
 */
enum class SubjectType(val typeId: Int, val labelResId: Int) {
    BOOK(1, R.string.subject_book),
    ANIME(2, R.string.subject_anime),
    MUSIC(3, R.string.subject_music),
    GAME(4, R.string.subject_game),
    REAL(6, R.string.subject_real);

    companion object {
        fun fromTypeId(typeId: Int): SubjectType? = entries.find { it.typeId == typeId }
    }
}

/**
 * NSFW 过滤选项
 */
enum class NsfwOption(val labelResId: Int) {
    NO_FILTER(R.string.filter_nsfw_no_filter),
    ONLY_NSFW(R.string.filter_nsfw_only),
    EXCLUDE(R.string.filter_nsfw_exclude);
}

/**
 * 范围条件（用于评分、排名、评分人数等范围查询）
 * 转换为 API 格式：">=min", "<=max"
 */
@Parcelize
data class RangeCondition(
    val min: String = "",
    val max: String = ""
) : Parcelable {

    internal fun trimmed() = RangeCondition(min.trim(), max.trim())

    fun isEmpty(): Boolean = min.isBlank() && max.isBlank()

    /**
     * 转换为 API 请求格式的字符串列表
     * 例如: min="6", max="8" → [">=6", "<=8"]
     */
    fun toApiConditions(): List<String>? {
        val conditions = mutableListOf<String>()
        if (min.isNotBlank()) conditions.add(">=$min")
        if (max.isNotBlank()) conditions.add("<=$max")
        return conditions.ifEmpty { null }
    }

    fun toDisplayText(): String {
        return when {
            min.isNotBlank() && max.isNotBlank() -> "$min ~ $max"
            min.isNotBlank() -> ">= $min"
            max.isNotBlank() -> "<= $max"
            else -> ""
        }
    }
}

/**
 * 搜索筛选完整状态
 * 使用 @Parcelize 支持通过 Bundle 在 Fragment 间传递
 */
@Parcelize
data class SearchFilterState(
    val sort: SortOption = SortOption.MATCH,
    val types: Set<SubjectType> = setOf(SubjectType.ANIME),
    val tags: List<String> = emptyList(),
    val airDateStart: String = "",
    val airDateEnd: String = "",
    val rating: RangeCondition = RangeCondition(),
    val rank: RangeCondition = RangeCondition(),
    val ratingCount: RangeCondition = RangeCondition(),
    val nsfw: NsfwOption = NsfwOption.NO_FILTER,
    val metaTags: List<String> = emptyList()
) : Parcelable {

    /** 公共标签来自详情页；同名手动标签不能重复发送，也不可在移除公共标签后重新出现。 */
    fun normalized(): SearchFilterState {
        fun ratingBound(raw: String): String {
            val value = raw.trim()
            return if (value.startsWith('.') && value.length > 1) "0$value" else value
        }
        val publicTags = metaTags.cleanedTags()
        return copy(
            types = types.toSet(),
            tags = tags.cleanedTags().filterNot { it in publicTags },
            metaTags = publicTags,
            airDateStart = airDateStart.trim(),
            airDateEnd = airDateEnd.trim(),
            rating = RangeCondition(ratingBound(rating.min), ratingBound(rating.max)),
            rank = rank.trimmed(),
            ratingCount = ratingCount.trimmed()
        )
    }

    private fun List<String>.cleanedTags() = map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun hasActiveFilters(): Boolean = normalized() != DEFAULT

    fun toSearchFilter(): SearchFilter = with(normalized()) {
        SearchFilter(
            type = types.map { it.typeId }.ifEmpty { null },
            tag = tags.ifEmpty { null },
            metaTags = metaTags.ifEmpty { null },
            airDate = RangeCondition(airDateStart, airDateEnd).toApiConditions(),
            rating = rating.toApiConditions(),
            rank = rank.toApiConditions(),
            ratingCount = ratingCount.toApiConditions(),
            nsfw = when (nsfw) {
                NsfwOption.NO_FILTER -> null
                NsfwOption.ONLY_NSFW -> true
                NsfwOption.EXCLUDE -> false
            }
        )
    }

    fun removeChip(chip: ActiveFilterChip): SearchFilterState = with(normalized()) {
        when (chip.type) {
            ChipType.SORT -> copy(sort = DEFAULT.sort)
            ChipType.TYPE -> when {
                chip.typeId == 0 && types.isEmpty() -> copy(types = DEFAULT.types)
                else -> {
                    val type = types.find { it.typeId == chip.typeId } ?: return@with this
                    copy(types = (types - type).ifEmpty { DEFAULT.types })
                }
            }
            ChipType.TAG -> copy(tags = tags - chip.tagValue.trim())
            ChipType.META_TAG -> copy(metaTags = metaTags - chip.tagValue.trim())
            ChipType.AIR_DATE -> copy(airDateStart = "", airDateEnd = "")
            ChipType.RATING -> copy(rating = RangeCondition())
            ChipType.RATING_COUNT -> copy(ratingCount = RangeCondition())
            ChipType.RANK -> copy(rank = RangeCondition())
            ChipType.NSFW -> copy(nsfw = DEFAULT.nsfw)
        }
    }

    /** 获取当前激活的筛选条件标签，用于搜索栏下方的标签展示。 */
    fun getActiveFilterChips(): List<ActiveFilterChip> = with(normalized()) {
        val chips = mutableListOf<ActiveFilterChip>()

        if (sort != SortOption.MATCH) {
            chips.add(ActiveFilterChip(ChipType.SORT, sort.labelResId))
        }

        if (types.isEmpty()) {
            chips.add(ActiveFilterChip(ChipType.TYPE, R.string.filter_all_types))
        } else if (types != DEFAULT.types) {
            types.forEach { type ->
                chips.add(ActiveFilterChip(ChipType.TYPE, type.labelResId, typeId = type.typeId))
            }
        }

        metaTags.forEach { tag ->
            chips.add(ActiveFilterChip(ChipType.META_TAG, R.string.filter_meta_tag, displayText = tag, tagValue = tag))
        }
        tags.forEach { tag ->
            chips.add(ActiveFilterChip(ChipType.TAG, displayText = tag, tagValue = tag))
        }

        if (airDateStart.isNotBlank() || airDateEnd.isNotBlank()) {
            val text = when {
                airDateStart.isNotBlank() && airDateEnd.isNotBlank() -> "$airDateStart ~ $airDateEnd"
                airDateStart.isNotBlank() -> ">= $airDateStart"
                else -> "<= $airDateEnd"
            }
            chips.add(ActiveFilterChip(ChipType.AIR_DATE, R.string.filter_air_date_title, displayText = text))
        }

        if (!rating.isEmpty()) {
            chips.add(ActiveFilterChip(ChipType.RATING, R.string.filter_rating_title, displayText = rating.toDisplayText()))
        }

        if (!ratingCount.isEmpty()) {
            chips.add(ActiveFilterChip(ChipType.RATING_COUNT, R.string.filter_rating_count_title, displayText = ratingCount.toDisplayText()))
        }

        if (!rank.isEmpty()) {
            chips.add(ActiveFilterChip(ChipType.RANK, R.string.filter_rank_title, displayText = rank.toDisplayText()))
        }

        if (nsfw != NsfwOption.NO_FILTER) {
            chips.add(ActiveFilterChip(ChipType.NSFW, nsfw.labelResId))
        }

        chips
    }

    companion object {
        val DEFAULT = SearchFilterState()
    }
}

/**
 * 激活筛选条件标签的类型
 */
enum class ChipType {
    SORT, TYPE, TAG, META_TAG, AIR_DATE, RATING, RATING_COUNT, RANK, NSFW
}

/**
 * 搜索栏下方展示的激活筛选条件标签
 */
@Parcelize
data class ActiveFilterChip(
    val type: ChipType,
    val labelResId: Int = 0,
    val displayText: String = "",
    val tagValue: String = "",
    val typeId: Int = 0
) : Parcelable
