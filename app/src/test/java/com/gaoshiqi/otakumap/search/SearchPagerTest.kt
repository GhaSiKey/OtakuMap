package com.gaoshiqi.otakumap.search

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.SearchRequest
import com.gaoshiqi.otakumap.data.bean.SearchSubject
import com.gaoshiqi.otakumap.data.bean.SearchSubjectsResponse
import com.gaoshiqi.otakumap.search.filter.SearchFilterState
import com.gaoshiqi.otakumap.search.filter.SortOption
import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

@OptIn(ExperimentalCoroutinesApi::class)
class SearchPagerTest {
    @get:Rule val instant = InstantTaskExecutorRule()
    private val defaults = SearchFilterState.DEFAULT
    private val dispatcher = UnconfinedTestDispatcher()
    private val history = mutableListOf<String>()
    private fun page(vararg ids: Int, total: Int? = null, limit: Int? = null, offset: Int? = null) =
        SearchSubjectsResponse(ids.map { SearchSubject(id = it) }, total, limit, offset)

    private val SearchPager.success get() = state.value as SearchState.Success

    @Test
    fun blankSearchRequiresFiltersAndNeverWritesHistory() = runTest(dispatcher) {
        val requests = mutableListOf<SearchRequest>()
        val pager = SearchPager(this, { _, _, body -> requests += body; page(1) }, history::add)
        pager.submit("   ", defaults)
        pager.submit("", defaults.copy(tags = listOf("  ")))
        assertSame(SearchState.Idle, pager.state.value)
        pager.submit("", defaults.copy(metaTags = listOf(" 原创 ")))
        assertEquals("", requests.single().keyword)
        assertEquals(listOf("原创"), requests.single().filter?.metaTags)
        assertEquals(null, requests.single().filter?.tag)
        pager.submit("", defaults)
        pager.loadMore()
        pager.retry()
        assertSame(SearchState.Idle, pager.state.value)
        assertEquals(1, requests.size)
        assertTrue(history.isEmpty())
    }

    @Test
    fun supersededResponsesCannotReplaceNewerResultsOrWriteHistory() = runTest(dispatcher) {
        // An intentionally non-cooperative source returns after its caller has been cancelled.
        val pending = mutableListOf<Continuation<SearchSubjectsResponse>>()
        val pager = SearchPager(this, { _, _, _ -> suspendCoroutine { pending += it } }, history::add)
        pager.submit(" A ", defaults)
        pager.submit("A", defaults) // double tap
        pager.submit("A", defaults.copy(sort = SortOption.SCORE))
        pager.submit("B", defaults)
        assertEquals(3, pending.size)
        pending[2].resume(page(3))
        pending[1].resumeWithException(IOException("stale failure"))
        pending[0].resume(page(1))
        assertEquals(3, pager.success.data.single().id)
        assertEquals(listOf("B"), history)
    }

    @Test
    fun clearingDuringAppendDiscardsTheLatePage() = runTest(dispatcher) {
        lateinit var pending: Continuation<SearchSubjectsResponse>
        val pager = SearchPager(this, { _, offset, _ ->
            if (offset == 0) page(1, total = 4) else suspendCoroutine { pending = it }
        }, history::add)
        pager.submit("A", defaults)
        pager.loadMore()
        assertTrue(pager.state.value is SearchState.LoadMore)
        pager.submit("", defaults)
        pending.resume(page(2, 3, 4))
        assertSame(SearchState.Idle, pager.state.value)
        assertEquals(listOf("A"), history)
    }

    @Test
    fun firstPageRetryAndAppendReuseExactSnapshotAndDoNotAdvanceOnFailure() = runTest(dispatcher) {
        val offsets = mutableListOf<Int>()
        val requests = mutableListOf<SearchRequest>()
        val last = CompletableDeferred<SearchSubjectsResponse>()
        val tags = mutableListOf("Tokyo")
        val pager = SearchPager(this, { limit, offset, body ->
            assertEquals(10, limit)
            offsets += offset
            requests += body
            when (requests.size) {
                1 -> throw UnknownHostException()
                2 -> page(1, 2, total = 3, limit = 2)
                3 -> throw IOException("append")
                else -> last.await()
            }
        }, history::add)
        pager.submit("  title ", defaults.copy(tags = tags, sort = SortOption.HEAT))
        tags.clear()
        assertEquals(R.string.request_unreachable, (pager.state.value as SearchState.Error).error.messageId)
        assertTrue(history.isEmpty())
        pager.retry()
        val initial = pager.success.data
        pager.loadMore()
        val failure = pager.state.value as SearchState.LoadMoreError
        assertSame(initial, failure.data)
        assertEquals(R.string.load_more_failed, failure.error.messageId)
        pager.loadMore() // scroll events do not auto-retry
        assertEquals(3, requests.size)
        pager.retry()
        pager.retry()
        pager.loadMore()
        assertSame(initial, (pager.state.value as SearchState.LoadMore).data)
        last.complete(page(3))
        pager.retry()
        pager.loadMore()
        assertEquals(listOf(0, 0, 2, 2), offsets)
        assertTrue(requests.all { it === requests.first() })
        assertEquals(listOf("Tokyo"), requests.first().filter?.tag)
        assertEquals("heat", requests.first().sort)
        assertEquals(listOf(1, 2, 3), pager.success.data.map { it.id })
        assertFalse(pager.success.hasMore)
        assertEquals(listOf("title"), history)
    }

    @Test
    fun concurrentScrollEventsClaimOnePageBeforeDispatch() = runTest {
        val offsets = mutableListOf<Int>()
        val pager = SearchPager(this, { _, offset, _ -> offsets += offset; page(offset + 1, total = 3) }, history::add)
        pager.submit("A", defaults)
        assertSame(SearchState.Loading, pager.state.value)
        runCurrent()
        repeat(6) { pager.loadMore() }
        assertTrue(pager.state.value is SearchState.LoadMore)
        runCurrent()
        assertEquals(listOf(0, 1), offsets)
        assertTrue(pager.success.hasMore)
    }

    @Test
    fun rawRowsAdvanceOffsetEvenWithOverlapShortPagesAndNulls() = runTest(dispatcher) {
        val offsets = mutableListOf<Int>()
        val pager = SearchPager(this, { _, offset, _ ->
            offsets += offset
            when (offset) {
                0 -> page(1, 1, 2, total = 8, limit = 5)
                3 -> Gson().fromJson("""{"offset":3,"data":[null,{"id":2},{"id":3}]}""", SearchSubjectsResponse::class.java)
                6 -> page(4, 5)
                else -> error("Skipped rows at $offset")
            }
        }, history::add)
        pager.submit("A", defaults)
        repeat(5) { pager.loadMore() }
        assertEquals(listOf(0, 3, 6), offsets)
        assertEquals(listOf(1, 2, 3, 4, 5), pager.success.data.map { it.id })
        assertFalse(pager.success.hasMore)
    }

    @Test
    fun missingTotalUsesEffectiveLimitAndStopsAtShortPage() = runTest(dispatcher) {
        val offsets = mutableListOf<Int>()
        val pager = SearchPager(this, { _, offset, _ ->
            offsets += offset
            when (offset) {
                0 -> page(*(1..10).toList().toIntArray())
                10 -> page(11, 12, limit = 2)
                else -> page(13, limit = 2)
            }
        }, history::add)
        pager.submit("restore", defaults, recordHistory = false)
        repeat(4) { pager.loadMore() }
        assertEquals(listOf(0, 10, 12), offsets)
        assertEquals(13, pager.success.data.size)
        assertFalse(pager.success.hasMore)
        assertTrue(history.isEmpty())
    }

    @Test
    fun emptyOrRepeatedPagesTerminateEvenWithInflatedTotals() = runTest(dispatcher) {
        val missing = SearchSubject(name = "No id")
        for (last in listOf(page(total = 99), page(1, 2, total = 99), SearchSubjectsResponse(listOf(missing), 99))) {
            var calls = 0
            val pager = SearchPager(this, { _, _, _ ->
                if (++calls == 1) SearchSubjectsResponse(listOf(SearchSubject(1), SearchSubject(2), missing), 99) else last
            }, history::add)
            pager.submit("A", defaults)
            repeat(4) { pager.loadMore() }
            assertEquals(2, calls)
            assertFalse(pager.success.hasMore)
            assertEquals(3, pager.success.data.size)
        }
    }

    @Test
    fun wrongOffsetOrMalformedBodyIsRetryableAndExplicitEmptyIsSuccess() = runTest(dispatcher) {
        val offsets = mutableListOf<Int>()
        val pager = SearchPager(this, { _, offset, _ ->
            offsets += offset
            when (offsets.size) {
                1 -> SearchSubjectsResponse()
                2 -> page(1, total = 3)
                3 -> page(999, offset = 0)
                4 -> page(2, offset = 1, total = 2)
                else -> SearchSubjectsResponse(total = 0)
            }
        }, history::add)
        pager.submit("A", defaults)
        assertTrue(pager.state.value is SearchState.Error)
        pager.retry()
        pager.loadMore()
        assertTrue(pager.state.value is SearchState.LoadMoreError)
        pager.retry()
        assertEquals(listOf(1, 2), pager.success.data.map { it.id })
        pager.submit("B", defaults)
        assertTrue(pager.success.data.isEmpty())
        assertFalse(pager.success.hasMore)
        assertEquals(listOf(0, 0, 1, 1, 0), offsets)
    }
}
