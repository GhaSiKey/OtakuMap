package com.gaoshiqi.otakumap.data.api

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Created by gaoshiqi
 * on 2025/5/30 11:09
 * email: gaoshiqi@bilibili.com
 */
object BangumiClient {

    private const val BASE_URL = "https://api.bgm.tv/"

    val instance: BangumiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(apiHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(BangumiService::class.java)
    }
}