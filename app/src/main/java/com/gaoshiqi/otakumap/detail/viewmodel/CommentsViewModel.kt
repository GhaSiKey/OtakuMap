package com.gaoshiqi.otakumap.detail.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gaoshiqi.otakumap.data.api.NextClient
import com.gaoshiqi.otakumap.data.api.NextService
import com.gaoshiqi.otakumap.data.bean.CommentData
import com.gaoshiqi.otakumap.utils.Page
import com.gaoshiqi.otakumap.utils.PageLoader

class CommentsViewModel(
    private val mSubjectId: Int,
    private val service: NextService = NextClient.instance
) : ViewModel() {
    private val pages = PageLoader<CommentData>(viewModelScope, limit = 20) { offset, limit ->
        val result = service.getSubjectComments(mSubjectId, offset, limit)
        Page(result.data, result.total)
    }
    val state: LiveData<CommentsState> = pages.state

    init {
        pages.refresh()
    }

    fun handleIntent(intent: CommentsIntent) {
        when (intent) {
            CommentsIntent.Refresh -> pages.refresh()
            CommentsIntent.LoadMore -> pages.loadMore()
        }
    }
}
