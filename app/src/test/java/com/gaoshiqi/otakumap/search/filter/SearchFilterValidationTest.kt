package com.gaoshiqi.otakumap.search.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchFilterValidationTest {
    @Test
    fun acceptsEmptySingleSidedAndEqualBounds() {
        for (range in listOf(RangeCondition(), RangeCondition("\t ", "　"))) {
            assertNull(range.ratingIssue())
            assertNull(range.countIssue())
            assertNull(range.rankIssue())
            assertNull(range.dateIssue())
            assertNull(range.toApiConditions())
        }
        for (rating in listOf("0", "10", "10.00", "0.01", ".5", " 7.25 ")) {
            assertNull(rating, RangeCondition(rating).ratingIssue())
            assertNull(rating, RangeCondition(max = rating).ratingIssue())
            assertNull(rating, RangeCondition(rating, rating).ratingIssue())
        }
        assertNull(RangeCondition("0", "0000").countIssue())
        assertNull(RangeCondition("1", Int.MAX_VALUE.toString()).rankIssue())
        assertNull(RangeCondition(max = "85").countIssue())
        assertNull(RangeCondition("1").rankIssue())
    }

    @Test
    fun rejectsInvalidDecimalsNonFiniteValuesAndOutOfRangeRatings() {
        for (value in listOf(
            ".", "1.", "8..0", "1 2", "+2", "-0.5", "10.01", "10.00000000000000001",
            "NaN", "Infinity", "1e0", "7f", "8/10", "invalid"
        )) {
            assertEquals(value, RangeIssue.INVALID_MIN, RangeCondition(value).ratingIssue())
            assertEquals(value, RangeIssue.INVALID_MAX, RangeCondition(max = value).ratingIssue())
        }
        assertEquals(RangeIssue.REVERSED, RangeCondition("9.01", "9").ratingIssue())
        assertNull(RangeCondition("9", "10").ratingIssue())
    }

    @Test
    fun rejectsFractionalOrOverflowingIntegersAndReversedBounds() {
        for (value in listOf("-1", "+10", "2.0", ".5", "1e2", "1,000", "1 2", "2147483648")) {
            assertEquals(value, RangeIssue.INVALID_MIN, RangeCondition(value).countIssue())
            assertEquals(value, RangeIssue.INVALID_MAX, RangeCondition(max = value).rankIssue())
        }
        assertEquals(RangeIssue.INVALID_MAX, RangeCondition(max = "0").rankIssue())
        assertEquals(RangeIssue.REVERSED, RangeCondition("10", "2").rankIssue())
        assertEquals(RangeIssue.REVERSED, RangeCondition("50", "0").countIssue())
    }

    @Test
    fun datesUseStrictCalendarDaysAndUtcWithoutAssumingTheDeviceTimeZone() {
        val leapDay = "2024-02-29"
        assertNull(RangeCondition(leapDay).dateIssue())
        assertNull(RangeCondition(max = leapDay).dateIssue())
        assertNull(RangeCondition(leapDay, leapDay).dateIssue())
        assertEquals(RangeIssue.REVERSED, RangeCondition("2024-03-01", leapDay).dateIssue())
        for (bad in listOf("2023-02-29", "2024-02-30", "2024-00-10", "2024-13-01", "2024-1-2", "2024-01-01x")) {
            assertEquals(bad, RangeIssue.INVALID_MIN, RangeCondition(bad).dateIssue())
            assertEquals(bad, RangeIssue.INVALID_MAX, RangeCondition(max = bad).dateIssue())
        }
        assertEquals("1970-01-01", formatFilterDate(0L))
        assertEquals("1969-12-31", formatFilterDate(-1L))
        assertEquals(0L, requireNotNull(parseFilterDate("1970-01-01")).time)
    }

    @Test
    fun tagLimitsCountTrimmedUserTagsAndGivePriorityToExistingTags() {
        val state = SearchFilterState(metaTags = listOf(" TV "), tags = listOf("TV", " A ", "A", " "))
        assertNull(state.tagIssue(" \t　"))
        assertEquals(TagIssue.DUPLICATE, state.tagIssue(" \tTV"))
        assertEquals(TagIssue.DUPLICATE, state.tagIssue("A　"))
        assertNull(state.tagIssue("  ${"漫".repeat(30)}  "))
        assertNull(state.tagIssue("🎨".repeat(30)))
        assertEquals(TagIssue.TOO_LONG, state.tagIssue("🎨".repeat(31)))
        val almostFull = state.copy(tags = (1..9).map(Int::toString))
        assertNull(almostFull.tagIssue("10"))
        val full = almostFull.copy(tags = almostFull.tags + "10")
        assertEquals(TagIssue.TOO_MANY, full.tagIssue("11"))
        assertEquals(TagIssue.DUPLICATE, full.tagIssue("TV"))
        assertEquals(TagIssue.DUPLICATE, full.tagIssue("10"))
    }
}
