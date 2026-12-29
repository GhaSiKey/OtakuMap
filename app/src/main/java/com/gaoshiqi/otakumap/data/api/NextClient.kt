package com.gaoshiqi.otakumap.data.api

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Created by gaoshiqi
 * on 2025/7/16 18:35
 * email: gaoshiqi@bilibili.com
 */
object NextClient {

    private const val BASE_URL = "https://next.bgm.tv/"

    // 当前使用的 trending / comments 均为公开数据，无需 Authorization。
    // 不要在客户端内置长期 Token：APK 中的任何常量都可以被提取。
    val instance: NextService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(apiHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(NextService::class.java)
    }
}