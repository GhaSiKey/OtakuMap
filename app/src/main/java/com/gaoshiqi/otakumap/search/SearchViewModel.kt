package com.gaoshiqi.otakumap.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.gaoshiqi.otakumap.BangumiApplication
import com.gaoshiqi.otakumap.data.api.BangumiClient
import com.gaoshiqi.otakumap.search.filter.ActiveFilterChip
import com.gaoshiqi.otakumap.search.filter.SearchFilterState
import com.gaoshiqi.room.RecentViewEntity
import com.gaoshiqi.room.SearchHistoryEntity
import com.gaoshiqi.room.SearchHistoryRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SearchViewModel internal constructor(
    application: Application,
    private val savedState: SavedStateHandle,
    fetch: SearchPageFetcher
) : AndroidViewModel(application) {
    constructor(application: Application, savedState: SavedStateHandle) : this(
        application, savedState, { limit, offset, request ->
            BangumiClient.instance.searchSubjectsV2(limit, offset, request)
        }
    )

    private val searchHistoryRepository = SearchHistoryRepository(application)
    val searchHistory: LiveData<List<SearchHistoryEntity>> =
        searchHistoryRepository.allHistory.asLiveData()

    private val recentViewRepository = (application as BangumiApplication).recentViewRepository
    val recentViews: LiveData<List<RecentViewEntity>> =
        recentViewRepository.allRecentViews.asLiveData()

    val filterState: StateFlow<SearchFilterState> = savedState.getStateFlow(FILTERS, SearchFilterState.DEFAULT)
    val activeFilterChips: LiveData<List<ActiveFilterChip>> =
        filterState.map { it.getActiveFilterChips() }.asLiveData()

    private val pager = SearchPager(viewModelScope, fetch) { keyword ->
        viewModelScope.launch { searchHistoryRepository.addHistory(keyword) }
    }
    val state: LiveData<SearchState> = pager.state

    init {
        // On process recreation restore the submitted query, never the unsubmitted EditText draft.
        // A configuration change reuses this ViewModel and does not repeat the request.
        savedState.get<String>(KEYWORD)?.let { pager.submit(it, filterState.value, recordHistory = false) }
    }

    fun handleIntent(intent: SearchIntent) {
        when (intent) {
            is SearchIntent.Search -> submit(intent.query, filterState.value)
            is SearchIntent.UpdateFilter -> submit(intent.query, intent.state)
            is SearchIntent.RemoveFilterChip -> submit(intent.query, filterState.value.removeChip(intent.chip))
            SearchIntent.ClearQuery -> submit("", filterState.value)
            SearchIntent.LoadMore -> pager.loadMore()
            SearchIntent.Retry -> pager.retry()
            SearchIntent.ClearAllHistory -> viewModelScope.launch { searchHistoryRepository.clearAllHistory() }
            is SearchIntent.DeleteHistory -> viewModelScope.launch { searchHistoryRepository.deleteHistory(intent.keyword) }
        }
    }

    private fun submit(input: String, filters: SearchFilterState) {
        val keyword = input.trim()
        val applied = filters.normalized()
        savedState[FILTERS] = applied
        savedState[KEYWORD] = keyword
        pager.submit(keyword, applied)
    }

    private companion object {
        const val KEYWORD = "search.keyword"
        const val FILTERS = "search.filters"
    }
}

sealed interface SearchIntent {
    data class Search(val query: String) : SearchIntent
    data object ClearQuery : SearchIntent
    data object LoadMore : SearchIntent
    data object Retry : SearchIntent
    data object ClearAllHistory : SearchIntent
    data class DeleteHistory(val keyword: String) : SearchIntent
    data class UpdateFilter(val query: String, val state: SearchFilterState) : SearchIntent
    data class RemoveFilterChip(val query: String, val chip: ActiveFilterChip) : SearchIntent
}
