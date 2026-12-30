package com.gaoshiqi.otakumap.search.filter

import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.SearchFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFilterStateTest {
    @Test
    fun whitespaceOnlyInputsDoNotActivateDefaultAnimeFilter() {
        val state = SearchFilterState(
            tags = listOf("  ", "\n"), metaTags = listOf("　"),
            airDateStart = " ", airDateEnd = "\t", rating = RangeCondition("  ", "　"),
            rank = RangeCondition("\t"), ratingCount = RangeCondition(max = " ")
        )
        assertEquals(SearchFilterState.DEFAULT, state.normalized())
        assertFalse(state.hasActiveFilters())
        assertTrue(state.getActiveFilterChips().isEmpty())
        assertEquals(SearchFilter(type = listOf(2)), state.toSearchFilter())
    }

    @Test
    fun emptyTypesAreUnrestrictedAndRemovingTheAllTypesChipRestoresAnime() {
        val state = SearchFilterState(types = emptySet())
        assertTrue(state.hasActiveFilters())
        assertNull(state.toSearchFilter().type)
        val chip = state.getActiveFilterChips().single()
        assertEquals(ActiveFilterChip(ChipType.TYPE, R.string.filter_all_types), chip)
        assertEquals(SearchFilterState.DEFAULT, state.removeChip(chip))
        assertEquals(state, state.removeChip(ActiveFilterChip(ChipType.TYPE, typeId = 3)))
    }

    @Test
    fun removingOneTypePreservesOthersAndRemovingTheLastRestoresAnime() {
        val state = SearchFilterState(types = linkedSetOf(SubjectType.GAME, SubjectType.REAL), tags = listOf("SF"))
        assertEquals(listOf(4, 6), state.toSearchFilter().type)
        val types = state.getActiveFilterChips().filter { it.type == ChipType.TYPE }
        val remaining = state.removeChip(types.single { it.typeId == 4 })
        assertEquals(setOf(SubjectType.REAL), remaining.types)
        assertEquals(SearchFilterState(tags = listOf("SF")), remaining.removeChip(types.single { it.typeId == 6 }))
        assertEquals(state, state.removeChip(ActiveFilterChip(ChipType.TYPE, typeId = 99)))
        assertEquals(state, state.removeChip(ActiveFilterChip(ChipType.TYPE)))
    }

    @Test
    fun publicTagsWinAcrossSourcesAndRemovalCannotResurrectHiddenDuplicates() {
        val state = SearchFilterState(
            metaTags = listOf(" SF ", "季番", "SF", ""),
            tags = listOf("SF", " A B ", "A B", "　季番　", "", "Drama")
        )
        val request = state.toSearchFilter()
        assertEquals(listOf("SF", "季番"), request.metaTags)
        assertEquals(listOf("A B", "Drama"), request.tag)
        val chips = state.getActiveFilterChips()
        assertEquals(listOf("SF", "季番", "A B", "Drama"), chips.map { it.tagValue })
        assertEquals(ActiveFilterChip(ChipType.META_TAG, R.string.filter_meta_tag, "SF", "SF"), chips[0])
        assertEquals(ActiveFilterChip(ChipType.TAG, displayText = "A B", tagValue = "A B"), chips[2])
        val removedPublic = state.removeChip(chips[0])
        assertEquals(listOf("季番"), removedPublic.metaTags)
        assertEquals(listOf("A B", "Drama"), removedPublic.tags)
        val removedUser = removedPublic.removeChip(chips[2])
        assertEquals(listOf("季番"), removedUser.metaTags)
        assertEquals(listOf("Drama"), removedUser.tags)
        assertEquals(SearchFilterState.DEFAULT, chips.fold(state, SearchFilterState::removeChip))
    }

    @Test
    fun normalizedSnapshotIsIndependentOfMutableCallerListsAndTypes() {
        val types = mutableSetOf(SubjectType.ANIME, SubjectType.BOOK)
        val tags = mutableListOf(" Animation ", " Drama")
        val publicTags = mutableListOf(" TV", "SF")
        val snapshot = SearchFilterState(types = types, tags = tags, metaTags = publicTags).normalized()
        types.clear()
        tags.clear()
        publicTags.clear()
        assertEquals(setOf(SubjectType.ANIME, SubjectType.BOOK), snapshot.types)
        assertEquals(listOf("Animation", "Drama"), snapshot.tags)
        assertEquals(listOf("TV", "SF"), snapshot.metaTags)
        assertEquals(snapshot, snapshot.normalized())
    }

    @Test
    fun rangesAndSwitchesUseTheSameValuesForChipsAndRequests() {
        val state = SearchFilterState(
            sort = SortOption.SCORE,
            airDateStart = " 2024-02-29 ", airDateEnd = "2024-03-01",
            rating = RangeCondition(" .5 ", "10.0"), ratingCount = RangeCondition(" 0"),
            rank = RangeCondition(max = "50 "), nsfw = NsfwOption.EXCLUDE
        )
        assertTrue(state.hasActiveFilters())
        assertEquals(
            SearchFilter(
                type = listOf(2), airDate = listOf(">=2024-02-29", "<=2024-03-01"),
                rating = listOf(">=0.5", "<=10.0"), ratingCount = listOf(">=0"), rank = listOf("<=50"), nsfw = false
            ), state.toSearchFilter()
        )
        assertEquals(true, state.copy(nsfw = NsfwOption.ONLY_NSFW).toSearchFilter().nsfw)
        val chips = state.getActiveFilterChips().associateBy { it.type }
        assertEquals("2024-02-29 ~ 2024-03-01", chips.getValue(ChipType.AIR_DATE).displayText)
        assertEquals("0.5 ~ 10.0", chips.getValue(ChipType.RATING).displayText)
        assertEquals(">= 0", chips.getValue(ChipType.RATING_COUNT).displayText)
        assertEquals("<= 50", chips.getValue(ChipType.RANK).displayText)
        val applied = state.normalized()
        val expected = mapOf(
            ChipType.SORT to applied.copy(sort = SortOption.MATCH),
            ChipType.AIR_DATE to applied.copy(airDateStart = "", airDateEnd = ""),
            ChipType.RATING to applied.copy(rating = RangeCondition()),
            ChipType.RATING_COUNT to applied.copy(ratingCount = RangeCondition()),
            ChipType.RANK to applied.copy(rank = RangeCondition()),
            ChipType.NSFW to applied.copy(nsfw = NsfwOption.NO_FILTER)
        )
        assertEquals(expected.keys, chips.keys)
        expected.forEach { (kind, result) -> assertEquals(result, state.removeChip(chips.getValue(kind))) }
    }
}
