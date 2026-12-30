package com.gaoshiqi.otakumap.trending

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gaoshiqi.otakumap.data.api.NextClient
import com.gaoshiqi.otakumap.data.api.NextService
import com.gaoshiqi.otakumap.data.bean.TrendingSubjectItem
import com.gaoshiqi.otakumap.utils.Page
import com.gaoshiqi.otakumap.utils.PageLoader

class AnimeTrendingViewModel(
    private val service: NextService = NextClient.instance
) : ViewModel() {
    private val pages = PageLoader<TrendingSubjectItem>(viewModelScope, limit = 10) { offset, limit ->
        val result = service.getTrendingSubjects(2, offset, limit)
        Page(result.data, result.total)
    }
    val state: LiveData<TrendingState> = pages.state

    init {
        pages.refresh()
    }

    fun handleIntent(intent: TrendingIntent) {
        when (intent) {
            TrendingIntent.Refresh -> pages.refresh()
            TrendingIntent.LoadMore -> pages.loadMore()
        }
    }
}
