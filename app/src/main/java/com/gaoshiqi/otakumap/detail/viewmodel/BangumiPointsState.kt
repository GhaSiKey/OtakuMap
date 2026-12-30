package com.gaoshiqi.otakumap.detail.viewmodel

import com.gaoshiqi.otakumap.utils.RequestError
import com.gaoshiqi.otakumap.detail.adapter.PointListItem

/**
 * Created by gaoshiqi
 * on 2025/6/22 21:07
 * email: gaoshiqi@bilibili.com
 */
sealed class BangumiPointsState {
    object LOADING: BangumiPointsState()
    data class SUCCESS(val data: List<PointListItem>): BangumiPointsState()
    data class ERROR(val error: RequestError): BangumiPointsState()
}