package com.gaoshiqi.otakumap.data.api

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Created by gaoshiqi
 * on 2025/6/22 20:35
 * email: gaoshiqi@bilibili.com
 */
object AnitabiClient {

    private const val BASE_URL = "https://api.anitabi.cn/"

    val instance: AnitabiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(apiHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AnitabiService::class.java)
    }
}