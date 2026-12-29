package com.gaoshiqi.otakumap.trending

import com.gaoshiqi.otakumap.utils.RequestError
import com.gaoshiqi.otakumap.data.bean.TrendingSubjectItem

sealed class TrendingState {
    object Idle : TrendingState()
    object Loading : TrendingState()
    data class Success(val data: List<TrendingSubjectItem>) : TrendingState()
    data class Error(val error: RequestError) : TrendingState()
    object LoadMore: TrendingState()
    data class LoadMoreError(val error: RequestError): TrendingState()
}