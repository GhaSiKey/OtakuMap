package com.gaoshiqi.otakumap.data.api

import com.gaoshiqi.otakumap.BuildConfig
import okhttp3.OkHttpClient

/** Bangumi requires a developer ID, distributed app version and open-source project URL. */
internal val apiUserAgent = "GhaSiKey/OtakuMap/${BuildConfig.VERSION_NAME} (Android) (https://github.com/GhaSiKey/OtakuMap)"

// The three public APIs use the same client identity. Do not add host-specific credentials here.
internal val apiHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder().header("User-Agent", apiUserAgent).build()
            chain.proceed(request)
        }
        .build()
}
