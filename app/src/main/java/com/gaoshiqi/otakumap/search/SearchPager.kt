package com.gaoshiqi.otakumap.search

import androidx.annotation.MainThread
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.SearchRequest
import com.gaoshiqi.otakumap.data.bean.SearchSubject
import com.gaoshiqi.otakumap.data.bean.SearchSubjectsResponse
import com.gaoshiqi.otakumap.search.filter.SearchFilterState
import com.gaoshiqi.otakumap.utils.RequestError
import com.gaoshiqi.otakumap.utils.toRequestError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal typealias SearchPageFetcher = suspend (limit: Int, offset: Int, request: SearchRequest) -> SearchSubjectsResponse

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Success(val data: List<SearchSubject>, val hasMore: Boolean) : SearchState
    data class Error(val error: RequestError) : SearchState
    data class LoadMore(val data: List<SearchSubject>) : SearchState
    data class LoadMoreError(val error: RequestError, val data: List<SearchSubject>) : SearchState
}

/** One request snapshot per submission. Only successful responses can advance its cursor. */
internal class SearchPager(
    private val scope: CoroutineScope,
    private val fetch: SearchPageFetcher,
    private val saveHistory: (String) -> Unit
) {
    private val current = MutableLiveData<SearchState>(SearchState.Idle)
    val state: LiveData<SearchState> = current
    private var session: Session? = null
    private var active: Job? = null

    @MainThread
    fun submit(keyword: String, filters: SearchFilterState, recordHistory: Boolean = true) {
        val request = SearchRequest(keyword.trim(), filters.sort.apiValue, filters.toSearchFilter())
        if (current.value is SearchState.Loading && session?.request == request) return
        active?.cancel()
        if (request.keyword.isEmpty() && !filters.hasActiveFilters()) {
            active = null
            session = null
            current.value = SearchState.Idle
            return
        }
        val next = Session(request, recordHistory)
        session = next
        requestPage(next)
    }

    @MainThread
    fun loadMore() {
        if ((current.value as? SearchState.Success)?.hasMore == true) session?.let(::requestPage)
    }

    @MainThread
    fun retry() {
        if (current.value is SearchState.Error || current.value is SearchState.LoadMoreError) {
            session?.let(::requestPage)
        }
    }

    private fun requestPage(query: Session) {
        val offset = query.nextOffset
        val first = offset == 0
        // Install the job before dispatch: even an immediate response or a reentrant observer
        // cannot overwrite the identity of a newer request.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val page = try {
                val response = fetch(PAGE_SIZE, offset, query.request)
                if (!isActive || session !== query) return@launch
                query.merge(response)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (!isActive || session !== query) return@launch
                current.value = if (first) {
                    SearchState.Error(error.toRequestError(R.string.search_failed))
                } else {
                    SearchState.LoadMoreError(error.toRequestError(R.string.load_more_failed), query.rows)
                }
                return@launch
            }
            if (first && query.recordHistory && query.request.keyword.isNotBlank()) saveHistory(query.request.keyword)
            current.value = page
        }
        active = job
        current.value = if (first) SearchState.Loading else SearchState.LoadMore(query.rows)
        job.start()
    }

    private class Session(val request: SearchRequest, val recordHistory: Boolean) {
        var rows = emptyList<SearchSubject>()
        var nextOffset = 0
        private var total: Int? = null
        private val ids = mutableSetOf<Int>()
        private val withoutId = mutableSetOf<SearchSubject>()

        fun merge(response: SearchSubjectsResponse): SearchState.Success {
            // A page for another offset must never replace the missing one. Retry at this cursor.
            require(response.offset == null || response.offset == nextOffset)
            val raw = response.data ?: if (response.total == 0) emptyList() else error("Missing search data")
            val added = raw.filterNotNull().filter { row -> row.id?.let(ids::add) ?: withoutId.add(row) }
            if (added.isNotEmpty()) rows = rows + added
            total = response.total?.takeIf { it >= 0 } ?: total
            // Count server rows, not displayed IDs. A server may cap limit or return a short page.
            val next = nextOffset.toLong() + raw.size
            val pageSize = response.limit?.takeIf { it > 0 } ?: PAGE_SIZE
            val more = added.isNotEmpty() && next <= Int.MAX_VALUE &&
                (total?.let { next < it } ?: (raw.size >= pageSize))
            if (more) nextOffset = next.toInt()
            return SearchState.Success(rows, more)
        }
    }

    private companion object {
        const val PAGE_SIZE = 10
    }
}
