package com.gaoshiqi.otakumap.detail.viewmodel

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.utils.toRequestError
import com.gaoshiqi.otakumap.data.api.NextClient
import com.gaoshiqi.otakumap.data.bean.CommentData
import kotlinx.coroutines.launch

/**
 * Created by gaoshiqi
 * on 2025/7/17 17:30
 * email: gaoshiqi@bilibili.com
 */
class CommentsViewModel(private val mSubjectId: Int) : ViewModel() {


    private val _state = MutableLiveData<CommentsState>(CommentsState.Idle)
    val state = _state

    private var offset = 0
    private var limit = 20
    private var total = 0

    private var mComments: List<CommentData> = ArrayList()

    init {
        loadFirstPage()
    }

    fun handleIntent(intent: CommentsIntent) {
        when (intent) {
            CommentsIntent.Refresh -> refresh()
            CommentsIntent.LoadMore -> loadMore()
        }
    }

    private fun loadFirstPage() {
        offset = 0
        viewModelScope.launch {
            _state.value = CommentsState.Loading
            try {
                val result = NextClient.instance.getSubjectComments(mSubjectId, offset, limit)
                total = result.total
                mComments = result.data
                _state.value = CommentsState.Success(mComments)
            } catch (e: Exception) {
                _state.value = CommentsState.Error(e.toRequestError())
            }
        }
    }

    private fun refresh() {
        offset = 0
        viewModelScope.launch {
            _state.value = CommentsState.Loading
            try {
                val result = NextClient.instance.getSubjectComments(mSubjectId, offset, limit)
                total = result.total
                mComments = result.data
                _state.value = CommentsState.Success(mComments)
            } catch (e: Exception) {
                _state.value = CommentsState.Error(e.toRequestError(R.string.refresh_failed))
            }
        }
    }

    private fun loadMore() {
        if (offset >= total) {
            // 没有更多了
            return
        }
        val nextOffset = offset + limit
        viewModelScope.launch {
            _state.value = CommentsState.LoadingMore
            try {
                val result = NextClient.instance.getSubjectComments(mSubjectId, nextOffset, limit)
                offset = nextOffset
                total = result.total

                mComments = mComments + result.data
                _state.value = CommentsState.Success(mComments)
            } catch (e: Exception) {
                _state.value = CommentsState.LoadMoreError(e.toRequestError(R.string.load_more_failed))
            }
        }
    }

}