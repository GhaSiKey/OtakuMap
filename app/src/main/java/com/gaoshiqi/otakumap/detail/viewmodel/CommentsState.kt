package com.gaoshiqi.otakumap.detail.viewmodel

import com.gaoshiqi.otakumap.utils.RequestError
import com.gaoshiqi.otakumap.data.bean.CommentData

/**
 * Created by gaoshiqi
 * on 2025/7/17 17:22
 * email: gaoshiqi@bilibili.com
 */
sealed class CommentsState {
    object Idle : CommentsState()
    object Loading : CommentsState()
    data class Success(val data: List<CommentData>) : CommentsState()
    data class Error(val error: RequestError) : CommentsState()
    object LoadingMore : CommentsState() // 加载更多
    data class LoadMoreError(val error: RequestError) : CommentsState() // 加载更多错误
}